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
import android.os.Looper
import android.util.Log
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Eight panels over one plain backdrop, 200 of red. Each turns red into blue, so every panel must be the same
 * blue. A panel that read nothing is black. Only logs, under `ListBackdrop`.
 */
@SdkSuppress(minSdkVersion = 29)
internal class ListBackdropTest {
  private val instrumentation = InstrumentationRegistry.getInstrumentation()

  @Test
  fun colorsOfTheItems() {
    val effects = mapOf<String, (Sky) -> Modifier>(
      "texture" to { Modifier.cloudy(it, RedToBlue, fallback = Color.Green) },
      "mirage" to { sky -> Modifier.mirage(sky) { filter(RedToBlue) } },
    )
    for ((name, effect) in effects) for (place in listOf("inline", "layers", "list", "listBeside")) {
      ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
        lateinit var activity: ComponentActivity
        scenario.onActivity {
          activity = it
          it.setContentView(
            ComposeView(it).apply {
              setContent {
                val sky = rememberSky()
                val card = Modifier.fillMaxWidth().height(70.dp).padding(6.dp).then(effect(sky))
                Box(Modifier.fillMaxSize()) {
                  Box(Modifier.fillMaxSize().sky(sky)) {
                    Box(Modifier.fillMaxSize().background(Color(200, 0, 0)))
                    when (place) {
                      "inline" -> Column { repeat(8) { Box(card) } }
                      "layers" -> Column { repeat(8) { Box(Modifier.graphicsLayer().then(card)) } }
                      "list" -> LazyColumn(Modifier.fillMaxSize()) { items(8) { Box(card) } }
                    }
                  }
                  if (place == "listBeside") LazyColumn(Modifier.fillMaxSize()) { items(8) { Box(card) } }
                }
              }
            },
          )
        }
        val density = activity.resources.displayMetrics.density
        for (seconds in listOf(2, 8)) {
          Thread.sleep(if (seconds == 2) 2000L else 6000L)
          val place0 = IntArray(2)
          instrumentation.runOnMainSync {
            activity.findViewById<android.view.View>(android.R.id.content).getLocationInWindow(place0)
          }
          val decor = activity.window.decorView
          val picture = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
          val copied = CountDownLatch(1)
          PixelCopy.request(activity.window, Rect(0, 0, decor.width, decor.height), picture, { copied.countDown() }, Handler(Looper.getMainLooper()))
          copied.await(10, TimeUnit.SECONDS)
          val colors = (0 until 8).joinToString(" ") { i ->
            Integer.toHexString(picture.getPixel(decor.width / 2, place0[1] + ((70 * i + 35) * density).toInt())).drop(2)
          }
          Log.i("ListBackdrop", "api${Build.VERSION.SDK_INT} $name $place after $seconds s: $colors")
        }
        instrumentation.runOnMainSync { activity.setContentView(android.view.View(activity)) }
      }
    }
  }
}

private class ListUniforms : ShaderUniforms()

private val RedToBlue = MirageShader.imageFilter(
  "redToBlueInAList",
  ::ListUniforms,
  agsl = "half4 main(float2 p) { half4 c = content.eval(clamp(p, float2(0.5), mirageResolution - 0.5)); " +
    "return half4(0.0, 0.0, c.r, 1.0); }",
)
