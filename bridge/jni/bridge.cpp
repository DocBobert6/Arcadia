/* Arcadia — JNI bridge to the Genesis Plus GX libretro core.
 *
 * Fresh code against the libretro API. The core is loaded with
 * dlopen() by ABSOLUTE path under the app's native library
 * directory (passed from Kotlin as applicationInfo.nativeLibraryDir):
 * its SONAME is the generic "libretro.so", so link-time binding would
 * look for the wrong file name at runtime, and a bare-name dlopen
 * does not search inside the APK — v0.1.0-phase1 shipped
 * extractNativeLibs=false, so there was no extracted copy and the
 * launch failed on device with "library not found". The bare name
 * survives only as a fallback if the absolute path fails.
 *
 * Frame path: the core's video callback copies the latest frame into
 * a 720x576 ARGB buffer (the core's maximum geometry); Kotlin pulls
 * it with nativeGetFrame() on the render thread. Audio path: the
 * sample-batch callback appends to a ring buffer Kotlin drains into
 * an AudioTrack. Input: a single joypad bitmask, set from Kotlin.
 */
#include <android/log.h>
#include <atomic>
#include <dlfcn.h>
#include <jni.h>
#include <pthread.h>
#include <stdlib.h>
#include <string.h>

#include <map>
#include <string>
#include <vector>

#include "butterworth.h"
#include "libretro_min.h"
#include "var_parse.h"

#define LOG_TAG "ArcadiaBridge"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

typedef void (*retro_set_environment_fn)(retro_environment_t);
typedef void (*retro_set_video_refresh_fn)(retro_video_refresh_t);
typedef void (*retro_set_audio_sample_fn)(retro_audio_sample_t);
typedef void (*retro_set_audio_sample_batch_fn)(retro_audio_sample_batch_t);
typedef void (*retro_set_input_poll_fn)(retro_input_poll_t);
typedef void (*retro_set_input_state_fn)(retro_input_state_t);
typedef unsigned (*retro_api_version_fn)(void);
typedef void (*retro_get_system_info_fn)(retro_system_info *);
typedef void (*retro_get_system_av_info_fn)(retro_system_av_info *);
typedef void (*retro_init_fn)(void);
typedef void (*retro_deinit_fn)(void);
typedef bool (*retro_load_game_fn)(const retro_game_info *);
typedef void (*retro_unload_game_fn)(void);
typedef void (*retro_run_fn)(void);
typedef void (*retro_reset_fn)(void);
typedef size_t (*retro_serialize_size_fn)(void);
typedef bool (*retro_serialize_fn)(void *, size_t);
typedef bool (*retro_unserialize_fn)(const void *, size_t);
typedef void *(*retro_get_memory_data_fn)(unsigned);
typedef size_t (*retro_get_memory_size_fn)(unsigned);

void *g_core = nullptr;

retro_set_environment_fn p_set_environment = nullptr;
retro_set_video_refresh_fn p_set_video_refresh = nullptr;
retro_set_audio_sample_fn p_set_audio_sample = nullptr;
retro_set_audio_sample_batch_fn p_set_audio_sample_batch = nullptr;
retro_set_input_poll_fn p_set_input_poll = nullptr;
retro_set_input_state_fn p_set_input_state = nullptr;
retro_api_version_fn p_api_version = nullptr;
retro_get_system_info_fn p_get_system_info = nullptr;
retro_get_system_av_info_fn p_get_system_av_info = nullptr;
retro_init_fn p_init = nullptr;
retro_deinit_fn p_deinit = nullptr;
retro_load_game_fn p_load_game = nullptr;
retro_unload_game_fn p_unload_game = nullptr;
retro_run_fn p_run = nullptr;
retro_reset_fn p_reset = nullptr;
retro_serialize_size_fn p_serialize_size = nullptr;
retro_serialize_fn p_serialize = nullptr;
retro_unserialize_fn p_unserialize = nullptr;
retro_get_memory_data_fn p_get_memory_data = nullptr;
retro_get_memory_size_fn p_get_memory_size = nullptr;

/* v0.1.2 diagnosis: after dlclose, every one of these pointers
 * dangles at the old core's addresses — the old nativeDeinit
 * only nulled g_core, so any later call through a p_* pointer
 * (or a re-init that short-circuits on one of them) would jump
 * into unmapped code. Clear them on every path that dlcloses. */
