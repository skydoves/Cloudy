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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.os.Build.VERSION.SDK_INT
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.PixelCopy
import android.view.TextureView
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * A glass in a layer of its own shows the same picture of the backdrop as one without. Only the first one has
 * to be left out of the capture, so on these versions its capture runs the drawing of the backdrop again.
 */
@SdkSuppress(minSdkVersion = 29, maxSdkVersion = 30)
internal class LayeredBackdropPictureTest {

  private var layered by mutableStateOf(false)
  private var tall by mutableStateOf(true)
  private var sky: Sky? = null

  /** Something to see everywhere, so that a shifted picture differs. */
  @Composable
  private fun Stripes(modifier: Modifier) = Canvas(modifier) {
    drawRect(Color.White)
    val step = size.width / 9
    for (i in 0..8 step 2) {
      drawRect(Color(0xFF3355AA), Offset(i * step, 0f), Size(step, size.height))
      drawRect(Color(0x66DD4422), Offset(0f, i * size.height / 9), Size(size.width, step))
    }
  }

  @Composable
  private fun Screen(mirage: Boolean, backdrop: @Composable BoxScope.() -> Unit) {
    val sky = remember { Sky() }.also { this.sky = it }
    val height = if (tall) 400.dp else 320.dp
    Box(Modifier.fillMaxSize().background(Color.White)) {
      Box(Modifier.fillMaxWidth().height(height).background(Color.White).sky(sky)) {
        backdrop()
        val placed = Modifier.offset(40.dp, 40.dp)
        val glass = (if (layered) placed.graphicsLayer() else placed).size(240.dp)
        Box(
          if (mirage) {
            glass.mirage(sky = sky) {
              filter(MirageShaders.Duotone) {
                shadow(Color.Black)
                highlight(Color.White)
                amount(1f)
              }
            }
          } else {
            glass.cloudy(sky = sky, radius = 4.dp, fallback = BlurFallback.CpuBlur)
          },
        )
      }
    }
  }

  private fun onMain(block: () -> Unit) =
    InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

  /** The glass once two copies in a row are equal. */
  private fun settled(activity: ComponentActivity): Bitmap {
    val end = SystemClock.uptimeMillis() + 15_000
    var last: Bitmap? = null
    while (SystemClock.uptimeMillis() < end) {
      Thread.sleep(400)
      val now = copy(activity)
      if (now != null && last?.sameAs(now) == true) return now
      last = now
    }
    error("the glass never settled")
  }

  private fun copy(activity: ComponentActivity): Bitmap? {
    val density = activity.resources.displayMetrics.density
    val place = IntArray(2)
    onMain {
      activity.findViewById<View>(android.R.id.content).getLocationInWindow(place)
    }
    val left = place[0] + (40 * density).toInt()
    val top = place[1] + (40 * density).toInt()
    val side = (240 * density).toInt()
    val picture = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val copied = CountDownLatch(1)
    var result = -1
    PixelCopy.request(
      activity.window,
      Rect(left, top, left + side, top + side),
      picture,
      {
        result = it
        copied.countDown()
      },
      Handler(Looper.getMainLooper()),
    )
    copied.await(5, TimeUnit.SECONDS)
    return picture.takeIf { result == PixelCopy.SUCCESS }
  }

