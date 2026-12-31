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
package com.skydoves.cloudy

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.skydoves.cloudy.internal.DrawingComparison
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random
import kotlin.system.measureNanoTime

/** What [DrawingComparison] notices below two layers, which is where Compose does not tell. */
@SdkSuppress(minSdkVersion = 26)
internal class DrawingComparisonTest {

  private val on = mutableStateOf(false)
  private lateinit var layer: GraphicsLayer

  private fun onMain(block: () -> Unit) =
    InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

  private fun compare(
    change: () -> Unit = { on.value = true },
    content: @Composable () -> Unit,
  ): Pair<Boolean, Boolean> {
    var still = true
    var changed = false
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      scenario.onActivity {
        on.value = false
        it.setContentView(
          ComposeView(it).apply {
            setContent {
              layer = rememberGraphicsLayer()
              val recorded = Modifier.drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
              }
              Box(Modifier.fillMaxSize().then(recorded)) {
                Box(Modifier.fillMaxSize().graphicsLayer()) {
                  Box(Modifier.size(200.dp).graphicsLayer()) { content() }
                }
              }
            }
          },
        )
      }
      Thread.sleep(SETTLE_MS)
      val comparison = DrawingComparison()
      onMain {
        comparison.hasChanged(layer)
        still = comparison.hasChanged(layer)
        change()
      }
      Thread.sleep(SETTLE_MS)
      onMain { changed = comparison.hasChanged(layer) }
    }
    return still to changed
  }

  private fun assertNoticed(name: String, content: @Composable () -> Unit) =
    assertEquals("$name: still, then changed", false to true, compare(content = content))

  private fun assertNoticedDrawing(name: String, draw: DrawScope.() -> Unit) =
    assertNoticed(name) { Canvas(Modifier.fillMaxSize()) { draw() } }

  @Test
  fun text() {
    assertNoticed("characters") { BasicText(if (on.value) "one" else "two") }
    assertNoticed("color") {
      BasicText(
        "one",
        style = androidx.compose.ui.text.TextStyle(if (on.value) Color.Red else Color.Blue),
      )
    }
  }

  /** What lies around a run of text, and its direction, change the shapes of its letters. */
  @Test
  fun textRuns() {
    val paint = android.graphics.Paint()
    fun assertRunNoticed(
      name: String,
      drawRun: android.graphics.Canvas.(changed: Boolean) -> Unit,
    ) = assertNoticedDrawing(name) {
      val changed = on.value
      drawIntoCanvas { it.nativeCanvas.drawRun(changed) }
    }
    val text = "abcd"
    val chars = text.toCharArray()
    assertRunNoticed("direction of a string") { drawTextRun(text, 1, 2, 0, 4, 0f, 9f, it, paint) }
    assertRunNoticed("context of a string") {
      drawTextRun(text, 1, 2, 0, if (it) 4 else 2, 0f, 9f, false, paint)
    }
    assertRunNoticed("letters around a run") {
      drawTextRun(if (it) "abcd" else "abce", 1, 2, 0, 4, 0f, 9f, false, paint)
    }
    assertRunNoticed("direction of an array") { drawTextRun(chars, 1, 1, 0, 4, 0f, 9f, it, paint) }
    assertRunNoticed("context of an array") {
      drawTextRun(chars, 1, 1, 0, if (it) 4 else 2, 0f, 9f, false, paint)
    }
  }

  @Test
  @SdkSuppress(minSdkVersion = 29)
  fun measuredTextRuns() {
    val paint = android.graphics.Paint()
    // Typed loosely: older versions could not load this class with the type in the signature of a lambda.
    val text: Any = android.graphics.text.MeasuredText.Builder("abcd".toCharArray())
      .appendStyleRun(paint, 4, false).build()
    fun DrawScope.drawRun(contextEnd: Int, isRtl: Boolean) = drawIntoCanvas {
      val measured = text as android.graphics.text.MeasuredText
      it.nativeCanvas.drawTextRun(measured, 1, 2, 0, contextEnd, 0f, 9f, isRtl, paint)
    }
    assertNoticedDrawing("direction of a measured text") { drawRun(contextEnd = 4, on.value) }
    assertNoticedDrawing("context of a measured text") { drawRun(if (on.value) 4 else 2, false) }
  }

  @Test
  fun glassOfAnotherSky() {
    assertNoticed("fallback color") {
      val color = if (on.value) Color.Red else Color.Blue
      Box(
        Modifier.size(50.dp)
          .mirage(sky = rememberSky(), fallback = MirageFallback.Solid(color)) {},
      )
    }
    assertNoticed("tint") {
      val color = if (on.value) Color.Red else Color.Blue
      Box(Modifier.size(50.dp).cloudy(sky = rememberSky(), radius = 9.dp, tint = color))
    }
    assertNoticed("shape") {
      val shape = if (on.value) CircleShape else RectangleShape
      Box(Modifier.size(50.dp).cloudy(sky = rememberSky(), radius = 9.dp, shape = shape))
    }
  }

  private class Oval : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
      Outline.Generic(Path().apply { addOval(size.toRect()) })
  }

  @Test
  fun sameShapeMadeAnew() {
    val result = compare {
      val shape = on.value.let { Oval() }
      Box(Modifier.size(50.dp).cloudy(sky = rememberSky(), radius = 9.dp, shape = shape))
    }
    assertEquals("still, then the same shape again", false to false, result)
  }

  @Test
  fun layerProperties() {
    val white = Modifier.size(50.dp).background(Color.White)
    assertNoticed("alpha") {
      Box(Modifier.graphicsLayer { alpha = if (on.value) 0.5f else 1f }.then(white))
    }
    assertNoticed("translation") {
      Box(Modifier.graphicsLayer { translationX = if (on.value) 9f else 0f }.then(white))
    }
    assertNoticed("rotation") {
      Box(Modifier.graphicsLayer { rotationZ = if (on.value) 9f else 0f }.then(white))
    }
    assertNoticed("clip") {
      Box(Modifier.clip(if (on.value) CircleShape else RectangleShape).then(white))
    }
    assertNoticed("layout") { Box(Modifier.offset(x = if (on.value) 9.dp else 0.dp).then(white)) }
  }

  @Test
  fun drawing() {
    val path = Path()
    assertNoticedDrawing("reused path") {
      path.rewind()
      path.lineTo(if (on.value) 90f else 50f, 50f)
      path.lineTo(0f, 50f)
      drawPath(path, Color.Red)
    }
    assertNoticedDrawing("new gradient") {
      drawRect(Brush.verticalGradient(listOf(Color.Red, if (on.value) Color.Red else Color.Blue)))
    }
    assertNoticedDrawing("points") {
      drawPoints(listOf(Offset(if (on.value) 9f else 0f, 0f)), PointMode.Points, Color.Red, 4f)
    }
  }

  /** A new filter comes from recomposition here, so the drawing reads no state. */
  @Composable
  private fun FilteredImage() {
    val saturation = if (on.value) 0f else 1f
    val filter = remember(saturation) {
      ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(saturation) })
    }
    val bitmap = remember { Bitmap.createBitmap(50, 50, Bitmap.Config.ARGB_8888).asImageBitmap() }
    Image(bitmap, null, colorFilter = filter)
  }

  @Test
  fun colorMatrixFromComposition() = assertNoticed("color matrix") { FilteredImage() }

  /** The gradient is another object each time it is drawn. */
  @Test
  fun colorMatrixBesideNewGradients() = assertNoticed("color matrix beside a gradient") {
    Canvas(Modifier.fillMaxSize()) {
      drawRect(Brush.verticalGradient(listOf(Color.Red, Color.Blue)))
    }
    FilteredImage()
  }

  /** What cannot be compared must not hide the rest. */
  @Test
  fun changeBesideNewPathEffects() = assertNoticed("layer beside a dashed line") {
    Canvas(Modifier.fillMaxSize()) {
      val dashes = PathEffect.dashPathEffect(floatArrayOf(9f, 9f))
      drawLine(Color.Red, Offset.Zero, Offset(90f, 90f), 4f, pathEffect = dashes)
    }
    Box(
      Modifier.graphicsLayer { translationX = if (on.value) 9f else 0f }
        .size(50.dp).background(Color.White),
    )
  }

  /** Drawing into a bitmap goes through no state, but a frame for another reason notices it. */
  @Test
  fun sameBitmapWithOtherPixels() {
    val bitmap = Bitmap.createBitmap(50, 50, Bitmap.Config.ARGB_8888)
    val result = compare(change = { Canvas(bitmap).drawColor(android.graphics.Color.RED) }) {
      Image(
        bitmap.asImageBitmap(),
        null,
        colorFilter = ColorFilter.tint(Color.Red, androidx.compose.ui.graphics.BlendMode.Multiply),
      )
    }
    assertEquals(false to true, result)
  }

  /** Nothing reads the vertices back, so the state that the drawing reads decides. */
  @Test
  fun drawingThatCannotBeCompared() {
    val paint = android.graphics.Paint()
    assertNoticedDrawing("vertices") {
      val x = if (on.value) 90f else 50f
      drawIntoCanvas {
        it.nativeCanvas.drawVertices(
          android.graphics.Canvas.VertexMode.TRIANGLES,
          6,
          floatArrayOf(0f, 0f, x, 0f, 0f, x),
          0,
          null,
          0,
          null,
          0,
          null,
          0,
          0,
          paint,
        )
      }
    }
  }

  @Test
  fun randomDrawingIsNoChange() {
    val result = compare(change = {}) {
      Canvas(Modifier.fillMaxSize()) { drawCircle(Color.Red, Random.nextFloat() * 90f) }
    }
    assertEquals(false to false, result)
  }

  /** A canvas does not see these. `Sky.invalidate` documents it. */
  @Test
  @SdkSuppress(minSdkVersion = 31)
  fun renderEffectsAndShadowsAreNotNoticed() {
    val blurred = compare {
      Box(Modifier.blur(if (on.value) 9.dp else 1.dp).size(50.dp).background(Color.White))
    }
    assertEquals("blur", false to false, blurred)
    val shadow = compare {
      Box(Modifier.shadow(if (on.value) 9.dp else 1.dp).size(50.dp).background(Color.White))
    }
    assertEquals("shadow", false to false, shadow)
  }

  /** Prints how long a comparison takes, and checks nothing: the time depends on the device. */
  @Test
  fun costOfManyShapes() {
    val runs = mapOf<String, @Composable () -> Unit>(
      "500 circles" to {
        Canvas(Modifier.fillMaxSize()) {
          repeat(500) { drawCircle(Color.Red, 9f, Offset(it.toFloat(), 9f)) }
        }
      },
      "500 paths" to {
        val paths = List(500) { i ->
          Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(i.toFloat(), 9f), 9f)) }
        }
        Canvas(Modifier.fillMaxSize()) { paths.forEach { drawPath(it, Color.Red) } }
      },
      "500 new gradients" to {
        Canvas(Modifier.fillMaxSize()) {
          repeat(500) { drawRect(Brush.verticalGradient(listOf(Color.Red, Color.Blue))) }
        }
      },
      "300 layers" to {
        repeat(300) { Box(Modifier.graphicsLayer().size(20.dp).background(Color.Red)) }
      },
      "300 texts" to { repeat(300) { BasicText("Row $it") } },
    )
    for ((name, content) in runs) {
      compare(
        change = {
          val comparison = DrawingComparison()
          repeat(20) { comparison.hasChanged(layer) }
          val times = List(50) { measureNanoTime { comparison.hasChanged(layer) } / 1000 }.sorted()
          println("COMPARE $name p50=${times[25]}us p90=${times[45]}us")
        },
        content = content,
      )
    }
  }

  /** A glass over another sky is part of the backdrop. Its texture comes from recomposition. */
  @Test
  @SdkSuppress(minSdkVersion = 29) // Older versions run no shader.
  fun textureOverAnotherSky() {
    assertNoticed("shader") {
      Box(Modifier.size(50.dp).cloudy(rememberSky(), if (on.value) Fill else OtherFill))
    }
    assertNoticed("parameter") {
      val level = if (on.value) 1f else 0f
      Box(Modifier.size(50.dp).cloudy(rememberSky(), Fill { level(level) }))
    }
    val same = compare {
      val level = on.value.let { 1f }
      Box(Modifier.size(50.dp).cloudy(rememberSky(), Fill { level(level) }))
    }
    assertEquals("the same parameter in a new block", false to false, same)
  }

  @Test
  fun colorMatrixOverAnotherSky() {
    assertNoticed("color matrix") {
      val saturation = if (on.value) 1f else 0f
      val shader = MirageShader.colorFilter(
        "saturation",
        ::FillUniforms,
        agsl = "half4 kernel(float2 p, half4 src) { return src; }",
        colorMatrix = { ColorMatrix().apply { setToSaturation(saturation) } },
      )
      Box(Modifier.size(50.dp).cloudy(rememberSky(), shader))
    }
  }

  /** A lambda brings its values in itself, also those that no state holds. */
  @Test
  @SdkSuppress(minSdkVersion = 29) // Older versions run no shader.
  fun aLambdaShaderOverAnotherSky() {
    assertNoticed("another body") {
      val filter = if (on.value) {
        MirageShader.imageFilter { half4(1f) }
      } else {
        MirageShader.imageFilter { half4(0f, 0f, 0f, 1f) }
      }
      Box(Modifier.size(50.dp).cloudy(rememberSky(), filter))
    }
    assertNoticed("a value of the composition") {
      val level = if (on.value) 1f else 0f
      val filter = MirageShader.imageFilter { half4(uniform(level), 0f, 0f, 1f) }
      Box(Modifier.size(50.dp).cloudy(rememberSky(), filter))
    }
    assertNoticed("a number without a uniform") {
      val level = if (on.value) 1f else 0f
      Box(
        Modifier.size(50.dp).cloudy(
          rememberSky(),
          MirageShader.imageFilter {
            half4(level, 0f, 0f, 1f)
          },
        ),
      )
    }
    assertNoticed("a state that the shader reads") {
      val level = { if (on.value) 1f else 0f }
      val filter = MirageShader.imageFilter { half4(uniform(level), 0f, 0f, 1f) }
      Box(Modifier.size(50.dp).cloudy(rememberSky(), filter))
    }
    val same = compare {
      val level = on.value.let { 1f }
      val filter = MirageShader.imageFilter { half4(uniform { level }, 0f, 0f, 1f) }
      Box(Modifier.size(50.dp).cloudy(rememberSky(), filter))
    }
    assertEquals("the same value in a new lambda", false to false, same)
  }

  @Test
  fun theColorMatrixOfALambdaOverAnotherSky() {
    assertNoticed("color matrix") {
      val saturation = if (on.value) 1f else 0f
      val matrix = { ColorMatrix().apply { setToSaturation(saturation) } }
      Box(Modifier.size(50.dp).cloudy(rememberSky(), MirageShader.colorFilter(matrix) { src }))
    }
  }

  /** Noticing it would capture a backdrop for nothing. */
  @Test
  fun aDisabledTextureIsNoChange() {
    val result = compare {
      val level = if (on.value) 1f else 0f
      Box(Modifier.size(50.dp).cloudy(rememberSky(), Fill { level(level) }, enabled = false))
    }
    assertEquals(false to false, result)
  }

  /** Drawing that differs each time hides other changes, and `asImageBitmap` makes a new wrapper. */
  @Test
  fun aBitmapWrappedInEachDrawHidesNoChange() {
    val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
    assertNoticed("a box beside the texture") {
      Row {
        Box(Modifier.size(50.dp).cloudy(rememberSky(), Pattern { image(bitmap.asImageBitmap()) }))
        Box(Modifier.size(50.dp).background(if (on.value) Color.Red else Color.Blue))
      }
    }
  }

  private class FillUniforms : ShaderUniforms() {
    val level by uniform(0.5f)
  }

  private class PatternUniforms : ShaderUniforms() {
    val image by texture()
  }

  private companion object {
    const val SETTLE_MS = 400L

    fun fill(name: String, color: String) = MirageShader.imageFilter(
      name,
      ::FillUniforms,
      agsl = "half4 main(float2 p) { return $color; }",
    )

    val Fill = fill("fill", "half4(level, 0.0, 0.0, 1.0)")
    val Pattern = MirageShader.imageFilter(
      "pattern",
      ::PatternUniforms,
      agsl = "half4 main(float2 p) { return image.eval(p); }",
    )
    val OtherFill = fill("otherFill", "half4(0.0, level, 0.0, 1.0)")
  }
}
