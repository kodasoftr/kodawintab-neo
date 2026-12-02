cmake_minimum_required(VERSION 3.22.1)
project(koda_native LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(koda_native SHARED
    koda_jni_bridge.cpp
)

find_library(log-lib log)
find_library(android-lib android)
find_library(gles3-lib GLESv3)
find_library(egl-lib EGL)

target_link_libraries(koda_native
    ${log-lib}
    ${android-lib}
    ${gles3-lib}
    ${egl-lib}
)
