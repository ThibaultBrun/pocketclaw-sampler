cmake_minimum_required(VERSION 3.22.1)
project(pocketclaw)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Oboe is pulled in as a prefab package from the com.google.oboe:oboe AAR.
find_package(oboe REQUIRED CONFIG)

add_library(pocketclaw SHARED
        native_bridge.cpp
        AudioEngine.cpp
        Voice.cpp
        Mixer.cpp
        WavIo.cpp)

target_link_libraries(pocketclaw
        oboe::oboe
        android
        log)

target_compile_options(pocketclaw PRIVATE
        -Wall -Wextra -ffast-math -O3)

# Support 16 KB page sizes (Pixel 8/8a and newer). Aligns the shared library's
# LOAD segments to 16 KB so Android 15+ devices load it without warnings.
target_link_options(pocketclaw PRIVATE
        "-Wl,-z,max-page-size=16384"
        "-Wl,-z,common-page-size=16384")
