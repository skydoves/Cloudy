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
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import com.skydoves.cloudy.internal.Effect
import com.skydoves.cloudy.internal.EffectElement
import com.skydoves.cloudy.internal.EffectFactory
import com.skydoves.cloudy.internal.EffectNode
import com.skydoves.cloudy.internal.LegacyForegroundBlurrer
import com.skydoves.cloudy.internal.PostProcess
import com.skydoves.cloudy.internal.Shown
import com.skydoves.cloudy.internal.Stage
import com.skydoves.cloudy.internal.contentProbe
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The CPU blur of a node that moves to another parent while a blur runs, such as a movable content. */
@SdkSuppress(minSdkVersion = 28, maxSdkVersion = Build.VERSION_CODES.R)
internal class ForegroundBlurMoveTest {

  @get:Rule
  val rule = createComposeRule()

  /** One call of the blur, which ends when the test says so. */
  private class Run(val color: Int) {
    val mayEnd = CountDownLatch(1)

    @Volatile
    var ended = false
  }

  private val runs = CopyOnWriteArrayList<Run>()
  private var color by mutableStateOf(Color.Red)
  private var moved by mutableStateOf(false)
  private val notifications = CopyOnWriteArrayList<CloudyState>()
  private var firstFailure: Throwable? = null
  private var state: CloudyState = CloudyState.Idle

  @After
  fun endAll() = runs.forEach { it.mayEnd.countDown() }

  @Test
  fun aBlurFromBeforeTheMove_leavesTheNextOneAlone() {
    setContent()
    awaitRuns(1)
    moved = true
    awaitRuns(2)

    end(0)
    color = Color.Blue
    settle()
    assertEquals("blurs that run at once", 1, runs.count { !it.ended })

    // Whichever ends last must not bring the old content back.
    // Each of them can be followed by one more, for what changed meanwhile.
    waitUntil("the blurs stop") {
      for (i in runs.indices.reversed()) end(i)
      settle()
      runs.all { it.ended } && state is CloudyState.Success.Captured
    }
    val shown = (state as CloudyState.Success.Captured).bitmap.bitmap.getPixel(0, 0)
    assertEquals(Integer.toHexString(Color.Blue.toArgb()), Integer.toHexString(shown))
  }

  @Test
  fun oldFailureBeforeSuccess_doesNotSuppressTheNewResult() {
    moveAndFail(IllegalStateException(), oldFirst = true)
  }

  @Test
  fun oldLinkageErrorAfterSuccess_doesNotReplaceTheNewResult() {
    moveAndFail(UnsatisfiedLinkError(), oldFirst = false)
  }

  private fun moveAndFail(cause: Throwable, oldFirst: Boolean) {
    firstFailure = cause
    setContent()
    awaitRuns(1)
    moved = true
    awaitRuns(2)
    end(if (oldFirst) 0 else 1)
    end(if (oldFirst) 1 else 0)
    settle()
    assertEquals(2, runs.size)
    assertEquals(0, notifications.count { it is CloudyState.Error })
    assertEquals(1, notifications.count { it is CloudyState.Success.Captured })
    assertTrue(state is CloudyState.Success.Captured)
  }

  private fun end(index: Int) {
    val run = runs[index]
    run.mayEnd.countDown()
    waitUntil("blur $index ends") { run.ended }
    settle(200)
  }

  private fun awaitRuns(count: Int) = waitUntil("blur $count starts") { runs.size >= count }

  private fun waitUntil(what: String, condition: () -> Boolean) {
    repeat(100) {
      rule.waitForIdle()
      if (condition()) return
      Thread.sleep(50)
    }
    assertTrue(what, condition())
  }

  /** Lets real time pass, which the debounce and the blur thread run on. */
  private fun settle(millis: Long = 1_000) {
    rule.waitForIdle()
    Thread.sleep(millis)
    rule.waitForIdle()
  }

  private fun blur(capture: Bitmap, output: Bitmap): Boolean {
    val run = Run(capture.getPixel(capture.width / 2, capture.height / 2))
    runs += run
    run.mayEnd.await(30, TimeUnit.SECONDS)
    output.eraseColor(run.color)
    run.ended = true
    if (runs.first() === run) firstFailure?.let { throw it }
    return true
  }

  private fun setContent() {
    val blurrer = LegacyForegroundBlurrer { capture, output, _ -> blur(capture, output) }
    val effect = object : Effect {
      override fun ContentDrawScope.draw(
        node: EffectNode,
        recordSource: DrawScope.() -> Unit,
      ): Shown? {
        with(blurrer) {
          draw(node, node.radiusPx(node.stages.single() as Stage.PlatformFilter), recordSource)
        }
        return null
      }

      override fun onContentDrawn() = blurrer.onContentDrawn()

      override fun contentShown(node: EffectNode) = blurrer.shown(node)

      override fun currentState(node: EffectNode): CloudyState = blurrer.lastState

      override fun detach(node: EffectNode) = blurrer.dispose()
    }
    val element = EffectElement(
      effectFactory = object : EffectFactory {
        override fun create() = effect
      },
      sky = null,
      clock = MirageClock.Paused,
      enabled = true,
      stages = listOf(Stage.PlatformFilter(10.dp, CloudyProgressive.None)),
      postProcess = PostProcess(RectangleShape, Color.Transparent, null),
      onStateChanged = {
        state = it
        notifications += it
      },
    )
    rule.setContent {
      val content = remember {
        movableContentOf {
          Box(Modifier.size(100.dp).then(element).then(contentProbe())) {
            Canvas(Modifier.fillMaxSize()) { drawRect(color) }
          }
        }
      }
      if (moved) Box { content() } else Box(Modifier.size(200.dp)) { content() }
    }
  }
}
