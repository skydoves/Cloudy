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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import android.graphics.Color as AndroidColor

/** When the CPU blur runs: once per input it can keep up with, and once for an input that fails. */
@SdkSuppress(maxSdkVersion = Build.VERSION_CODES.R)
internal class ForegroundBlurAttemptsTest {

  @get:Rule
  val rule = createComposeRule()

  private var color by mutableStateOf(Color.Red)
  private var radius by mutableStateOf(10)
  private var shown by mutableStateOf(true)
  private val attempts = AtomicInteger()

  @Volatile
  private var fails = true
  private val states = mutableListOf<CloudyState>()

  /** The bitmaps that were drawn, whether the app got them or not. */
  private val bitmaps = mutableListOf<Bitmap>()

  @Test
  fun failure_isReportedAfterOneAttempt() {
    setContent()
    settle()
    assertEquals("attempts", 1, attempts.get())
    assertTrue("$states", states.last() is CloudyState.Error)
  }

  @Test
  fun changedContent_isTriedAgain() {
    setContent()
    settle()
    fails = false
    color = Color.Blue
    settle()
    assertTrue("${attempts.get()} attempts", attempts.get() in 2..3)
    assertTrue("$states", states.last() is CloudyState.Success)
  }

  @Test
  fun changedRadius_isTriedAgain() {
    setContent()
    settle()
    fails = false
    radius = 20
    settle()
    assertTrue("${attempts.get()} attempts", attempts.get() in 2..3)
    assertTrue("$states", states.last() is CloudyState.Success)
  }

  /** The last good blur stays on screen, but the state must not claim it is the current one. */
  @Test
  fun failureAfterASuccess_isReported() {
    fails = false
    setContent()
    settle()
    assertTrue("$states", states.last() is CloudyState.Success)
    fails = true
    val before = attempts.get()
    color = Color.Blue
    settle()
    assertTrue("${attempts.get() - before} attempts", attempts.get() - before in 1..2)
    assertTrue("$states", states.last() is CloudyState.Error)
  }

  @Test
  fun aBitmapThatTheAppNeverGot_isReleasedWithTheNode() {
    fails = false
    setContent(IgnoreState)
    settle()
    val bitmap = bitmaps.last()
    assertFalse(bitmap.isRecycled)
    shown = false
    settle()
    assertTrue(bitmap.isRecycled)
  }

  @Test
  fun aBitmapThatTheAppNeverGot_isReleasedByTheNextOne() {
    fails = false
    setContent(IgnoreState)
    settle()
    val bitmap = bitmaps.last()
    color = Color.Blue
    settle()
    assertTrue(bitmap.isRecycled)
    assertFalse(bitmaps.last().isRecycled)
  }

  @Test
  fun aBitmapThatTheAppGot_isNotReleased() {
    fails = false
    setContent()
    settle()
    color = Color.Blue
    settle()
    shown = false
    settle()
    val got = states.filterIsInstance<CloudyState.Success.Captured>()
    assertTrue("${got.size} bitmaps", got.size >= 2)
    assertTrue(got.none { it.bitmap.bitmap.isRecycled })
  }

  /** A debounce that every change restarts would freeze the blur until the content stops changing. */
  @Test
  fun continuouslyChangingContent_keepsBeingBlurred() {
    fails = false
    setContent()
    settle()
    val before = attempts.get()
    repeat(120) { i ->
      color = if (i % 2 == 0) Color.Blue else Color.Green
      rule.waitForIdle()
      Thread.sleep(16)
    }
    val during = attempts.get() - before
    assertTrue("$during captures in 120 changes", during >= 30)
  }

  @Test
  fun throwingBlurRecyclesUnreportedOutput() {
    lateinit var failed: Bitmap
    setContent(beforeBlur = {
      failed = it
      throw UnsatisfiedLinkError("native blur unavailable")
    })
    rule.waitUntil(5_000) { states.lastOrNull() is CloudyState.Error }
    assertTrue(failed.isRecycled)
  }

  @Test
  fun detachWaitsForWorkerBeforeRecyclingOutput() {
    val started = CountDownLatch(1)
    val resume = CountDownLatch(1)
    lateinit var pending: Bitmap
    fails = false
    setContent(beforeBlur = {
      pending = it
      started.countDown()
      check(resume.await(10, TimeUnit.SECONDS))
    })
    try {
      assertTrue(started.await(5, TimeUnit.SECONDS))
      shown = false
      rule.waitForIdle()
      assertFalse(pending.isRecycled)
    } finally {
      resume.countDown()
    }
    rule.waitUntil(5_000) { pending.isRecycled }
    assertTrue(states.none { it is CloudyState.Success.Captured })
  }

  @Test
  fun transparentRetriesReleaseOnlyTheDiscardedOutputs() {
    val outputs = CopyOnWriteArrayList<Bitmap>()
    fails = false
    setContent(beforeBlur = { outputs.add(it) }, outputColor = AndroidColor.TRANSPARENT)
    rule.waitUntil(10_000) { states.lastOrNull() is CloudyState.Success.Captured }
    val reported = (states.last() as CloudyState.Success.Captured).bitmap.bitmap
    assertEquals(6, outputs.size)
    assertTrue(outputs.dropLast(1).all { it.isRecycled })
    assertTrue(outputs.last() === reported)
    shown = false
    rule.waitForIdle()
    assertFalse(reported.isRecycled)
    assertEquals(AndroidColor.TRANSPARENT, reported.getPixel(0, 0))
  }

  private fun setContent(
    onStateChanged: (CloudyState) -> Unit = { states += it },
    beforeBlur: (Bitmap) -> Unit = {},
    outputColor: Int = AndroidColor.RED,
  ) {
    val blurrer = LegacyForegroundBlurrer { _, output, _ ->
      beforeBlur(output)
      output.eraseColor(outputColor)
      attempts.incrementAndGet()
      !fails
    }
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

      override fun currentState(node: EffectNode): CloudyState = blurrer.lastState.also {
        if (it is CloudyState.Success.Captured) bitmaps += it.bitmap.bitmap
      }

      override fun onStateReported(state: CloudyState) {
        if (state is CloudyState.Success.Captured) blurrer.onReported(state.bitmap)
      }

      override fun detach(node: EffectNode) = blurrer.dispose()
    }
    val factory = object : EffectFactory {
      override fun create() = effect
    }
    val probe = contentProbe()
    rule.setContent {
      if (!shown) return@setContent
      Box(
        Modifier.size(100.dp).then(
          EffectElement(
            effectFactory = factory,
            sky = null,
            clock = MirageClock.Paused,
            enabled = true,
            stages = listOf(Stage.PlatformFilter(radius.pxToDp(), CloudyProgressive.None)),
            postProcess = PostProcess(RectangleShape, Color.Transparent, null),
            onStateChanged = onStateChanged,
          ),
        ).then(probe),
      ) {
        Canvas(Modifier.fillMaxSize()) { drawRect(color) }
      }
    }
  }

  /** Lets real time pass, which the debounce and the blur thread run on. */
  private fun settle() {
    rule.waitForIdle()
    Thread.sleep(1_000)
    rule.waitForIdle()
  }
}
