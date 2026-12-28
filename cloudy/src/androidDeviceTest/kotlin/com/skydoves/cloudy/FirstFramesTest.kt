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

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Choreographer
import android.view.PixelCopy
import android.view.animation.AnimationUtils
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.skydoves.cloudy.internal.FirstFrames
import org.junit.After
import org.junit.Test
import java.io.File

/** What a texture shows in its first frames. Only logs, under `FirstFrames`, and saves pictures. */
@SdkSuppress(minSdkVersion = 29)
internal class FirstFramesTest {
  private val instrumentation = InstrumentationRegistry.getInstrumentation()

  private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

  @After
  fun reset() {
    FirstFrames.drew = null
    FirstFrames.live = false
  }

  private class Drawn(val time: Long, val texture: Boolean, val layered: Boolean)

  @Test
  fun firstFrames() {
    val thread = HandlerThread("pictures").apply { start() }
    val ways = listOf(false)
    for (live in ways) for (place in PLACES) for (round in 1..3) {
      val on = mutableStateOf(false)
      val list = LazyListState()
      val drawn = linkedMapOf<Any, MutableList<Drawn>>()
      ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
        lateinit var activity: ComponentActivity
        scenario.onActivity {
          activity = it
          FirstFrames.live = live
          FirstFrames.drew = { node, texture, layered ->
            drawn.getOrPut(node) { mutableListOf() } += Drawn(AnimationUtils.currentAnimationTimeMillis(), texture, layered)
          }
          it.setContentView(ComposeView(it).apply { setContent { Scene(place, on.value, list) } })
        }
        Thread.sleep(1500)
        val pictures = mutableListOf<Pair<Bitmap, Long>>()
        val scrolls = place.startsWith("listScrolled")
        onMain {
          known = if (scrolls) drawn.keys.toSet() else emptySet()
          if (!scrolls) drawn.clear()
          val choreographer = Choreographer.getInstance()
          choreographer.postFrameCallback(
            object : Choreographer.FrameCallback {
              var n = 0
              override fun doFrame(time: Long) {
                if (n == 1 && !scrolls) on.value = true
                if (place == "listScrolledFast") {
                  if (n in 1..16) list.dispatchRawDelta(200f)
                } else if (n in 1..6 && scrolls) {
                  list.dispatchRawDelta(70f)
                }
                if (round == 1 && !activity.isFinishing && activity.window.decorView.isAttachedToWindow) {
                  val picture = Bitmap.createBitmap(90, 160, Bitmap.Config.ARGB_8888)
                  pictures += picture to time
                  val decor = activity.window.decorView
                  runCatching {
                    PixelCopy.request(activity.window, Rect(0, 0, decor.width, decor.height), picture, {}, Handler(thread.looper))
                  }
                }
                if (++n < 24 && !activity.isDestroyed) choreographer.postFrameCallback(this)
              }
            },
          )
        }
        Thread.sleep(4000)
        onMain {
          val fresh = drawn.filter { (node, l) -> node !in known && l.isNotEmpty() }.values
          val waits = fresh.map { l ->
            val texture = l.firstOrNull { it.texture } ?: return@map "never"
            val before = l.takeWhile { !it.texture }.map { it.time }.distinct().filter { it < texture.time }
            "${before.size}f/${texture.time - l.first().time}ms"
          }
          Log.i(
            "FirstFrames",
            "api${Build.VERSION.SDK_INT} live=$live $place round=$round new=${fresh.size} belowLayer=${fresh.count { l -> l.any { it.layered } }} " +
              "fallback before the texture: ${waits.groupingBy { it }.eachCount()}",
          )
          FirstFrames.drew = null
          // A scrolled list of glass never comes to rest, and the scenario would wait for it.
          activity.setContentView(android.view.View(activity))
        }
        if (round == 1) save("api${Build.VERSION.SDK_INT}_first_${place}_live$live", pictures.map { it.first })
      }
    }
    thread.quitSafely()
  }

  private var known: Set<Any> = emptySet()

  private fun save(name: String, pictures: List<Bitmap>) {
    val strip = Bitmap.createBitmap(pictures.size * 94, 160, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(strip).apply { drawColor(android.graphics.Color.WHITE) }
    pictures.forEachIndexed { i, picture -> canvas.drawBitmap(picture, i * 94f, 0f, null) }
    val dir = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
      ?.let(::File) ?: instrumentation.targetContext.getExternalFilesDir(null)!!
    dir.mkdirs()
    File(dir, "$name.png").outputStream().use { strip.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  private companion object {
    val PLACES = listOf("shape", "clip", "beside", "listAppears", "listScrolled", "listScrolledClip", "listScrolledAnimated", "listScrolledFast")
  }
}

@Composable
private fun Scene(place: String, on: Boolean, list: LazyListState) {
  val sky = rememberSky()
  val round = RoundedCornerShape(16.dp)
  val shape = Modifier.cloudy(sky, Glassy, shape = round)
  val clip = Modifier.clip(round).cloudy(sky, Glassy)
  val card = Modifier.fillMaxWidth().height(90.dp).padding(8.dp)
  Box(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().sky(sky)) {
      Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFFFE082), Color(0xFFEF9A9A)))))
      when (place) {
        "shape" -> if (on) Box(card.then(shape))
        "clip" -> if (on) Box(card.then(clip))
        "listAppears" -> if (on) LazyColumn(Modifier.fillMaxSize(), list) { items(60) { Box(card.then(shape)) } }
        "listScrolled", "listScrolledFast" -> LazyColumn(Modifier.fillMaxSize(), list) { items(60) { Box(card.then(shape)) } }
        "listScrolledAnimated" -> LazyColumn(Modifier.fillMaxSize(), list) {
          items(60, key = { it }) { Box(Modifier.animateItem().then(card).then(shape)) }
        }
        "listScrolledClip" -> LazyColumn(Modifier.fillMaxSize(), list) { items(60) { Box(card.then(clip)) } }
      }
    }
    if (place == "beside" && on) Box(card.then(shape))
  }
}

private class GlassyUniforms : ShaderUniforms()

/** Turns the warm backdrop blue, so that it cannot be taken for the backdrop or for the black fallback. */
private val Glassy = MirageShader.imageFilter(
  "glassy",
  ::GlassyUniforms,
  agsl = "half4 main(float2 p) { half4 c = content.eval(clamp(p, float2(0.5), mirageResolution - 0.5)); " +
    "return half4(c.b * 0.5, c.g * 0.7, 1.0, 1.0); }",
)