static void clear_core_pointers() {
    p_set_environment = nullptr;
    p_set_video_refresh = nullptr;
    p_set_audio_sample = nullptr;
    p_set_audio_sample_batch = nullptr;
    p_set_input_poll = nullptr;
    p_set_input_state = nullptr;
    p_api_version = nullptr;
    p_get_system_info = nullptr;
    p_get_system_av_info = nullptr;
    p_init = nullptr;
    p_deinit = nullptr;
    p_load_game = nullptr;
    p_unload_game = nullptr;
    p_run = nullptr;
    p_reset = nullptr;
    p_serialize_size = nullptr;
    p_serialize = nullptr;
    p_unserialize = nullptr;
    p_get_memory_data = nullptr;
    p_get_memory_size = nullptr;
}

std::string g_system_dir;
std::string g_last_error;
unsigned g_pixel_format = RETRO_PIXEL_FORMAT_XRGB8888;

/* Core options: defaults registered by the core via SET_VARIABLES,
 * overrides set from Kotlin. GET_VARIABLE answers overrides first. */
std::map<std::string, std::string> g_var_defaults;
std::map<std::string, std::string> g_var_overrides;
bool g_var_updated = false;

/* --- frame buffer --- */
const int kMaxW = 720;
const int kMaxH = 576;
uint32_t g_frame[kMaxW * kMaxH];
unsigned g_frame_w = 0, g_frame_h = 0;
bool g_frame_new = false;
pthread_mutex_t g_frame_mutex = PTHREAD_MUTEX_INITIALIZER;

/* --- audio ring buffer (stereo int16 samples) --- */
const size_t kAudioCap = 1 << 16;
int16_t g_audio[kAudioCap];
size_t g_audio_head = 0, g_audio_tail = 0;
pthread_mutex_t g_audio_mutex = PTHREAD_MUTEX_INITIALIZER;

/* --- bridge-side Butterworth low-pass (v0.2.1) ---
 * The alternative to the core's one-pole low-pass: exactly one
 * filter at a time, never stacked. When enabled, the core filter
 * is set to "disabled" (see CoreOptions.audioOptions) and this
 * 2nd-order Butterworth shapes the mixed output here, in the
 * audio batch callback, before the samples reach the ring
 * buffer. One filter instance per channel; the state lives only
 * in the callback (called from the render thread during
 * retro_run), so no lock guards the state itself — the atomics
 * carry the settings, and g_bw_reset tells the callback to
 * clear the delay lines (a stale state would click on
 * enable/disable or on a cutoff change). Coefficient updates
 * happen under g_audio_mutex, which the callback holds while
 * filtering, so a reconfigure can never tear mid-batch. */
std::atomic<bool> g_bw_enabled{false};
std::atomic<bool> g_bw_reset{false};
ButterworthLowPass g_bw_left, g_bw_right;

/* --- input --- */
volatile uint32_t g_input_mask = 0;

