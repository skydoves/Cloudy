/*
 * Designed and developed by 2022 skydoves (Jaewoong Eum)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
@file:OptIn(ExperimentalMirage::class)

package com.skydoves.cloudy.internal

import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.edsl.ShaderType

/**
 * What the library tells a shader about each draw. The compiler declares the ones that a kernel names, in this
 * order, and [bindUniformsInto] writes exactly those: Android refuses to write a uniform that a program does not
 * declare. A raw shader declares them itself.
 *
 * @property uniformName The name in the shader source.
 */
internal enum class FrameUniform(val uniformName: String, val type: ShaderType) {
  /** The size of the target in px. */
  Resolution("mirageResolution", ShaderType.Float2),

  /** The seconds of the clock. A shader that reads it draws again in each frame while the clock runs. */
  Time("mirageTime", ShaderType.Float1),

  /** How many px a dp has. */
  Density("mirageDensity", ShaderType.Float1),
}

/** The names of the [FrameUniform]s. */
internal val FRAME_UNIFORM_NAMES: Set<String> = FrameUniform.entries.map { it.uniformName }.toSet()
