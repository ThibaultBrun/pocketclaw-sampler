cmake_minimum_required(VERSION 3.22.1)
project(pocketclaw)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Build Oboe from source so it inherits our 16 KB page alignment (the prebuilt
# Maven AAR ships 4 KB-aligned .so which Android 15 / Pixel 8a warns about).
set(OBOE_DIR ${CMAKE_CURRENT_SOURCE_DIR}/third_party/oboe)
add_subdirectory(${OBOE_DIR} ./oboe)

add_library(pocketclaw SHARED
        native_bridge.cpp
        AudioEngine.cpp
        Voice.cpp
        Mixer.cpp
        WavIo.cpp
        TimeStretch.cpp)

target_include_directories(pocketclaw PRIVATE ${OBOE_DIR}/include)

target_link_libraries(pocketclaw
        oboe
        android
        log)

target_compile_options(pocketclaw PRIVATE
        -Wall -Wextra -ffast-math -O3)

# Support 16 KB page sizes (Pixel 8/8a and newer).
target_link_options(pocketclaw PRIVATE
        "-Wl,-z,max-page-size=16384"
        "-Wl,-z,common-page-size=16384")

# Also force 16 KB alignment on the Oboe target we build from source.
target_link_options(oboe PRIVATE
        "-Wl,-z,max-page-size=16384"
        "-Wl,-z,common-page-size=16384")
