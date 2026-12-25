cmake_minimum_required(VERSION 3.22.1)
project(PP4DAndroid C)

set_property(GLOBAL PROPERTY JOB_POOLS compile_pool=2 link_pool=1)
set(CMAKE_JOB_POOL_COMPILE compile_pool)
set(CMAKE_JOB_POOL_LINK link_pool)

add_library(SDL3::SDL3 SHARED IMPORTED)
set_target_properties(SDL3::SDL3 PROPERTIES
    IMPORTED_LOCATION "${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libSDL3.so"
    INTERFACE_INCLUDE_DIRECTORIES "${CMAKE_CURRENT_SOURCE_DIR}/third_party/sdl3/include"
)

get_filename_component(P4D_ENGINE "${CMAKE_CURRENT_SOURCE_DIR}/../../../../../Engine" ABSOLUTE)

file(GLOB GAME_V100_SRCS "${P4D_ENGINE}/game/*.c")
file(GLOB GAME_V101_SRCS "${P4D_ENGINE}/game_v101/*.c")
file(GLOB MOD_SRCS "${P4D_ENGINE}/modules/*.c")
file(GLOB CORE_SRCS "${P4D_ENGINE}/runtime/core/*.c") # includes mods.c, cheats.c, p4d_version.c
file(GLOB GFX_SRCS "${P4D_ENGINE}/runtime/gfx/*.c")
file(GLOB AUDIO_SRCS "${P4D_ENGINE}/runtime/audio/*.c")
file(GLOB MEDIA_SRCS "${P4D_ENGINE}/runtime/media/*.c")
file(GLOB INPUT_SRCS "${P4D_ENGINE}/runtime/input/*.c")
file(GLOB UI_SRCS "${P4D_ENGINE}/runtime/ui/*.c")
file(GLOB NET_SRCS "${P4D_ENGINE}/runtime/net/*.c")
file(GLOB STUB_SRCS "${P4D_ENGINE}/runtime/stubs/*.c")
file(GLOB ATRAC9_SRCS "${P4D_ENGINE}/third_party/libatrac9/*.c")

add_library(p4d SHARED
    ${MOD_SRCS}
    "${P4D_ENGINE}/loader/p4d_loader.c"
    "${P4D_ENGINE}/vfs/p4d_vfs.c"
    ${CORE_SRCS}
    ${GFX_SRCS}
    ${AUDIO_SRCS}
    ${MEDIA_SRCS}
    ${INPUT_SRCS}
    ${UI_SRCS}
    ${NET_SRCS}
    ${STUB_SRCS}
    ${ATRAC9_SRCS}
    "${P4D_ENGINE}/runtime/platform/platform_posix.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/p4d_android_main.c"
)

target_include_directories(p4d PRIVATE
    "${P4D_ENGINE}"
    "${P4D_ENGINE}/include"
    "${P4D_ENGINE}/game"
    "${P4D_ENGINE}/modules"
    "${P4D_ENGINE}/loader"
    "${P4D_ENGINE}/vfs"
    "${P4D_ENGINE}/runtime/core"
    "${P4D_ENGINE}/runtime/gfx"
    "${P4D_ENGINE}/runtime/audio"
    "${P4D_ENGINE}/runtime/media"
    "${P4D_ENGINE}/runtime/input"
    "${P4D_ENGINE}/runtime/ui"
    "${P4D_ENGINE}/runtime/net"
    "${P4D_ENGINE}/runtime/stubs"
    "${P4D_ENGINE}/runtime/platform"
)

target_compile_definitions(p4d PRIVATE
    _FILE_OFFSET_BITS=64
)

target_compile_options(p4d PRIVATE
    -O2
    -ffp-contract=off
    -w
)

target_link_libraries(p4d PRIVATE
    SDL3::SDL3
    mediandk
    z
    dl
    log
    android
    m
)

add_library(p4d_v100 SHARED ${GAME_V100_SRCS})
target_include_directories(p4d_v100 PRIVATE
    "${P4D_ENGINE}"
    "${P4D_ENGINE}/include"
    "${P4D_ENGINE}/game"
    "${P4D_ENGINE}/runtime/core"
    "${P4D_ENGINE}/runtime/platform"
)
target_compile_definitions(p4d_v100 PRIVATE _FILE_OFFSET_BITS=64)
target_compile_options(p4d_v100 PRIVATE -O2 -ffp-contract=off -w)
target_link_libraries(p4d_v100 PRIVATE p4d)

add_library(p4d_v101 SHARED ${GAME_V101_SRCS})
target_include_directories(p4d_v101 PRIVATE
    "${P4D_ENGINE}"
    "${P4D_ENGINE}/include"
    "${P4D_ENGINE}/game_v101"
    "${P4D_ENGINE}/runtime/core"
    "${P4D_ENGINE}/runtime/platform"
)
target_compile_definitions(p4d_v101 PRIVATE _FILE_OFFSET_BITS=64)
target_compile_options(p4d_v101 PRIVATE -O2 -ffp-contract=off -w)
target_link_libraries(p4d_v101 PRIVATE p4d)