  /**
   * [most] is how far one channel of one pixel may differ. The capture for a glass in a layer is drawn on
   * another canvas, which smooths edges a little differently. The values were measured, not chosen.
   * A difference of 1 also comes from two captures of the same kind.
   */
  private fun assertSamePicture(
    name: String,
    most: (mirage: Boolean) -> Int = { 1 },
    backdrop: @Composable BoxScope.() -> Unit,
  ) {
    val wrong = mutableListOf<String>()
    for (mirage in listOf(false, true)) {
      layered = false
      tall = true
      ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
        lateinit var activity: ComponentActivity
        scenario.onActivity {
          activity = it
          it.setContentView(ComposeView(it).apply { setContent { Screen(mirage, backdrop) } })
        }
        for (height in listOf(true, false)) {
          onMain {
            tall = height
            layered = false
          }
          Thread.sleep(300)
          // A surface of its own, such as that of a TextureView, comes later than the first capture.
          onMain { sky!!.invalidate() }
          val plain = settled(activity)
          onMain { layered = true }
          Thread.sleep(300)
          // Without a new version the glass would show the capture that the other one left.
          val version = sky!!.contentVersion
          onMain { sky!!.invalidate() }
          val own = settled(activity)
          assertTrue("$name: no new capture", sky!!.contentVersion > version)
          val what = "$name mirage=$mirage tall=$height"
          val (mean, farthest) = difference(plain, own)
          Log.i("PICTURE", "$what mean=$mean most=$farthest contrast=${contrast(plain)}")
          assertTrue("$what: nothing to compare", contrast(plain) > 30)
          if (mean > 0.35 || farthest > most(mirage)) {
            save(plain, "${name}_${mirage}_${height}_plain")
            save(own, "${name}_${mirage}_${height}_layered")
            wrong +=
              "$what: differs by $mean on average, at most by $farthest instead of ${most(mirage)}"
          }
        }
      }
    }
    assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
  }

  private fun save(picture: Bitmap, name: String) {
    val folder =
      InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
    java.io.File(folder).mkdirs()
    java.io.File(folder, "picture_$name.png").outputStream().use {
      picture.compress(Bitmap.CompressFormat.PNG, 100, it)
    }
  }

  private fun pixels(picture: Bitmap) = IntArray(picture.width * picture.height).also {
    picture.getPixels(it, 0, picture.width, 0, 0, picture.width, picture.height)
  }

  private fun difference(a: Bitmap, b: Bitmap): Pair<Double, Int> {
    val one = pixels(a)
    val two = pixels(b)
    var sum = 0L
    var most = 0
    for (i in one.indices) {
      for (shift in listOf(0, 8, 16)) {
        val d = abs((one[i] shr shift and 255) - (two[i] shr shift and 255))
        sum += d
        if (d > most) most = d
      }
    }
    return sum / (3.0 * one.size) to most
  }

  private fun contrast(picture: Bitmap): Int =
    pixels(picture).map { it shr 8 and 255 }.let { it.max() - it.min() }

  @Test
  fun stripes() = assertSamePicture("stripes") { Stripes(Modifier.fillMaxSize()) }

  @Test
  fun shadow() = assertSamePicture(
    "shadow",
    most = { mirage ->
      when {
        SDK_INT != 29 -> 1
        mirage -> 6
        else -> 2
      }
    },
  ) {
    Box(
      Modifier.offset(90.dp, 90.dp).size(120.dp).shadow(48.dp, RoundedCornerShape(16.dp))
        .background(Color(0xFFDDDDDD)),
    )
  }

  @Test
  fun rotation() = assertSamePicture("rotation") {
    Stripes(Modifier.offset(70.dp, 70.dp).size(180.dp).rotate(23f))
  }

  @Test
  fun nestedLayers() = assertSamePicture(
    "nestedLayers",
    most = { mirage ->
      when {
        !mirage -> 7
        SDK_INT == 29 -> 35
        else -> 32
      }
    },
  ) {
    val faded = Modifier.graphicsLayer {
      alpha = 0.6f
      scaleX = 1.2f
      translationY = 18f
    }
    Box(Modifier.fillMaxSize().then(faded)) {
      Box(Modifier.align(Alignment.TopStart).fillMaxSize().graphicsLayer { rotationZ = 8f }) {
        Stripes(Modifier.size(260.dp).graphicsLayer { translationX = 30f })
      }
    }
  }

  @Test
  fun clip() = assertSamePicture(
    "clip",
    most = { mirage ->
      when {
        SDK_INT != 29 -> 1
        mirage -> 65
        else -> 18
      }
    },
  ) {
    Box(Modifier.offset(60.dp, 60.dp).size(200.dp).clip(RoundedCornerShape(48.dp))) {
      Stripes(Modifier.size(300.dp))
    }
  }

  /** On the canvas of a replay, Compose sizes the buffer of such a layer before it moves it. */
  @Test
  fun translucentLayersThatMoved() = assertSamePicture("translucentLayersThatMoved") {
    val card = Modifier.offset(50.dp, 50.dp).size(90.dp)
    Stripes(card.graphicsLayer(translationX = 70f, alpha = 0.5f))
    Stripes(card.offset(y = 110.dp).graphicsLayer(scaleX = 1.6f, alpha = 0.7f))
  }

  @Test
  fun view() = assertSamePicture("view") {
    AndroidView(::StripedView, Modifier.fillMaxSize())
  }

  /** Such as a video. It draws nothing on the canvas of a replay, so the capture must not be one. */
  @Test
  fun textureView() = assertSamePicture("textureView") {
    AndroidView(
      { context ->
        TextureView(context).apply {
          surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(s: SurfaceTexture, width: Int, height: Int) {
              val canvas = checkNotNull(lockCanvas())
              drawStripes(canvas, width, height)
              unlockCanvasAndPost(canvas)
            }

            override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, width: Int, height: Int) =
              onSurfaceTextureAvailable(s, width, height)

            override fun onSurfaceTextureDestroyed(s: SurfaceTexture) = true

            override fun onSurfaceTextureUpdated(s: SurfaceTexture) = Unit
          }
        }
      },
      Modifier.fillMaxSize(),
    )
  }

  /** The glass of the inner sky belongs to the backdrop of the outer one. */
  @Test
  fun glassOfAnotherSky() = assertSamePicture("glassOfAnotherSky") {
    val inner = remember { Sky() }
    Box(Modifier.fillMaxSize().sky(inner)) {
      Stripes(Modifier.fillMaxSize())
      Box(
        Modifier.offset(80.dp, 80.dp).graphicsLayer().size(100.dp)
          .cloudy(inner, radius = 12.dp, fallback = BlurFallback.CpuBlur),
      ) { Box(Modifier.size(30.dp).background(Color.Red)) }
    }
  }
}

/** Draws in its own size: the canvas of a capture can have another one. */
private class StripedView(context: Context) : View(context) {
  override fun onDraw(canvas: android.graphics.Canvas) = drawStripes(canvas, width, height)
}

private fun drawStripes(canvas: android.graphics.Canvas, width: Int, height: Int) {
  val paint = Paint()
  canvas.drawColor(android.graphics.Color.WHITE)
  val step = width / 9f
  for (i in 0..8 step 2) {
    paint.color = 0xFF3355AA.toInt()
    canvas.drawRect(i * step, 0f, (i + 1) * step, height.toFloat(), paint)
    paint.color = 0x66DD4422
    val top = i * height / 9f
    canvas.drawRect(0f, top, width.toFloat(), top + step, paint)
  }
}
