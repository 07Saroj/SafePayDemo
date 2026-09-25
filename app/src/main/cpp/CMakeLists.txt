cmake_minimum_required(VERSION 3.22.1)
project("transcriptapp")

# Force Release build if not specified
if(NOT CMAKE_BUILD_TYPE)
    set(CMAKE_BUILD_TYPE Release CACHE STRING "Build type" FORCE)
endif()

# Performance Optimization Flags for Android ARM
# NOTE: -ffast-math is replaced with individual flags because ggml requires non-finite math (Inf/NaN)
set(CMAKE_CXX_FLAGS "${CMAKE_CXX_FLAGS} -O3 -fno-finite-math-only -flto")
set(CMAKE_C_FLAGS "${CMAKE_C_FLAGS} -O3 -fno-finite-math-only -flto")

# Enable ARM NEON vectorization and hardware acceleration
if(ANDROID_ABI STREQUAL "arm64-v8a")
    set(CMAKE_CXX_FLAGS "${CMAKE_CXX_FLAGS} -march=armv8-a+simd")
    add_definitions(-D__ARM_NEON)
elseif(ANDROID_ABI STREQUAL "armeabi-v7a")
    set(CMAKE_CXX_FLAGS "${CMAKE_CXX_FLAGS} -march=armv7-a -mfloat-abi=softfp -mfpu=neon")
    add_definitions(-D__ARM_NEON)
endif()

# Disable whisper.cpp examples and tests to avoid unnecessary dependencies
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "whisper: build examples" FORCE)
set(WHISPER_BUILD_TESTS OFF CACHE BOOL "whisper: build tests" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "whisper: build server example" FORCE)

# Build whisper.cpp as a shared library so it can be loaded by System.loadLibrary
set(BUILD_SHARED_LIBS ON CACHE BOOL "Build shared libraries" FORCE)

# Add the whisper.cpp directory
add_subdirectory(whisper.cpp)

# Add our JNI bridge to the whisper library target
target_sources(whisper PRIVATE whisper-bridge.cpp)

# Link the Android log library for logging from C++
target_link_libraries(whisper PRIVATE log)

# Ensure the bridge can find whisper.h
target_include_directories(whisper PRIVATE whisper.cpp/include)
