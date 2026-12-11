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
