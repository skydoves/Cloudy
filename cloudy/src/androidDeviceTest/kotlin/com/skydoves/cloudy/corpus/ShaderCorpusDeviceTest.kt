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

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.test.filters.SdkSuppress
import com.skydoves.cloudy.corpus.KnownDefect.DrawsWrong
import com.skydoves.cloudy.corpus.KnownDefect.GlesDoesNotCompile
import com.skydoves.cloudy.corpus.KnownDefect.RepeatsTheEdge
import com.skydoves.cloudy.internal.CachedProgram
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageCompiler
import com.skydoves.cloudy.internal.asContentRenderEffect
import com.skydoves.cloudy.internal.bindUniforms
import com.skydoves.cloudy.internal.createBackendProgram
import com.skydoves.cloudy.internal.prepareGlesBlit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** Draws the shader corpus with the backend of the running Android version. */
@SdkSuppress(minSdkVersion = 29)
internal class ShaderCorpusDeviceTest {

  private val usesGles = Build.VERSION.SDK_INT < 33

  private val defects = buildSet {
    add(DrawsWrong)
    if (Build.VERSION.SDK_INT < 35) add(RepeatsTheEdge)
  }

  @Test
  fun drawsTheHandWrittenCases() = assertDrawn(agslCases)

  @Test
  fun drawsTheEdgeCases() = assertDrawn(edgeCases)

  @Test
  fun drawsTheTracedCases() = assertDrawn(tracedCases)

  private fun assertDrawn(cases: List<ShaderCase>) {
    // Whether a driver accepts invalid GLSL ES varies, so the reference compiler checks those on desktop.
    val runnable = cases.filterNot { usesGles && GlesDoesNotCompile in it.known }
    val surprises = checkCorpus(runnable, defects) { case ->
      val drawn = if (usesGles) renderWithGles(case) else renderWithAgsl(case)
      drawn?.let { it::getPixel }
    }
    assertEquals("", surprises.joinToString("\n"))
  }
}

private val content: Bitmap by lazy {
  Bitmap.createBitmap(CORPUS_SIZE, CORPUS_SIZE, Bitmap.Config.ARGB_8888).apply {
    for (y in 0 until CORPUS_SIZE) {
      for (x in 0 until CORPUS_SIZE) setPixel(x, y, corpusContentArgb(x, y))
    }
  }
}

private fun renderWithGles(case: ShaderCase): Bitmap? {
  val compiled = MirageCompiler.compile(case.shader, Dialect.GlslEs)
  val program = createBackendProgram(compiled) ?: return null
  val size = CORPUS_SIZE.toFloat()
  val blit = program.prepareGlesBlit(
    CachedProgram(compiled, program),
    case.shader.uniformsFactory(),
    uniformsBlock = null,
    width = size,
    height = size,
    density = 1f,
    time = 0f,
  ) ?: return null
  val input = content.asImageBitmap()
  // The blit returns its input when the program fails.
  return runBlocking { blit(input) }.takeIf { it !== input }?.asAndroidBitmap()
}

@RequiresApi(33)
private fun renderWithAgsl(case: ShaderCase): Bitmap? {
  val compiled = MirageCompiler.compile(case.shader, Dialect.Agsl)
  val program = createBackendProgram(compiled) ?: return null
  val size = CORPUS_SIZE.toFloat()
  bindUniforms(
    CachedProgram(compiled, program),
    case.shader.uniformsFactory(),
    uniformsBlock = null,
    width = size,
    height = size,
    density = 1f,
    time = 0f,
  )
  val filtered = RenderNode("filtered").apply {
    setPosition(0, 0, CORPUS_SIZE, CORPUS_SIZE)
    setRenderEffect(program.asContentRenderEffect().asAndroidRenderEffect())
    beginRecording().drawBitmap(content, 0f, 0f, null)
    endRecording()
  }
  val root = RenderNode("root").apply {
    setPosition(0, 0, CORPUS_SIZE, CORPUS_SIZE)
    beginRecording().drawRenderNode(filtered)
    endRecording()
  }
  return readBack(root)
}

/** Draws [root] on the GPU, because a software canvas cannot run a `RuntimeShader`. */
@RequiresApi(33)
private fun readBack(root: RenderNode): Bitmap {
  val usage = HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE
  val reader =
    ImageReader.newInstance(CORPUS_SIZE, CORPUS_SIZE, PixelFormat.RGBA_8888, 2, usage)
  val renderer = HardwareRenderer().apply {
    setSurface(reader.surface)
    setContentRoot(root)
  }
  try {
    renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
    return checkNotNull(reader.acquireNextImage()) { "no frame" }.use { image ->
      checkNotNull(image.hardwareBuffer).use { buffer ->
        val frame = Bitmap.wrapHardwareBuffer(buffer, ColorSpace.get(ColorSpace.Named.SRGB))
        checkNotNull(frame).copy(Bitmap.Config.ARGB_8888, false)
      }
    }
  } finally {
    renderer.destroy()
    reader.close()
  }
}
