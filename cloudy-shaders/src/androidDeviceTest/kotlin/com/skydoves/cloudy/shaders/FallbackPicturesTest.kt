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

package com.skydoves.cloudy.shaders

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.Choreographer
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.Sky
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.sky
import org.junit.Test
import java.io.File

/** Pictures of reeded glass over a photo with two fallbacks: while it appears, while it scrolls in, and at rest. */
@SdkSuppress(minSdkVersion = 26)
internal class FallbackPicturesTest {
  private val instrumentation = InstrumentationRegistry.getInstrumentation()

  @Test
  fun pictures() {
    val photo = checkNotNull(javaClass.classLoader?.getResourceAsStream("photo.webp"))
      .use(BitmapFactory::decodeStream).asImageBitmap()
    val glasses = mapOf<String, (Sky) -> Modifier>(
      "black" to { Modifier.cloudy(it, CloudyShaders.Reeded, shape = RoundedCornerShape(20.dp)) },
      "transparentTint" to {
        Modifier.cloudy(
          it,
          CloudyShaders.Reeded,
          tint = Color.Black.copy(alpha = 0.4f),
          fallback = Color.Transparent,
          shape = RoundedCornerShape(20.dp),
        )
      },
    )
    val thread = HandlerThread("pictures").apply { start() }
    val handler = Handler(thread.looper)
    for ((name, glass) in glasses) for (scrolls in listOf(false, true)) {
      val on = mutableStateOf(scrolls)
      val list = LazyListState()
      ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
        lateinit var activity: ComponentActivity
        scenario.onActivity {
          activity = it
          it.setContentView(ComposeView(it).apply { setContent { Scene(photo, on.value, list, glass) } })
        }
        Thread.sleep(3000)
        val pictures = mutableListOf<Bitmap>()
        fun take(width: Int) = Bitmap.createBitmap(width, width * 3 / 2, Bitmap.Config.ARGB_8888).also { picture ->
          val decor = activity.window.decorView
          val top = decor.height / 12
          runCatching {
            PixelCopy.request(activity.window, Rect(0, top, decor.width, top + decor.width * 3 / 2), picture, {}, handler)
          }
        }
        instrumentation.runOnMainSync {
          Choreographer.getInstance().postFrameCallback(
            object : Choreographer.FrameCallback {
              var n = 0
              override fun doFrame(time: Long) {
                if (n == 1) on.value = true
                if (scrolls && n in 1..9) list.dispatchRawDelta(90f)
                pictures += take(200)
                if (++n < 12) Choreographer.getInstance().postFrameCallback(this)
              }
            },
          )
        }
        Thread.sleep(4000)
        val strip = Bitmap.createBitmap(pictures.size * 206, 300, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(strip).apply { drawColor(android.graphics.Color.WHITE) }
        pictures.forEachIndexed { i, picture -> canvas.drawBitmap(picture, i * 206f, 0f, null) }
        save("api${Build.VERSION.SDK_INT}_reeded_${name}_${if (scrolls) "scrolls" else "appears"}", strip)
        if (!scrolls) {
          val still = take(540)
          Thread.sleep(1500)
          save("api${Build.VERSION.SDK_INT}_reeded_${name}_still", still)
        }
        instrumentation.runOnMainSync { activity.setContentView(android.view.View(activity)) }
      }
    }
    thread.quitSafely()
  }

  private fun save(name: String, picture: Bitmap) {
    val dir = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let(::File)
      ?: instrumentation.targetContext.getExternalFilesDir(null)!!
    dir.mkdirs()
    File(dir, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }
}

/** The photo is behind the list, as in most apps. */
@Composable
private fun Scene(photo: ImageBitmap, on: Boolean, list: LazyListState, glass: (Sky) -> Modifier) {
  val sky = rememberSky()
  Box(Modifier.fillMaxSize()) {
    Image(photo, null, Modifier.fillMaxSize().sky(sky), contentScale = ContentScale.Crop)
    if (on) {
      LazyColumn(Modifier.fillMaxSize(), list) {
        items(40) {
          Box(
            Modifier.fillMaxWidth().height(130.dp).padding(12.dp).then(glass(sky)),
            Alignment.Center,
          ) {
            BasicText("Reeded glass ${it + 1}", style = TextStyle(Color.White, 24.sp))
          }
        }
      }
    }
  }
}
