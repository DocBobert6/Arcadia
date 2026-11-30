# Arcadia — JNI bridge module.
#
# The bridge is a SEPARATE CMake module from the core: the core is a
# pinned prebuilt .so from the libretro buildbot (see
# core/CORE-PIN.md), never built from source in Phase 1, and never
# modified. The bridge dlopens it by file name at runtime (its
# SONAME is the generic "libretro.so"), so the core .so is NOT a
# link input here — it is only staged into jniLibs by CI alongside
# the bridge .so.
#
# Invoked by CI as:
#   cmake -S bridge/jni -B build-bridge \
#     -DCMAKE_TOOLCHAIN_FILE=$NDK/build/cmake/android.toolchain.cmake \
#     -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-21 \
#     -DCMAKE_BUILD_TYPE=Release
cmake_minimum_required(VERSION 3.10)
project(arcadia-bridge)

add_library(arcadia-bridge SHARED bridge.cpp)
target_link_libraries(arcadia-bridge dl log)
