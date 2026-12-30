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

package com.skydoves.cloudy.corpus

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.test.filters.SdkSuppress
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageClock
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.internal.AndroidBackend
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageProgramCache
import com.skydoves.cloudy.internal.Stage
import com.skydoves.cloudy.internal.bindUniforms
import com.skydoves.cloudy.internal.mirageElement
import com.skydoves.cloudy.internal.prepareGlesBlit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

internal class StageBindingDeviceTest {
  private class Shade : ShaderUniforms() {
    val intensity by uniform(0f)
  }

  private class OverlayShade : ShaderUniforms() {
    val intensity by uniform(0f)
    val content by texture()
  }

  private val shader = MirageShader.imageFilter(
    "shade",
    ::Shade,
    "half4 main(float2 p) { return half4(intensity, 0, 0, 1); }",
  )

  private fun stage(level: Float) = mirageElement(null, MirageClock.Paused, true) {
    filter(shader) { intensity(level) }
  }.create().stages.single() as Stage.ProgramFilter

  @Test
  @SdkSuppress(minSdkVersion = 33)
  fun reenableKeepsTheShaderAndRefreshesThePixel() {
    fun element(enabled: Boolean, value: Float) = mirageElement(null, MirageClock.Paused, enabled) {
      filter(shader) { intensity(value) }
    }
    val node = element(true, 0f).create()
    fun render(expected: Int): AndroidBackend.Agsl {
      val stage = node.stages.single() as Stage.ProgramFilter
      val program = checkNotNull(stage.program)
      bindUniforms(program, stage.uniforms, stage.uniformsBlock, 32f, 32f, 1f, 0f)
      assertEquals(expected, drawBoundProgram(program.backend).getPixel(0, 0))
      return program.backend.backend as AndroidBackend.Agsl
    }
    val first = render(0xFF000000.toInt())
    element(false, 1f).update(node)
    element(true, 1f).update(node)
    assertSame(first.shader, render(0xFFFF0000.toInt()).shader)
  }

  @Test
  @SdkSuppress(minSdkVersion = 33)
  fun twoRenderThreads() {
    fun bind(stage: Stage.ProgramFilter) {
      bindUniforms(
        checkNotNull(stage.program),
        stage.uniforms,
        stage.uniformsBlock,
        32f,
        32f,
        1f,
        0f,
      )
    }
    val a = stage(0f)
    val b = stage(1f)
    val worker = Executors.newSingleThreadExecutor()
    try {
      repeat(3) {
        bind(a)
        worker.submit { bind(b) }.get(10, TimeUnit.SECONDS)
        val black = drawBoundProgram(checkNotNull(a.program).backend)
        val red = drawBoundProgram(checkNotNull(b.program).backend)
        assertEquals(0xFF000000.toInt(), black.getPixel(0, 0))
        assertEquals(0xFFFF0000.toInt(), red.getPixel(0, 0))
      }
    } finally {
      worker.shutdownNow()
    }
  }

  @Test
  @SdkSuppress(minSdkVersion = 29, maxSdkVersion = 32)
  fun rawCannotBorrowGlesAndPreparedFramesKeepTheirBindings() {
    val a = stage(0f)
    val b = stage(1f)
    val cached = checkNotNull(a.program)
    val raw = MirageShader.raw("copy", ::Shade, cached.compiled.source)
    assertNull(MirageProgramCache.obtain(raw, Dialect.GlslEs))
    val overlay = MirageShader.generate("overlay", ::OverlayShade, shader.agsl)
    assertNull(MirageProgramCache.obtain(overlay, Dialect.GlslEs))
    val input = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).asImageBitmap()
    val blits = listOf(a, b).map { stage ->
      val program = checkNotNull(stage.program)
      checkNotNull(
        program.backend.prepareGlesBlit(
          program,
          stage.uniforms,
          stage.uniformsBlock,
          32f,
          32f,
          1f,
          0f,
        ) { 0f },
      )
    }
    for (i in listOf(1, 0)) {
      val frame = runBlocking { blits[i](input) }
      check(frame !== input)
      val expected = if (i == 0) 0xFF000000 else 0xFFFF0000
      assertEquals(expected.toInt(), frame.asAndroidBitmap().getPixel(0, 0))
    }
  }
}