bool env_callback(unsigned cmd, void *data) {
    switch (cmd) {
        case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY: {
            const char **out = (const char **)data;
            *out = g_system_dir.c_str();
            return true;
        }
        case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY: {
            const char **out = (const char **)data;
            *out = g_system_dir.c_str();
            return true;
        }
        case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT: {
            unsigned fmt = *(unsigned *)data;
            if (fmt == RETRO_PIXEL_FORMAT_XRGB8888 ||
                fmt == RETRO_PIXEL_FORMAT_0RGB1555 ||
                fmt == RETRO_PIXEL_FORMAT_RGB565) {
                g_pixel_format = fmt;
                return true;
            }
            return false;
        }
        case RETRO_ENVIRONMENT_SET_VARIABLES: {
            const retro_variable *vars = (const retro_variable *)data;
            for (int i = 0; vars[i].key != nullptr; i++) {
                // v0.1.8 fix: a libretro v1 spec is
                // "<description>; <default>|<alt>|..." — the default
                // is the FIRST option AFTER the ';', never the text
                // before it. v0.1.7 stored the description as the
                // default ("System Lock-Ups", "CPU Speed", ...), so
                // GET_VARIABLE answered ~38 options with nonsense
                // and the core ran with force_dtack=0 (68K halts on
                // a locked access), fm/psg preamp=0 (silence) and
                // overclock=0 (divide-by-zero wedge at frame 100).
                // See var_parse.h for the full evidence. An empty
                // result means the spec carried no ';': store NO
                // default, so GET_VARIABLE answers false and the
                // core takes its NULL-safe branch (which IS the
                // true default for every such option).
                std::string def = var_default_from_spec(
                    vars[i].value ? vars[i].value : "");
                if (!def.empty()) g_var_defaults[vars[i].key] = def;
            }
            return true;
        }
        case RETRO_ENVIRONMENT_GET_VARIABLE: {
            retro_variable *var = (retro_variable *)data;
            auto it = g_var_overrides.find(var->key);
            if (it != g_var_overrides.end()) {
                var->value = it->second.c_str();
                return true;
            }
            auto dit = g_var_defaults.find(var->key);
            if (dit != g_var_defaults.end()) {
                var->value = dit->second.c_str();
                return true;
            }
            return false;
        }
        case RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE: {
            bool *out = (bool *)data;
            *out = g_var_updated;
            g_var_updated = false;
            return true;
        }
        case RETRO_ENVIRONMENT_SET_SUPPORT_NO_GAME:
        case RETRO_ENVIRONMENT_SET_GEOMETRY:
        case RETRO_ENVIRONMENT_SET_CONTROLLER_INFO:
        case RETRO_ENVIRONMENT_SET_INPUT_DESCRIPTORS:
        case RETRO_ENVIRONMENT_SET_CONTENT_INFO_OVERRIDE:
        case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_DISPLAY:
        case RETRO_ENVIRONMENT_SET_CORE_OPTIONS:
        case RETRO_ENVIRONMENT_SET_SUBSYSTEM_INFO:
        case RETRO_ENVIRONMENT_SET_MEMORY_MAPS:
            return true;
        default:
            return false;
    }
}

void video_callback(const void *data, unsigned width, unsigned height, size_t pitch) {
    if (!data || width == 0 || height == 0 || width > (unsigned)kMaxW ||
        height > (unsigned)kMaxH) {
        return;
    }
    pthread_mutex_lock(&g_frame_mutex);
    const uint8_t *src = (const uint8_t *)data;
    if (g_pixel_format == RETRO_PIXEL_FORMAT_XRGB8888) {
        for (unsigned y = 0; y < height; y++) {
            const uint32_t *row = (const uint32_t *)(src + y * pitch);
            for (unsigned x = 0; x < width; x++) {
                g_frame[y * kMaxW + x] = row[x] | 0xFF000000u;
            }
        }
    } else if (g_pixel_format == RETRO_PIXEL_FORMAT_0RGB1555) {
        for (unsigned y = 0; y < height; y++) {
            const uint16_t *row = (const uint16_t *)(src + y * pitch);
            for (unsigned x = 0; x < width; x++) {
                uint16_t p = row[x];
                uint32_t r = ((p >> 10) & 0x1F) * 255 / 31;
                uint32_t g = ((p >> 5) & 0x1F) * 255 / 31;
                uint32_t b = (p & 0x1F) * 255 / 31;
                g_frame[y * kMaxW + x] = 0xFF000000u | (r << 16) | (g << 8) | b;
            }
        }
    } else {  // RGB565
        for (unsigned y = 0; y < height; y++) {
            const uint16_t *row = (const uint16_t *)(src + y * pitch);
            for (unsigned x = 0; x < width; x++) {
                uint16_t p = row[x];
                uint32_t r = ((p >> 11) & 0x1F) * 255 / 31;
                uint32_t g = ((p >> 5) & 0x3F) * 255 / 63;
                uint32_t b = (p & 0x1F) * 255 / 31;
                g_frame[y * kMaxW + x] = 0xFF000000u | (r << 16) | (g << 8) | b;
            }
        }
    }
    g_frame_w = width;
    g_frame_h = height;
    g_frame_new = true;
    pthread_mutex_unlock(&g_frame_mutex);
}

