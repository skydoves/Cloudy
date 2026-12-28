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
package com.skydoves.cloudy.corpus

import com.skydoves.cloudy.internal.CachedProgram
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageCompiler
import com.skydoves.cloudy.internal.bindUniforms
import com.skydoves.cloudy.internal.createBackendProgram
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.Surface

/** The defects that the Skia platforms (iOS, macOS, desktop, web) share. */
internal val SKIKO_DEFECTS: Set<KnownDefect> = setOf(KnownDefect.DrawsWrong)

/** Filters the corpus image with [case] through the product's own program and uniform binding. */
internal fun renderWithSkiko(case: ShaderCase): (x: Int, y: Int) -> Int {
  val compiled = MirageCompiler.compile(case.shader, Dialect.Sksl)
  val program = checkNotNull(createBackendProgram(compiled))
  val size = CORPUS_SIZE.toFloat()
  bindUniforms(
    CachedProgram(compiled, program),
    case.shader.uniformsFactory(),
    uniformsBlock = case.uniformsBlock,
    width = size,
    height = size,
    density = 1f,
    time = 0f,
  )
  return drawOverCorpusContent(program.builder)::getColor
}

/** The corpus image, filtered by the runtime effect of [builder]. */
internal fun drawOverCorpusContent(builder: RuntimeShaderBuilder): Bitmap {
  val surface = Surface.makeRasterN32Premul(CORPUS_SIZE, CORPUS_SIZE)
  val canvas = surface.canvas
  val filter = ImageFilter.makeRuntimeShader(builder, "content", null)
  canvas.saveLayer(null, Paint().apply { imageFilter = filter })
  val texel = Paint().apply { isAntiAlias = false }
  for (y in 0 until CORPUS_SIZE) {
    for (x in 0 until CORPUS_SIZE) {
      texel.color = corpusContentArgb(x, y)
      canvas.drawRect(Rect.makeXYWH(x.toFloat(), y.toFloat(), 1f, 1f), texel)
    }
  }
  canvas.restore()
  val pixels = Bitmap()
  pixels.allocN32Pixels(CORPUS_SIZE, CORPUS_SIZE)
  surface.readPixels(pixels, 0, 0)
  surface.close()
  return pixels
}
