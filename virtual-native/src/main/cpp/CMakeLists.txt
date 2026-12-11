# Sienna Virtual - CMake Configuration for Native Libraries
# Builds libsienna_hook.so and libsienna_vfs.so

cmake_minimum_required(VERSION 3.22.1)
project(sienna_virtual_native LANGUAGES C CXX)

# Set C++ standard
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

# Output directories
set(CMAKE_LIBRARY_OUTPUT_DIRECTORY ${CMAKE_BINARY_DIR}/${ANDROID_ABI})
set(CMAKE_RUNTIME_OUTPUT_DIRECTORY ${CMAKE_BINARY_DIR}/${ANDROID_ABI})

# Android log library
find_library(log-lib log)

# Android native_app_glue for JNI
find_library(android-lib android)

# Include directories
include_directories(
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${CMAKE_CURRENT_SOURCE_DIR}/include
)

# ============================================================
# libsienna_hook.so - PLT Hooking Framework & Binder Interception
# ============================================================
add_library(
    sienna_hook
    SHARED
    hook/native_hook.cpp
    hook/plt_hook.cpp
    hook/binder_hook.cpp
    hook/jni_bridge.cpp
)

target_link_libraries(
    sienna_hook
    ${log-lib}
    ${android-lib}
    dl
)

# Linker flags for PLT hooking
target_link_options(sienna_hook PRIVATE
    -Wl,--export-dynamic
    -Wl,--no-as-needed
)

# ============================================================
# libsienna_vfs.so - Virtual File System Redirection
# Contains file operation hooks (open, stat, etc.) and path resolution
# ============================================================
add_library(
    sienna_vfs
    SHARED
    vfs/file_redirector.cpp
    vfs/path_resolver.cpp
    vfs/vfs_jni.cpp
)

target_link_libraries(
    sienna_vfs
    ${log-lib}
    ${android-lib}
    dl
    sienna_hook  # Link against hook library for PLT hook functions
)

# ============================================================
# Install headers for JNI access
# ============================================================
install(FILES
    ${CMAKE_CURRENT_SOURCE_DIR}/include/sienna_hook.h
    ${CMAKE_CURRENT_SOURCE_DIR}/include/sienna_vfs.h
    DESTINATION include
)