size_t audio_batch_callback(const int16_t *data, size_t frames) {
    if (!data || frames == 0) return 0;
    pthread_mutex_lock(&g_audio_mutex);
    if (g_bw_reset.exchange(false)) {
        g_bw_left.reset();
        g_bw_right.reset();
    }
    const bool filter = g_bw_enabled.load();
    for (size_t i = 0; i < frames * 2; i++) {
        size_t next = (g_audio_head + 1) % kAudioCap;
        if (next == g_audio_tail) break;  // full: drop, never block the core
        int16_t s = data[i];
        if (filter) {
            // Stereo interleaved: even index = left, odd = right.
            float f = (i & 1) ? g_bw_right.process((float)s)
                              : g_bw_left.process((float)s);
            if (f > 32767.0f) f = 32767.0f;
            if (f < -32768.0f) f = -32768.0f;
            s = (int16_t)f;
        }
        g_audio[g_audio_head] = s;
        g_audio_head = next;
    }
    pthread_mutex_unlock(&g_audio_mutex);
    return frames;
}

void input_poll_callback() {}

int16_t input_state_callback(unsigned port, unsigned device, unsigned index, unsigned id) {
    (void)port;
    (void)index;
    if (device != RETRO_DEVICE_JOYPAD) return 0;
    uint32_t mask = g_input_mask;
    if (id == RETRO_DEVICE_ID_JOYPAD_MASK) return (int16_t)mask;
    if (id > 15) return 0;
    return (mask & (1u << id)) ? 1 : 0;
}

