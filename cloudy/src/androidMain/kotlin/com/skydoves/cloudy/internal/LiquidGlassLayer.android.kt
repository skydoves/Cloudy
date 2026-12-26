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

import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.unit.Density
import com.skydoves.cloudy.LiquidGlassParams
import com.skydoves.cloudy.LiquidGlassShaderSource
import com.skydoves.cloudy.writeUniforms

/** Shared by every lens: a lens writes all uniforms and makes its effect, which copies them, in one go. */
@get:RequiresApi(Build.VERSION_CODES.TIRAMISU)
private val runtimeShader: RuntimeShader? by lazy {
  try {
    RuntimeShader(LiquidGlassShaderSource.AGSL)
  } catch (e: Exception) {
    Log.w("LiquidGlass", "RuntimeShader compilation failed", e)
    null
  }
}

/** Null below API 33, which has no RuntimeShader, and in a preview, which cannot run it. */
internal actual fun liquidGlassRenderEffect(
  params: LiquidGlassParams,
  size: Size,
  density: Density,
  inspecting: Boolean,
): RenderEffect? {
  if (inspecting || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
  val shader = runtimeShader ?: return null
  params.writeUniforms(
    resolution = size,
    density = density,
    float = { name, value -> shader.setFloatUniform(name, value) },
    float2 = { name, x, y -> shader.setFloatUniform(name, x, y) },
    float4 = { name, x, y, z, w -> shader.setFloatUniform(name, x, y, z, w) },
  )
  // "content" binds to the underlying layer.
  return android.graphics.RenderEffect
    .createRuntimeShaderEffect(shader, "content")
    .asComposeRenderEffect()
}
