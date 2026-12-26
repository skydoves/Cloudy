# Builds the CPU blur for the machine that runs the test, without the NDK. Needs clang on Linux:
#   cmake -B build -S cloudy-native/src/test/cpp -DCMAKE_C_COMPILER=clang -DCMAKE_CXX_COMPILER=clang++
#   cmake --build build
#   build/blur-bounds
cmake_minimum_required(VERSION 3.10.2)

project(BlurBounds CXX ASM)

set(MAIN ${CMAKE_CURRENT_SOURCE_DIR}/../../main/cpp)

add_executable(blur-bounds
               BlurBoundsTest.cpp
               ${MAIN}/BackgroundBlur.cpp
               ${MAIN}/Blur.cpp
               ${MAIN}/RenderScriptToolkit.cpp
               ${MAIN}/TaskProcessor.cpp)

if(CMAKE_SYSTEM_PROCESSOR MATCHES "^(aarch64|arm64)$")
    target_sources(blur-bounds PRIVATE ${MAIN}/Blur_advsimd.S)
    target_compile_definitions(blur-bounds PRIVATE ARCH_ARM_USE_INTRINSICS)
elseif(CMAKE_SYSTEM_PROCESSOR STREQUAL x86_64)
    target_sources(blur-bounds PRIVATE ${MAIN}/x86.cpp)
    target_compile_definitions(blur-bounds PRIVATE ARCH_X86_HAVE_SSSE3)
    # What the NDK turns on for x86_64. x86.cpp picks its instructions by these.
    target_compile_options(blur-bounds PRIVATE -msse4.2 -mpopcnt)
else()
    message(FATAL_ERROR "No SIMD blur to test on ${CMAKE_SYSTEM_PROCESSOR}")
endif()

target_include_directories(blur-bounds PRIVATE include ${MAIN})
target_compile_features(blur-bounds PRIVATE cxx_std_17)
# The sources get these headers through the NDK's libc++. Other standard libraries do not include them.
target_compile_options(blur-bounds PRIVATE
                       "$<$<COMPILE_LANGUAGE:CXX>:SHELL:-include algorithm -include cstdlib -include cstring -include functional>"
                       -O1 -g -fsanitize=address,undefined -fno-sanitize-recover=all)
find_package(Threads REQUIRED)
target_link_libraries(blur-bounds Threads::Threads -fsanitize=address,undefined)
