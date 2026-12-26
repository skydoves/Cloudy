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

package com.skydoves.cloudy

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageProgramCache
import com.skydoves.cloudy.internal.bindUniforms
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.jetbrains.skia.Surface

private class MaskUniforms : ShaderUniforms() {
  val mask by texture()
}

/** A texture child is part of the program shared by every node, so each bind has to replace it. */
internal class MirageTextureBindingTest :
  FunSpec({

    val shader = MirageShader.generate(
      name = "mask",
      uniformsFactory = ::MaskUniforms,
      agsl = MASK_MAIN,
      sksl = MASK_MAIN,
    )

    test("a null texture does not keep the one from an earlier draw") {
      val program = MirageProgramCache.obtain(shader, Dialect.Sksl).shouldNotBeNull()

      fun draw(mask: ImageBitmap?): Int {
        bindUniforms(program, MaskUniforms(), { (this as MaskUniforms).mask(mask) }, 4f, 4f, 1f, 0f)
        val surface = Surface.makeRasterN32Premul(4, 4)
        surface.canvas.drawPaint(
          org.jetbrains.skia.Paint().apply { this.shader = program.backend.builder.makeShader() },
        )
        return org.jetbrains.skia.Bitmap.makeFromImage(surface.makeImageSnapshot()).getColor(2, 2)
      }

      draw(solid(Color.Red)) shouldBe 0xFFFF0000.toInt()
      draw(null) shouldBe 0
      draw(solid(Color.Green)) shouldBe 0xFF00FF00.toInt()
    }
  })

private fun solid(color: Color): ImageBitmap = ImageBitmap(4, 4).also {
  Canvas(it).drawRect(0f, 0f, 4f, 4f, Paint().apply { this.color = color })
}

private const val MASK_MAIN = "half4 main(float2 xy) { return mask.eval(xy); }"
