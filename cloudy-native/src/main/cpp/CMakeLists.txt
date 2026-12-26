# Copyright (C) 2021 The Android Open Source Project
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#      http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

cmake_minimum_required(VERSION 3.10.2)

project("RenderScript Toolkit")

enable_language(ASM)

set(CMAKE_CXX_FLAGS "-Wall -Wextra ${CMAKE_CXX_FLAGS}")

if(CMAKE_SYSTEM_PROCESSOR STREQUAL armv7-a)
    add_definitions(-DARCH_ARM_USE_INTRINSICS)
    set(ASM_SOURCES Blur_neon.S)
endif()

if(CMAKE_SYSTEM_PROCESSOR STREQUAL aarch64)
    add_definitions(-DARCH_ARM_USE_INTRINSICS)
    set(ASM_SOURCES Blur_advsimd.S)
endif()

# SSSE3 is part of the Android x86 and x86_64 ABI baseline, so -mssse3 is safe on
# every device for these ABIs. Function entry is still runtime-gated by
# cpuSupportsSimd() (see Utils.cpp / TaskProcessor.cpp) as a second guard.
if(CMAKE_SYSTEM_PROCESSOR STREQUAL i686 OR CMAKE_SYSTEM_PROCESSOR STREQUAL x86_64)
    add_definitions(-DARCH_X86_HAVE_SSSE3)
    add_compile_options(-mssse3)
    set(X86_SOURCES x86.cpp)
endif()

add_library(renderscript-toolkit SHARED
            BackgroundBlur.cpp
            Blur.cpp
            JniEntryPoints.cpp
            RenderScriptToolkit.cpp
            TaskProcessor.cpp
            Utils.cpp
            ${ASM_SOURCES}
            ${X86_SOURCES})

target_compile_options(renderscript-toolkit PRIVATE
                       -fvisibility=hidden -ffunction-sections -fdata-sections)

# The version script also hides the statically linked libc++, which visibility flags do not reach, and
# that is what lets --gc-sections drop most of it.
set_target_properties(renderscript-toolkit PROPERTIES
                      LINK_FLAGS "-Wl,--gc-sections -Wl,--version-script=${CMAKE_CURRENT_SOURCE_DIR}/exports.map"
                      LINK_DEPENDS ${CMAKE_CURRENT_SOURCE_DIR}/exports.map)

target_link_libraries(renderscript-toolkit cpufeatures jnigraphics log)

include(AndroidNdkModules)
android_ndk_import_module_cpufeatures()
