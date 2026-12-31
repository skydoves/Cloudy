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
@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.skydoves.cloudy

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import kotlinx.coroutines.CoroutineDispatcher
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import java.util.concurrent.ConcurrentLinkedQueue
import javax.swing.SwingUtilities
import kotlin.coroutines.CoroutineContext
import kotlin.math.abs

internal const val SURFACE = 240
internal const val CARD_W = 120
internal const val CARD_H = 80
private const val FRAME_NANOS = 16_000_000L

/**
 * Sky container with a high-contrast striped backdrop; [overlay] is the sampling card (if any).
 * [recording] = false drops `Modifier.sky` and keeps everything else.
 */
@Composable
internal fun BackdropScene(
  sky: Sky = rememberSky(),
  recording: Boolean = true,
  overlay: @Composable (Sky) -> Unit,
) {
  Box(
    modifier = Modifier.size(SURFACE.dp).then(if (recording) Modifier.sky(sky) else Modifier),
    contentAlignment = Alignment.Center,
  ) {
    Stripes()
    overlay(sky)
  }
}

/** High-frequency horizontal stripes so blur is measurably distinguishable from no-blur. */
@Composable
internal fun Stripes() {
  Box(modifier = Modifier.fillMaxSize().background(Color(0xFF222244)))
  Canvas(modifier = Modifier.fillMaxSize()) {
    val stripe = size.height / 24f
    var y = 0f
    var on = true
    while (y < size.height) {
      if (on) {
        drawRect(color = Color.White, topLeft = Offset(0f, y), size = Size(size.width, stripe))
      }
      y += stripe
      on = !on
    }
  }
}

/** Just the backdrop, no sampling node — the passthrough reference. */
@Composable
internal fun StripedBackdrop() = BackdropScene { }

/**
 * Runs what is launched while a frame is drawn after that frame, as the event loop of a window does. The default
 * of a scene runs it at once, in the middle of the drawing.
 */
private class AfterFrame : CoroutineDispatcher() {
  private val tasks = ConcurrentLinkedQueue<Runnable>()

  override fun dispatch(context: CoroutineContext, block: Runnable) {
    tasks += block
  }

  fun runTasks() {
    while (true) (tasks.poll() ?: return).run()
  }
}

/** A live scene whose frames a test pumps between state changes. */
internal class ScenePump(private val scene: ImageComposeScene, private val runTasks: () -> Unit) {
  private var frame = 0

  /** Renders [count] frames and returns the RGBA_8888 bytes of the last one. */
  fun pump(count: Int): ByteArray {
    // Every Image is a Skia native handle, so the discarded ones are closed too.
    repeat(count - 1) { nextFrame().close() }
    return nextFrame().use { imageBytes(it) }
  }

  /** Whether the scene asks for another frame, also for the states that changed since the last one. */
  val wantsFrame: Boolean
    get() {
      Snapshot.sendApplyNotifications()
      runTasks()
      return scene.hasInvalidations()
    }

  /** Sends one event of a finger at [position]. */
  fun touch(type: PointerEventType, position: Offset) {
    scene.sendPointerEvent(
      eventType = type,
      position = position,
      timeMillis = frame * FRAME_NANOS / 1_000_000,
      type = PointerType.Touch,
    )
  }

  private fun nextFrame(): Image {
    // Otherwise a busy machine can draw before the scene hears of a state that the test changed.
    Snapshot.sendApplyNotifications()
    runTasks()
    return scene.render(++frame * FRAME_NANOS).also { runTasks() }
  }
}

/**
 * Runs [block] on the Swing thread, as an app draws.
 *
 * Compose delivers changed states on that thread too. From another thread, a frame can fall between
 * the moment the Swing thread takes a change and the moment it tells the scene. That frame still
 * draws the old state.
 */
internal fun <T> onSwingThread(block: () -> T): T {
  if (SwingUtilities.isEventDispatchThread()) return block()
  var result: Result<T>? = null
  SwingUtilities.invokeAndWait { result = runCatching(block) }
  return checkNotNull(result).getOrThrow()
}

/** Hosts [content] in a [SURFACE]-square raster scene while [block] runs on the Swing thread. */
internal fun <T> withScene(content: @Composable () -> Unit, block: ScenePump.() -> T): T =
  onSwingThread {
    val afterFrame = AfterFrame()
    ImageComposeScene(SURFACE, SURFACE, Density(1f), afterFrame, content)
      .use { ScenePump(it, afterFrame::runTasks).block() }
  }

/**
 * Renders [content] and returns its RGBA_8888 bytes. Pumps at least two frames so the layout pass has
 * set [Sky.sourceBounds] before the overlay samples the backdrop.
 */
internal fun renderScene(frames: Int = 2, content: @Composable () -> Unit): ByteArray =
  withScene(content) { pump(frames) }

/** Reads an [Image] into a PREMUL RGBA_8888 byte buffer. */
private fun imageBytes(image: Image): ByteArray {
  val info = ImageInfo(SURFACE, SURFACE, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
  return Bitmap().use { bitmap ->
    bitmap.allocPixels(info)
    require(image.readPixels(bitmap)) { "Image.readPixels returned false" }
    bitmap.readPixels() ?: error("Bitmap.readPixels returned null")
  }
}

/**
 * Mean absolute per-byte difference over the centered [CARD_W]x[CARD_H] card region only — the region
 * the sampling node covers. Comparing the whole surface would dilute the card-local effect with the
 * unchanged surrounding backdrop. [columns] and [rows] narrow it further, in card coordinates.
 */
internal fun cardMeanAbsDiff(
  a: ByteArray,
  b: ByteArray,
  columns: IntRange = 0 until CARD_W,
  rows: IntRange = 0 until CARD_H,
): Double {
  require(a.size == b.size) { "buffers differ in size: ${a.size} vs ${b.size}" }
  var sum = 0L
  var count = 0L
  for (y in rows) {
    for (x in columns) {
      val i = cardByteIndex(x, y)
      for (c in 0 until 4) {
        sum += abs((a[i + c].toInt() and 0xFF) - (b[i + c].toInt() and 0xFF))
        count++
      }
    }
  }
  return sum.toDouble() / count
}

/** Index of the red byte of the card pixel at ([x], [y]). */
internal fun cardByteIndex(x: Int, y: Int): Int =
  (((SURFACE - CARD_H) / 2 + y) * SURFACE + (SURFACE - CARD_W) / 2 + x) * 4