template <typename T>
bool load_sym(const char *name, T &out) {
    dlerror();
    void *sym = dlsym(g_core, name);
    if (!sym) {
        g_last_error = std::string("missing core export: ") + name;
        LOGE("%s", g_last_error.c_str());
        return false;
    }
    out = reinterpret_cast<T>(sym);
    return true;
}

}  // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_app_arcadia_Bridge_nativeInit(JNIEnv *env, jobject /* thiz */, jstring systemDir,
                                   jstring nativeLibDir, jstring coreFile) {
    if (g_core != nullptr) return JNI_TRUE;  // already initialised
    const char *dir = env->GetStringUTFChars(systemDir, nullptr);
    g_system_dir = dir ? dir : "";
    if (dir) env->ReleaseStringUTFChars(systemDir, dir);
    const char *libDir = env->GetStringUTFChars(nativeLibDir, nullptr);
    std::string native_dir = libDir ? libDir : "";
    if (libDir) env->ReleaseStringUTFChars(nativeLibDir, libDir);
    // Phase 3: the core to load, by file name — Genesis Plus GX
    // (default) or BlastEm (Genesis-only, behind the toggle).
    // Anything unrecognised is Genesis Plus GX: the default must
    // never fail to resolve because a stored choice went stale.
    const char *core = coreFile ? env->GetStringUTFChars(coreFile, nullptr) : nullptr;
    const bool blastem = core != nullptr &&
        strcmp(core, "libblastem_libretro_android.so") == 0;
    if (core) env->ReleaseStringUTFChars(coreFile, core);

    // The core must be dlopened by ABSOLUTE path under the app's
    // native library directory. A bare file name does not work on
    // device: the Android linker never searches inside the APK, and
    // with extractNativeLibs=false (the v0.1.0-phase1 default) there
    // was no extracted copy anywhere — dlopen failed with exactly
    // "library libgenesis_plus_gx_libretro_android.so not found".
    // The manifest now sets extractNativeLibs=true AND the path
    // here is absolute; the bare name survives only as a fallback.
    // Every path tried is recorded, so a future failure is
    // diagnosable from nativeLastError() alone.
    //
    // v0.1.2 lesson: extractNativeLibs=true alone was NOT enough.
    // The core file itself was genesis_plus_gx_libretro_android.so
    // — no "lib" prefix — and AOSP's NativeLibrariesIterator only
    // extracts an APK entry if it ends .so AND its filename starts
    // with "lib", so the installer skipped it on clean install and
    // update alike and even the absolute-path dlopen found nothing.
    // The file is therefore named libgenesis_plus_gx_libretro_android.so
    // everywhere (core/, bridge, pin, CI gates). Never rename it back.
    // The same rule holds for BlastEm: libblastem_libretro_android.so.
    // Each core keeps its own "/lib...so" suffix as ONE string
    // literal, deliberately: CI greps the built bridge binary for
    // exactly these literals to prove the absolute-path dlopen is
    // present for both cores (see android.yml). Building them as
    // "/" + fileName would leave no such literal in the binary and
    // the gates would fail on a correct build.
    const char *kCoreFile = blastem
        ? "libblastem_libretro_android.so"
        : "libgenesis_plus_gx_libretro_android.so";
    const char *kCoreAbsSuffix = blastem
        ? "/libblastem_libretro_android.so"
        : "/libgenesis_plus_gx_libretro_android.so";
    std::string tried;
    std::string abs_path = native_dir + kCoreAbsSuffix;
    dlerror();
    g_core = dlopen(abs_path.c_str(), RTLD_NOW | RTLD_LOCAL);
    tried += abs_path;
    if (!g_core) {
        const char *err = dlerror();
        tried += " -> ";
        tried += err ? err : "dlopen failed";
        dlerror();
        g_core = dlopen(kCoreFile, RTLD_NOW | RTLD_LOCAL);
        tried += "; fallback ";
        tried += kCoreFile;
        if (!g_core) {
            const char *err2 = dlerror();
            tried += " -> ";
            tried += err2 ? err2 : "dlopen failed";
        }
    }
    if (!g_core) {
        g_last_error = "dlopen failed; tried: " + tried;
        LOGE("%s", g_last_error.c_str());
        return JNI_FALSE;
    }
    bool ok = true;
    ok = load_sym("retro_set_environment", p_set_environment) && ok;
    ok = load_sym("retro_set_video_refresh", p_set_video_refresh) && ok;
    ok = load_sym("retro_set_audio_sample", p_set_audio_sample) && ok;
    ok = load_sym("retro_set_audio_sample_batch", p_set_audio_sample_batch) && ok;
    ok = load_sym("retro_set_input_poll", p_set_input_poll) && ok;
    ok = load_sym("retro_set_input_state", p_set_input_state) && ok;
    ok = load_sym("retro_api_version", p_api_version) && ok;
    ok = load_sym("retro_get_system_info", p_get_system_info) && ok;
    ok = load_sym("retro_get_system_av_info", p_get_system_av_info) && ok;
    ok = load_sym("retro_init", p_init) && ok;
    ok = load_sym("retro_deinit", p_deinit) && ok;
    ok = load_sym("retro_load_game", p_load_game) && ok;
    ok = load_sym("retro_unload_game", p_unload_game) && ok;
    ok = load_sym("retro_run", p_run) && ok;
    ok = load_sym("retro_reset", p_reset) && ok;
    ok = load_sym("retro_serialize_size", p_serialize_size) && ok;
    ok = load_sym("retro_serialize", p_serialize) && ok;
    ok = load_sym("retro_unserialize", p_unserialize) && ok;
    ok = load_sym("retro_get_memory_data", p_get_memory_data) && ok;
    ok = load_sym("retro_get_memory_size", p_get_memory_size) && ok;
    if (!ok) {
        dlclose(g_core);
        g_core = nullptr;
        clear_core_pointers();
        return JNI_FALSE;
    }
    p_set_environment(env_callback);
    p_set_video_refresh(video_callback);
    p_set_audio_sample(nullptr);
    p_set_audio_sample_batch(audio_batch_callback);
    p_set_input_poll(input_poll_callback);
    p_set_input_state(input_state_callback);
    unsigned api = p_api_version();
    LOGI("core api version %u", api);
    p_init();
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_app_arcadia_Bridge_nativeLoadGame(JNIEnv *env, jobject /* thiz */, jstring path) {
    if (!g_core) return JNI_FALSE;
    const char *p = env->GetStringUTFChars(path, nullptr);
    retro_game_info info{};
    info.path = p ? p : "";
    info.data = nullptr;
    info.size = 0;
    info.meta = nullptr;
    bool ok = p_load_game(&info);
    if (p) env->ReleaseStringUTFChars(path, p);
    if (!ok) g_last_error = "retro_load_game returned false";
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jintArray JNICALL
Java_app_arcadia_Bridge_nativeGetAvInfo(JNIEnv *env, jobject /* thiz */) {
    jintArray out = env->NewIntArray(6);
    if (!g_core || !out) return out;
    retro_system_av_info av{};
    p_get_system_av_info(&av);
    jint vals[6] = {
        (jint)av.geometry.base_width,
        (jint)av.geometry.base_height,
        (jint)av.geometry.max_width,
        (jint)av.geometry.max_height,
        (jint)(av.timing.fps * 1000.0),
        (jint)av.timing.sample_rate,
    };
    env->SetIntArrayRegion(out, 0, 6, vals);
    return out;
}

JNIEXPORT void JNICALL
Java_app_arcadia_Bridge_nativeRunFrame(JNIEnv *, jobject /* thiz */) {
    if (g_core) p_run();
}

JNIEXPORT jint JNICALL
Java_app_arcadia_Bridge_nativeGetFrame(JNIEnv *env, jobject /* thiz */, jintArray pixels) {
    pthread_mutex_lock(&g_frame_mutex);
    if (!g_frame_new) {
        pthread_mutex_unlock(&g_frame_mutex);
        return 0;
    }
    unsigned w = g_frame_w, h = g_frame_h;
    // Rows are stored with stride kMaxW, so copy row by row.
    for (unsigned y = 0; y < h; y++) {
        env->SetIntArrayRegion(pixels, (jsize)(y * w), (jsize)w,
                               (const jint *)(g_frame + y * kMaxW));
    }
    g_frame_new = false;
    pthread_mutex_unlock(&g_frame_mutex);
    return (jint)((w << 16) | h);
}

JNIEXPORT jint JNICALL
Java_app_arcadia_Bridge_nativeReadAudio(JNIEnv *env, jobject /* thiz */,
                                        jshortArray buf, jint length) {
    pthread_mutex_lock(&g_audio_mutex);
    size_t avail = (g_audio_head + kAudioCap - g_audio_tail) % kAudioCap;
    size_t n = avail < (size_t)length ? avail : (size_t)length;
    // Copy out in at most two contiguous chunks.
    size_t first = kAudioCap - g_audio_tail;
    if (first > n) first = n;
    env->SetShortArrayRegion(buf, 0, (jsize)first, g_audio + g_audio_tail);
    if (n > first) {
        env->SetShortArrayRegion(buf, (jsize)first, (jsize)(n - first), g_audio);
    }
    g_audio_tail = (g_audio_tail + n) % kAudioCap;
    pthread_mutex_unlock(&g_audio_mutex);
    return (jint)n;
}

JNIEXPORT void JNICALL
Java_app_arcadia_Bridge_nativeSetInput(JNIEnv *, jobject /* thiz */, jint mask) {
    g_input_mask = (uint32_t)mask;
}

JNIEXPORT void JNICALL
Java_app_arcadia_Bridge_nativeSetOption(JNIEnv *env, jobject /* thiz */,
                                        jstring key, jstring value) {
    const char *k = env->GetStringUTFChars(key, nullptr);
    const char *v = env->GetStringUTFChars(value, nullptr);
    if (k && v) {
        g_var_overrides[k] = v;
        g_var_updated = true;
    }
    if (k) env->ReleaseStringUTFChars(key, k);
    if (v) env->ReleaseStringUTFChars(value, v);
}

/* v0.2.1: bridge-side Butterworth low-pass. [enabled] turns the
 * filter on/off; [cutoffHz] is the slider-mapped cutoff
 * (CoreOptions.butterworthCutoffHz — 40% is 10 kHz);
 * [sampleRateHz] is the session's rate from AV info. The core
 * filter is disabled whenever this is on (CoreOptions), so the
 * two never stack. Reconfigure under the audio mutex: the
 * callback holds it while filtering. */
JNIEXPORT void JNICALL
Java_app_arcadia_Bridge_nativeSetButterworth(JNIEnv *, jobject /* thiz */,
                                            jboolean enabled, jint cutoffHz,
                                            jint sampleRateHz) {
    pthread_mutex_lock(&g_audio_mutex);
    const double cutoff = cutoffHz > 0 ? (double)cutoffHz : 10000.0;
    const double rate = sampleRateHz > 0 ? (double)sampleRateHz : 44100.0;
    g_bw_left.configure(rate, cutoff);
    g_bw_right.configure(rate, cutoff);
    g_bw_enabled.store(enabled == JNI_TRUE);
    g_bw_reset.store(true);
    pthread_mutex_unlock(&g_audio_mutex);
}

JNIEXPORT jlong JNICALL
Java_app_arcadia_Bridge_nativeSerializeSize(JNIEnv *, jobject /* thiz */) {
    if (!g_core) return 0;
    return (jlong)p_serialize_size();
}

JNIEXPORT jbyteArray JNICALL
Java_app_arcadia_Bridge_nativeSerialize(JNIEnv *env, jobject /* thiz */) {
    if (!g_core) return nullptr;
    size_t size = p_serialize_size();
    if (size == 0) return nullptr;
    std::vector<uint8_t> buf(size);
    if (!p_serialize(buf.data(), size)) return nullptr;
    jbyteArray out = env->NewByteArray((jsize)size);
    if (out) env->SetByteArrayRegion(out, 0, (jsize)size, (const jbyte *)buf.data());
    return out;
}

JNIEXPORT jboolean JNICALL
Java_app_arcadia_Bridge_nativeUnserialize(JNIEnv *env, jobject /* thiz */, jbyteArray data) {
    if (!g_core || !data) return JNI_FALSE;
    jsize len = env->GetArrayLength(data);
    std::vector<uint8_t> buf((size_t)len);
    env->GetByteArrayRegion(data, 0, len, (jbyte *)buf.data());
    return p_unserialize(buf.data(), buf.size()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jlong JNICALL
Java_app_arcadia_Bridge_nativeMemorySize(JNIEnv *, jobject /* thiz */, jint kind) {
    if (!g_core) return 0;
    return (jlong)p_get_memory_size((unsigned)kind);
}

JNIEXPORT jbyteArray JNICALL
Java_app_arcadia_Bridge_nativeReadMemory(JNIEnv *env, jobject /* thiz */, jint kind) {
    if (!g_core) return nullptr;
    size_t size = p_get_memory_size((unsigned)kind);
    if (size == 0) return nullptr;
    void *data = p_get_memory_data((unsigned)kind);
    if (!data) return nullptr;
    jbyteArray out = env->NewByteArray((jsize)size);
    if (out) env->SetByteArrayRegion(out, 0, (jsize)size, (const jbyte *)data);
    return out;
}

JNIEXPORT jboolean JNICALL
Java_app_arcadia_Bridge_nativeWriteMemory(JNIEnv *env, jobject /* thiz */,
                                          jint kind, jbyteArray data) {
    if (!g_core || !data) return JNI_FALSE;
    size_t size = p_get_memory_size((unsigned)kind);
    if (size == 0) return JNI_FALSE;
    void *dst = p_get_memory_data((unsigned)kind);
    if (!dst) return JNI_FALSE;
    jsize len = env->GetArrayLength(data);
    if ((size_t)len > size) len = (jsize)size;
    std::vector<uint8_t> buf((size_t)len);
    env->GetByteArrayRegion(data, 0, len, (jbyte *)buf.data());
    memcpy(dst, buf.data(), buf.size());
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_app_arcadia_Bridge_nativeReset(JNIEnv *, jobject /* thiz */) {
    if (g_core) p_reset();
}

JNIEXPORT void JNICALL
Java_app_arcadia_Bridge_nativeUnloadGame(JNIEnv *, jobject /* thiz */) {
    if (g_core) p_unload_game();
}

JNIEXPORT void JNICALL
Java_app_arcadia_Bridge_nativeDeinit(JNIEnv *, jobject /* thiz */) {
    if (!g_core) return;
    p_deinit();
    dlclose(g_core);
    g_core = nullptr;
    clear_core_pointers();
    g_var_defaults.clear();
    g_var_overrides.clear();
    g_bw_enabled.store(false);
    g_bw_reset.store(true);
    g_frame_new = false;
    pthread_mutex_lock(&g_audio_mutex);
    g_audio_head = g_audio_tail = 0;
    pthread_mutex_unlock(&g_audio_mutex);
}

JNIEXPORT jstring JNICALL
Java_app_arcadia_Bridge_nativeLastError(JNIEnv *env, jobject /* thiz */) {
    return env->NewStringUTF(g_last_error.c_str());
}

}  // extern "C"
