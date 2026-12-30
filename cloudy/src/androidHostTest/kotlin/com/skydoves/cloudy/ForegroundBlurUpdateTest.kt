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
import android.os.Build
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.internal.Effect
import com.skydoves.cloudy.internal.EffectElement
import com.skydoves.cloudy.internal.EffectFactory
import com.skydoves.cloudy.internal.EffectNode
import com.skydoves.cloudy.internal.LegacyForegroundBlurrer
import com.skydoves.cloudy.internal.PostProcess
import com.skydoves.cloudy.internal.Shown
import com.skydoves.cloudy.internal.Stage
import com.skydoves.cloudy.internal.contentProbe
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList

/** The CPU blur of the content captures it again when it looks different, and only then. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Build.VERSION_CODES.R])
internal class ForegroundBlurUpdateTest {
  private var width by mutableStateOf(60)
  private var corner by mutableStateOf(40f)

  /** The sizes of the captures, which are half as large as the content. */
  private val captures = CopyOnWriteArrayList<String>()

  @Test
  fun aLargerBoxAroundTheSameDrawing_isCapturedAgain() {
    show { Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Red, size = Size(40f, 40f)) }) }
    assertEquals(listOf("30x30"), captures.distinct())
    assertEquals(emptyList<String>(), capturesAfter { })
    assertEquals(listOf("80x30"), capturesAfter { width = 160 })
    assertEquals(emptyList<String>(), capturesAfter { })
  }

  @Test
  fun movedVertices_areCapturedAgain() {
    show {
      val vertices = Vertices(
        VertexMode.Triangles,
        positions = listOf(Offset.Zero, Offset(corner, 0f), Offset(0f, corner)),
        textureCoordinates = List(3) { Offset.Zero },
        colors = List(3) { Color.Red },
        indices = listOf(0, 1, 2),
      )
      Box(
        Modifier.fillMaxSize().drawBehind {
          drawContext.canvas.drawVertices(vertices, BlendMode.Dst, Paint())
        },
      )
    }
    assertEquals(emptyList<String>(), capturesAfter { })
    assertEquals(listOf("30x30"), capturesAfter { corner = 20f })
    assertEquals(emptyList<String>(), capturesAfter { })
  }

  private lateinit var activity: ComponentActivity

  private fun show(content: @Composable () -> Unit) {
    val blurrer = LegacyForegroundBlurrer { capture, output, _ ->
      captures += "${capture.width}x${capture.height}"
      output.eraseColor(android.graphics.Color.RED)
      true
    }
    val effect = object : Effect {
      override fun ContentDrawScope.draw(
        node: EffectNode,
        recordSource: DrawScope.() -> Unit,
      ): Shown? {
        with(blurrer) { draw(node, 10, recordSource) }
        return null
      }

      override fun onContentDrawn() = blurrer.onContentDrawn()

      override fun contentShown(node: EffectNode) = blurrer.shown(node)

      override fun currentState(node: EffectNode): CloudyState = blurrer.lastState

      override fun detach(node: EffectNode) = blurrer.dispose()
    }
    val blur = EffectElement(
      effectFactory = object : EffectFactory {
        override fun create() = effect
      },
      sky = null,
      clock = MirageClock.Paused,
      enabled = true,
      stages = listOf(Stage.PlatformFilter(10.dp, CloudyProgressive.None)),
      postProcess = PostProcess(RectangleShape, Color.Transparent, null),
      onStateChanged = {},
    )
    val probe = contentProbe()
    activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    val view = ComposeView(activity)
    activity.setContentView(view)
    view.setContent {
      Box(Modifier.fillMaxSize()) {
        Box(Modifier.size(width.dp, 60.dp).then(blur).then(probe)) { content() }
      }
    }
    settle()
  }

  private fun capturesAfter(change: () -> Unit): List<String> {
    captures.clear()
    change()
    settle()
    return captures.toList()
  }

  /** Draws frames for longer than the debounce. The blur runs on a thread of its own, in real time. */
  private fun settle() = repeat(12) {
    Snapshot.sendApplyNotifications()
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
    activity.window.decorView.draw(Canvas(Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)))
    Thread.sleep(30)
  }
}
