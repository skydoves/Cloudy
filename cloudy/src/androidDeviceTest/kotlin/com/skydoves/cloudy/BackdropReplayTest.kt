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

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileInputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * Cloudy runs the drawing of the backdrop again to compare it, see
 * [com.skydoves.cloudy.internal.DrawingComparison]. That must not show in the app.
 */
@SdkSuppress(minSdkVersion = 26) // PixelCopy
internal class BackdropReplayTest {

  private val main = Handler(Looper.getMainLooper())
  private val tick = mutableIntStateOf(0)
  private val unrelated = mutableIntStateOf(0)

  private fun onMain(block: () -> Unit) =
    InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

  /** Shows [backdrop] behind a glass that samples captures on every version. No glass without [layers]. */
  private fun show(
    layers: Int? = 1,
    glass: @Composable () -> Unit = {},
    backdrop: @Composable () -> Unit,
    onSky: (Sky) -> Unit = {},
    test: (ComponentActivity) -> Unit,
  ) = ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
    lateinit var activity: ComponentActivity
    scenario.onActivity {
      activity = it
      val sky = Sky().also(onSky)
      it.setContentView(
        ComposeView(it).apply {
          setContent {
            Box(Modifier.fillMaxSize().background(Color.Black).sky(sky)) {
              backdrop()
              val placed = Modifier.align(Alignment.Center)
              val blurred = Modifier.graphicsLayer().size(120.dp)
                .cloudy(sky = sky, radius = 12.dp, fallback = BlurFallback.CpuBlur)
              val mapped = placed.size(120.dp).mirage(sky = sky) {
                filter(MirageShaders.Duotone) {
                  shadow(Color.Black)
                  highlight(Color.White)
                  amount(1f)
                }
              }
              when (layers) {
                null -> Unit
                0 -> Box(mapped) { glass() }
                1 -> Box(placed.then(blurred)) { glass() }
                else -> Box(placed.graphicsLayer()) { Box(blurred) { glass() } }
              }
            }
          }
        },
      )
    }
    Thread.sleep(800)
    test(activity)
  }

  private fun pixel(activity: ComponentActivity, x: Float, y: Float): Int {
    val decor = activity.window.decorView
    val left = (decor.width * x).toInt()
    val top = (decor.height * y).toInt()
    val bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    val copied = CountDownLatch(1)
    PixelCopy.request(activity.window, Rect(left, top, left + 1, top + 1), bitmap, {
      copied.countDown()
    }, main)
    copied.await(5, TimeUnit.SECONDS)
    return bitmap.getPixel(0, 0)
  }

  /** The new text has no layout until the frame that shows it. */
  @Test
  fun changingText() = show(
    backdrop = { BasicText("Row ${tick.intValue}", Modifier.fillMaxSize()) },
  ) {
    repeat(20) {
      onMain { tick.intValue++ }
      Thread.sleep(32)
    }
  }

  /** The layer around the glass has to stay subscribed to what the glass and its content read. */
  @Test
  fun contentOfTheGlassKeepsUpdating() = show(
    glass = {
      Canvas(Modifier.fillMaxSize()) {
        drawRect(if (tick.intValue % 2 == 0) Color.Red else Color.Green)
      }
    },
    backdrop = { Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black) } },
  ) { activity ->
    repeat(8) { round ->
      onMain { tick.intValue++ }
      Thread.sleep(250)
      val expected = if (tick.intValue % 2 ==
        0
      ) {
        android.graphics.Color.RED
      } else {
        android.graphics.Color.GREEN
      }
      assertEquals("round $round", expected, pixel(activity, 0.5f, 0.5f))
    }
  }

  /** API 28 captures by drawing again, which must not leave the glass out of the layers around it. */
  @Test
  fun glassBelowTwoLayersStaysVisible() = show(
    layers = 2,
    glass = { Canvas(Modifier.fillMaxSize()) { drawRect(Color.Red) } },
    backdrop = {
      Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        drawRect(if (tick.intValue % 2 == 0) Color.Black else Color.White)
      }
    },
  ) { activity ->
    repeat(6) { round ->
      repeat(1 + round) {
        onMain { tick.intValue++ }
        Thread.sleep(17)
      }
      repeat(4) {
        assertEquals("round $round", android.graphics.Color.RED, pixel(activity, 0.5f, 0.5f))
        Thread.sleep(100)
      }
    }
  }

  /** Such objects equal nothing but themselves. */
  @Test
  fun newPathEffectsStayStill() = show(
    backdrop = {
      Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        tick.intValue
        drawLine(
          Color.White,
          Offset.Zero,
          Offset(size.width, 0f),
          4f,
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 9f)),
        )
      }
    },
  ) { activity ->
    onMain { tick.intValue++ }
    Thread.sleep(700)
    assertStandsStill(activity)
  }

  /** Counts the frames of a second in which only a state changes that nothing draws. */
  private fun assertStandsStill(activity: ComponentActivity) {
    val done = AtomicBoolean()
    val writer = thread {
      while (!done.get()) {
        onMain { unrelated.intValue++ }
        Thread.sleep(16)
      }
    }
    try {
      val count = AtomicInteger()
      val listener = Window.OnFrameMetricsAvailableListener { _, _: FrameMetrics, _ ->
        count.incrementAndGet()
      }
      // A frame to start from.
      onMain { activity.window.decorView.invalidate() }
      onMain { activity.window.addOnFrameMetricsAvailableListener(listener, main) }
      // The last frames may take a while. A loop never ends.
      repeat(6) {
        count.set(0)
        Thread.sleep(1000)
        if (count.get() == 0) return
      }
      onMain { activity.window.removeOnFrameMetricsAvailableListener(listener) }
      assertEquals("frames of a still screen", 0, count.get())
    } finally {
      done.set(true)
      writer.join()
    }
  }

  /** The state is read where the drawing is prepared, which comparing does not run again. */
  @Test
  @SdkSuppress(minSdkVersion = 33)
  fun shaderUniforms() = shaderUniforms(layers = 1)

  @Test
  @SdkSuppress(minSdkVersion = 33)
  fun shaderUniformsBehindTwoLayers() = shaderUniforms(layers = 2)

  @Test
  @SdkSuppress(minSdkVersion = 33)
  fun shaderUniformsBehindAMirage() = shaderUniforms(layers = 0)

  /** The blur of the inner glass lands some frames after the change that caused it. */
  @Test
  fun lateBlurOfAGlassInTheBackdrop() = show(
    backdrop = {
      val inner = rememberSky()
      Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize().sky(inner).graphicsLayer()) {
          drawRect(if (tick.intValue % 2 == 0) Color.Black else Color.White)
        }
        Box(
          Modifier.fillMaxSize().graphicsLayer()
            .cloudy(sky = inner, radius = 20.dp, fallback = BlurFallback.CpuBlur),
        )
      }
    },
  ) { activity ->
    repeat(6) { round ->
      // The blur waits for one of these threads, until long after the last refresh of the change.
      repeat(Runtime.getRuntime().availableProcessors()) {
        CoroutineScope(Dispatchers.Default).launch { Thread.sleep(700) }
      }
      onMain { tick.intValue++ }
      assertShowsLastValue(activity, "round $round")
    }
    assertStandsStill(activity)
  }

  /** On Android 10 to 12L a filter runs outside the frame, like the CPU blur. */
  @Test
  @SdkSuppress(minSdkVersion = 29)
  fun lateFilterOfAGlassInTheBackdrop() = show(
    backdrop = {
      val inner = rememberSky()
      Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize().sky(inner).graphicsLayer()) {
          drawRect(if (tick.intValue % 2 == 0) Color.Black else Color.White)
        }
        Box(
          Modifier.fillMaxSize().graphicsLayer().mirage(sky = inner) {
            filter(MirageShaders.Duotone) {
              shadow(Color.Black)
              highlight(Color.White)
              amount(1f)
            }
          },
        )
      }
    },
  ) { activity ->
    repeat(24) { round ->
      onMain { tick.intValue++ }
      assertShowsLastValue(activity, "round $round")
    }
    assertStandsStill(activity)
  }

  /** Until its blur lands, blurred content draws as it is. Nothing else changes after the first frame here. */
  @Test
  fun lateBlurOfContentInTheBackdrop() = repeat(3) {
    show(
      backdrop = {
        Box(Modifier.fillMaxSize().graphicsLayer().cloudy(radius = 100.dp)) {
          Canvas(Modifier.fillMaxSize()) {
            drawRect(Color.Black)
            val bar = 40.dp.toPx()
            drawRect(Color.White, Offset((size.width - bar) / 2, 0f), size.copy(width = bar))
          }
        }
      },
    ) { activity ->
      assertShowsLastValue(activity, "start $it")
      assertStandsStill(activity)
    }
  }

  /** While a scroll may still go on, any change refreshes the captures. The result of a filter is none. */
  @Test
  @SdkSuppress(minSdkVersion = 29, maxSdkVersion = 32)
  fun lateResultOfAFilterAfterAScroll() = restsAfterAScroll(layers = 0) {}

  /** Like an item of a lazy list, on the first screen and when it appears later. The blur darkens its bar. */
  @Test
  fun newBlurredContentWithAGlassInALayer() {
    lateinit var sky: Sky
    show(
      layers = null,
      backdrop = {
        Box(Modifier.fillMaxSize().background(Color.White))
        if (tick.intValue % 2 == 0) {
          Box(Modifier.fillMaxSize().graphicsLayer().cloudy(radius = 100.dp)) {
            Canvas(Modifier.fillMaxSize()) {
              drawRect(Color.Black)
              val bar = 40.dp.toPx()
              drawRect(Color.White, Offset((size.width - bar) / 2, 0f), size.copy(width = bar))
            }
            Box(
              Modifier.size(120.dp)
                .cloudy(sky = sky, radius = 12.dp, fallback = BlurFallback.CpuBlur),
            )
          }
        }
      },
      onSky = { sky = it },
    ) { activity ->
      assertShowsLastValue(activity, "first screen")
      assertStandsStill(activity)
      repeat(4) { round ->
        onMain { tick.intValue++ }
        assertShowsLastValue(activity, "round $round")
      }
      assertStandsStill(activity)
    }
  }

  /** Then Compose draws a layer only as a part of the recordings. A lazy list puts each item into a layer. */
  @Test
  fun blurredContentWhileTheSkyRefreshes() = blurredContentWhileTheSkyRefreshes { it() }

  @Test
  fun blurredContentInNestedSkiesWhileTheyRefresh() =
    blurredContentWhileTheSkyRefreshes { content ->
      Box(Modifier.fillMaxSize().graphicsLayer().sky(rememberSky())) { content() }
    }

  private fun blurredContentWhileTheSkyRefreshes(
    around: @Composable (@Composable () -> Unit) -> Unit,
  ) {
    lateinit var sky: Sky
    show(
      backdrop = {
        around {
          Box(Modifier.fillMaxSize().graphicsLayer().cloudy(radius = 20.dp)) {
            val color = if (tick.intValue % 2 == 0) Color.Black else Color.White
            Box(Modifier.fillMaxSize().background(color))
          }
        }
      },
      onSky = { sky = it },
    ) { activity ->
      onMain { sky.invalidate(durationMillis = 60_000) }
      repeat(3) { round ->
        onMain { tick.intValue++ }
        assertShowsLastValue(activity, "round $round")
      }
    }
  }

  @Test
  fun glassInBlurredContent() = glassInBlurredContent(Modifier)

  /** Compose does not draw the content on the screen again when the recording just drew its layer. */
  @Test
  fun glassInBlurredContentInALayer() = glassInBlurredContent(Modifier.graphicsLayer())

  /** The glass changes the content that it is in, and that content is in the backdrop of the glass. */
  private fun glassInBlurredContent(modifier: Modifier) {
    lateinit var sky: Sky
    show(
      layers = null,
      backdrop = {
        Box(Modifier.fillMaxSize().then(modifier).cloudy(radius = 20.dp)) {
          val color = if (tick.intValue % 2 == 0) Color.Black else Color.White
          Box(Modifier.fillMaxSize().background(color))
          Box(
            Modifier.size(120.dp)
              .cloudy(sky = sky, radius = 12.dp, fallback = BlurFallback.CpuBlur),
          )
        }
      },
      onSky = { sky = it },
    ) { activity ->
      assertStandsStill(activity)
      repeat(3) { round ->
        onMain { tick.intValue++ }
        assertShowsLastValue(activity, "round $round")
      }
      onMain { sky.invalidate() }
      assertStandsStill(activity)
    }
  }

  @Test
  fun glassInBlurredContentAfterAScroll() = restsAfterAScroll(layers = 1) { sky ->
    Box(Modifier.size(160.dp).cloudy(radius = 20.dp)) {
      Box(
        Modifier.size(120.dp)
          .cloudy(sky = sky, radius = 12.dp, fallback = BlurFallback.CpuBlur),
      )
    }
  }

  /** Scrolls the backdrop with [content] over it, and checks that the captures come to rest soon after it. */
  private fun restsAfterAScroll(layers: Int, content: @Composable (Sky) -> Unit) {
    val target = BringIntoViewRequester()
    val scroll = ScrollState(0)
    lateinit var scope: CoroutineScope
    lateinit var sky: Sky
    show(
      layers = layers,
      backdrop = {
        scope = rememberCoroutineScope()
        Box(Modifier.fillMaxSize()) {
          Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth().height(2000.dp).background(Color.White))
            Box(Modifier.size(9.dp).bringIntoViewRequester(target))
          }
          content(sky)
        }
      },
      onSky = { sky = it },
    ) {
      onMain { scope.launch { target.bringIntoView() } }
      val end = SystemClock.uptimeMillis() + 10_000
      while ((scroll.value == 0 || scroll.isScrollInProgress) && SystemClock.uptimeMillis() < end) {
        Thread.sleep(20)
      }
      assertTrue("it scrolled", scroll.value > 0 && !scroll.isScrollInProgress)
      // The scroll counts as going on for five seconds. A slow device needs a part of them to finish.
      val rest = SystemClock.uptimeMillis() + 4500
      var refreshes: Long
      do {
        val version = sky.contentVersion
        Thread.sleep(1000)
        refreshes = sky.contentVersion - version
      } while (refreshes > 0 && SystemClock.uptimeMillis() < rest)
      assertEquals("refreshes per second after the scroll", 0, refreshes)
    }
  }

  private fun shaderUniforms(layers: Int) {
    val shader: Shader = RuntimeShader(
      "uniform float r; half4 main(float2 p) { return half4(r, r, r, 1); }",
    )
    val shaded = Modifier.fillMaxSize().graphicsLayer().drawWithCache {
      (shader as RuntimeShader).setFloatUniform("r", if (tick.intValue % 2 == 0) 0f else 1f)
      onDrawBehind { drawRect(ShaderBrush(shader)) }
    }
    // Compose updates a layer inside an unchanged one after the sky was captured.
    show(
      layers = layers,
      backdrop = { Box(Modifier.fillMaxSize().graphicsLayer()) { Box(shaded) } },
    ) { activity ->
      repeat(8) { round ->
        // The last of several frames in a row counts, whatever happens to those before.
        repeat(1 + round) {
          onMain { tick.intValue++ }
          Thread.sleep(17)
        }
        assertShowsLastValue(activity, "round $round")
      }
      // Values that arrive slowly, around the last refresh of the value before.
      for (pause in 40L..150L step 10) {
        repeat(5) {
          onMain { tick.intValue++ }
          Thread.sleep(pause)
        }
        assertShowsLastValue(activity, "every $pause ms")
      }
      assertStandsStill(activity)
    }
  }

  /** A slow device shows it late. A lost value never shows. */
  private fun assertShowsLastValue(activity: ComponentActivity, name: String) {
    val bright = tick.intValue % 2 == 1
    val end = SystemClock.uptimeMillis() + 10_000
    var red: Int
    do {
      Thread.sleep(300)
      red = android.graphics.Color.red(pixel(activity, 0.5f, 0.5f))
    } while (red > 127 != bright && SystemClock.uptimeMillis() < end)
    val beside = android.graphics.Color.red(pixel(activity, 0.5f, 0.1f))
    assertEquals("$name: $red, and $beside beside the glass", bright, red > 127)
  }

  /** Scrolling to something reports no end of the scroll. */
  @Test
  fun scrollWithoutAnEnd() {
    val target = BringIntoViewRequester()
    lateinit var scope: CoroutineScope
    var sky: Sky? = null
    show(
      glass = {
        Canvas(Modifier.size(8.dp)) {
          drawRect(if (tick.intValue % 2 == 0) Color.Red else Color.Blue)
        }
      },
      backdrop = {
        scope = rememberCoroutineScope()
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
          Box(Modifier.fillMaxWidth().height(2000.dp).background(Color.White))
          Box(Modifier.size(9.dp).bringIntoViewRequester(target))
        }
      },
      onSky = { sky = it },
    ) { activity ->
      onMain { scope.launch { target.bringIntoView() } }
      Thread.sleep(6500)
      repeat(3) {
        onMain { tick.intValue++ }
        Thread.sleep(50)
      }
      val version = sky!!.contentVersion
      repeat(20) {
        onMain { tick.intValue++ }
        Thread.sleep(20)
      }
      assertEquals("refreshes after the scroll", version, sky!!.contentVersion)
      assertStandsStill(activity)
    }
  }

  private fun shell(command: String): String =
    InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command).use {
      FileInputStream(it.fileDescriptor).bufferedReader().readText().trim()
    }

  /** Nothing stretches while animations are off, as they are on the emulators of the CI. */
  private fun withAnimations(block: () -> Unit) {
    val scale = shell("settings get global animator_duration_scale")
    shell("settings put global animator_duration_scale 1")
    try {
      val end = SystemClock.uptimeMillis() + 5000
      while (!ValueAnimator.areAnimatorsEnabled() &&
        SystemClock.uptimeMillis() < end
      ) {
        Thread.sleep(50)
      }
      block()
    } finally {
      shell(
        if (scale == "null") {
          "settings delete global animator_duration_scale"
        } else {
          "settings put global animator_duration_scale $scale"
        },
      )
    }
  }

  /** Overscroll ends itself on a canvas without hardware acceleration. */
  @Test
  @SdkSuppress(minSdkVersion = 31)
  fun overscrollKeepsItsStretch() = withAnimations { stretchAndHold() }

  private fun stretchAndHold() = show(
    glass = {
      Canvas(Modifier.size(8.dp)) {
        drawRect(
          if (tick.intValue % 2 ==
            0
          ) {
            Color.Red
          } else {
            Color.Blue
          },
        )
      }
    },
    backdrop = {
      Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(200.dp).background(Color.White))
        Box(Modifier.fillMaxWidth().height(2000.dp).background(Color.Black))
      }
    },
  ) { activity ->
    val decor = activity.window.decorView
    fun whiteRows(): Int {
      val bitmap = Bitmap.createBitmap(1, decor.height, Bitmap.Config.ARGB_8888)
      val copied = CountDownLatch(1)
      PixelCopy.request(activity.window, Rect(9, 0, 10, decor.height), bitmap, {
        copied.countDown()
      }, main)
      copied.await(5, TimeUnit.SECONDS)
      return (0 until decor.height).count {
        android.graphics.Color.red(bitmap.getPixel(0, it)) > 127
      }
    }
    val before = whiteRows()
    val start = SystemClock.uptimeMillis()
    fun touch(action: Int, y: Float) = onMain {
      decor.dispatchTouchEvent(
        MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, 30f, y, 0),
      )
    }
    val top = decor.height * 0.3f
    touch(MotionEvent.ACTION_DOWN, top)
    for (step in 1..20) {
      touch(MotionEvent.ACTION_MOVE, top + step * decor.height * 0.025f)
      Thread.sleep(16)
    }
    val pulled = whiteRows()
    // The finger rests while something on the glass moves on.
    val rest = SystemClock.uptimeMillis() + 2000
    while (SystemClock.uptimeMillis() < rest) {
      onMain { tick.intValue++ }
      Thread.sleep(16)
    }
    val held = whiteRows()
    touch(MotionEvent.ACTION_UP, top + decor.height * 0.5f)
    println("STRETCH before=$before pulled=$pulled held=$held")
    assertTrue("nothing stretched: $before then $pulled", pulled > before + 5)
    assertTrue("the stretch ended under the finger: $pulled then $held", held > before + 5)
  }
}
