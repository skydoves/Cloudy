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
package com.skydoves.cloudy.internal

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.unit.Density
import com.skydoves.cloudy.LiquidGlassParams
import com.skydoves.cloudy.LiquidGlassShaderSource
import com.skydoves.cloudy.writeUniforms
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

/**
 * Shared by every lens: a lens writes all uniforms and makes its filter, which copies them, in one go.
 *
 * A shader that fails to compile leaves the content without glass rather than crashing the host. The
 * shipped SKSL is known to compile. This is the inverse of MirageBackendProgram.skiko, which throws,
 * because there the source is the caller's.
 */
private val shaderBuilder: RuntimeShaderBuilder? by lazy {
  try {
    RuntimeShaderBuilder(RuntimeEffect.makeForShader(LiquidGlassShaderSource.SKSL))
  } catch (e: Exception) {
    null
  }
}

internal actual fun liquidGlassRenderEffect(
  params: LiquidGlassParams,
  size: Size,
  density: Density,
  inspecting: Boolean,
): RenderEffect? {
  val builder = shaderBuilder ?: return null
  params.writeUniforms(
    resolution = size,
    density = density,
    float = { name, value -> builder.uniform(name, value) },
    float2 = { name, x, y -> builder.uniform(name, x, y) },
    float4 = { name, x, y, z, w -> builder.uniform(name, x, y, z, w) },
  )
  // "content" binds to the underlying content (null input = source content).
  // A fresh ImageFilter per draw is inherent to skiko's RenderEffect model: the layer's renderEffect
  // setter neither reuses nor closes the prior filter, so we cannot close ours. skiko reclaims the
  // orphaned native filter via its phantom-reference cleaner thread.
  return ImageFilter
    .makeRuntimeShader(runtimeShaderBuilder = builder, shaderName = "content", input = null)
    .asComposeRenderEffect()
}
