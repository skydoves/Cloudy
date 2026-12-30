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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.internal.AndroidBackend
import com.skydoves.cloudy.internal.GlProgram
import com.skydoves.cloudy.internal.GlesBackdropKey
import com.skydoves.cloudy.internal.MirageBackendProgram
import com.skydoves.cloudy.internal.MirageGlesBackdrop
import com.skydoves.cloudy.internal.Shown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** What [MirageGlesBackdrop] does when a blit fails, which it reports by returning its input. */
internal class MirageGlesBackdropRetryTest {

  @get:Rule
  val rule = createComposeRule()

  private val backdrop = MirageGlesBackdrop()
  private val program = MirageBackendProgram(AndroidBackend.Gles(GlProgram("unused", "")))
  private val input = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).asImageBitmap()
  private val filtered = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).asImageBitmap()

  private var frame by mutableIntStateOf(0)
  private var version by mutableIntStateOf(0)
  private var uniform by mutableIntStateOf(0)
  private var hasInput by mutableStateOf(true)
  private var blits = 0
  private var draws = 0
  private var placeholders = 0
  private var blit: (ImageBitmap) -> ImageBitmap = { it }
  private var capture: () -> ImageBitmap = { input }

  private fun setNode() {
    rule.setContent {
      val context = LocalGraphicsContext.current
      val scope = rememberCoroutineScope()
      Box(
        Modifier.size(4.dp).drawWithContent {
          frame
          draws++
          with(backdrop) {
            draw(
              context = context,
              scope = scope,
              blit = {
                blits++
                blit(it)
              },
              key = GlesBackdropKey(
                contentVersion = version.toLong(),
                size = IntSize(4, 4),
                offset = Offset.Zero,
                density = 1f,
                program = program,
                uniforms = listOf(uniform),
                contentBlur = 0f,
              ),
              hasInput = hasInput,
              picture = null,
              placeholder = Shown.Nothing,
              recordRaw = { placeholders++ },
              recordInput = {},
              captureInput = { capture() },
              invalidate = { frame++ },
            )
          }
        },
      )
    }
  }

  private fun drawFrames(count: Int) = repeat(count) {
    frame++
    rule.mainClock.advanceTimeBy(FRAME_MS)
    rule.waitForIdle()
  }

  @Test
  fun triesAFailedBlitAgain() {
    blit = { if (blits == 1) it else filtered }
    setNode()
    drawFrames(FRAMES)

    assertEquals("one failure, one success, then the cache", 2, blits)
    val before = placeholders
    drawFrames(3)
    assertEquals("the filtered result stays on screen", before, placeholders)
  }

  @Test
  fun aCaptureThatThrowsCountsAsAFailedBlit() {
    blit = { filtered }
    capture = {
      capture = { input }
      error("no pixels")
    }
    setNode()
    drawFrames(FRAMES)

    assertEquals("the second attempt works", 1, blits)
    val before = placeholders
    drawFrames(3)
    assertEquals("the filtered result stays on screen", before, placeholders)
  }

  @Test
  fun givesUpOnABlitThatKeepsFailingUntilTheBackdropChanges() {
    setNode()
    drawFrames(FRAMES)

    val attempts = blits
    assertTrue("retried a few times, not every frame: $attempts", attempts in 2..5)
    drawFrames(FRAMES)
    assertEquals("no more attempts for the same backdrop", attempts, blits)

    blit = { filtered }
    version++
    drawFrames(FRAMES)
    assertEquals("the new backdrop gets its own attempt", attempts + 1, blits)
  }

  @Test
  fun triesAnAbandonedRequestAgainOnceAnotherOneWorked() {
    setNode()
    drawFrames(FRAMES)
    val attempts = blits

    blit = { filtered }
    uniform = 1
    drawFrames(FRAMES)
    assertEquals("the other request works", attempts + 1, blits)

    uniform = 0
    drawFrames(FRAMES)
    assertEquals("the abandoned one gets a new attempt", attempts + 2, blits)
  }

  @Test
  fun doesNotRetryEveryFrameWhileTheRequestKeepsChanging() {
    setNode()
    repeat(FRAMES) {
      version++
      drawFrames(1)
    }
    assertTrue("$blits attempts in $FRAMES frames", blits in 2..10)
  }

  @Test
  fun keepsTheLastResultWhileTheBackdropKeepsChanging() {
    blit = { filtered }
    setNode()
    drawFrames(FRAMES)
    val before = placeholders

    repeat(FRAMES) {
      version++
      drawFrames(1)
    }
    assertEquals("the unfiltered backdrop never shows", before, placeholders)
  }

  @Test
  fun dropsAnOutdatedResultWhenTheNewBackdropCannotBeFiltered() {
    blit = { filtered }
    setNode()
    drawFrames(FRAMES)

    blit = { it }
    version++
    drawFrames(FRAMES)
    draws = 0
    placeholders = 0
    drawFrames(3)
    assertTrue("drew again", draws > 0)
    assertEquals("every draw shows the unfiltered backdrop", draws, placeholders)
  }

  /** A result of an older capture would stay under the new version until the backdrop changes again. */
  @Test
  fun waitsForACaptureOfTheVersionItDraws() {
    blit = { filtered }
    hasInput = false
    setNode()
    drawFrames(FRAMES)
    assertEquals("nothing to filter yet", 0, blits)
    assertEquals("the placeholder shows until then", draws, placeholders)

    hasInput = true
    drawFrames(FRAMES)
    assertEquals("the first capture", 1, blits)

    hasInput = false
    version++
    val before = placeholders
    drawFrames(FRAMES)
    assertEquals("the capture is older than the backdrop", 1, blits)
    assertEquals("the last result stays", before, placeholders)

    hasInput = true
    drawFrames(FRAMES)
    assertEquals("the new capture", 2, blits)
  }

  private companion object {
    const val FRAME_MS = 50L

    /** 800 ms in all, past the last retry at 600 ms. */
    const val FRAMES = 16
  }
}
