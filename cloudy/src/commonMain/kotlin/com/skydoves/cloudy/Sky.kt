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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.TraversableNode
import com.skydoves.cloudy.internal.Insiders
import com.skydoves.cloudy.internal.SkyCircle
import com.skydoves.cloudy.internal.SkyModifierNode
import com.skydoves.cloudy.internal.SkyRecorderNode
import com.skydoves.cloudy.internal.SkySnapshotCache
import com.skydoves.cloudy.internal.backdropNeedsAcyclicSnapshot

/**
 * State holder for background blur (backdrop blur) functionality.
 *
 * [Sky] manages the captured background content and coordinate information
 * for backdrop blur rendering. The name "Sky" represents the background
 * (sky) that "cloudy" (blur) effects are applied over.
 *
 * ## Usage
 *
 * ```kotlin
 * val sky = rememberSky()
 *
 * Box(modifier = Modifier.sky(sky)) {
 *   // Background content (images, lists, etc.)
 *   AsyncImage(model = "background.jpg", modifier = Modifier.fillMaxSize())
 *
 *   // Glassmorphism overlay (cloud over the sky)
 *   Card(
 *     modifier = Modifier
 *       .align(Alignment.Center)
 *       .cloudy(sky = sky, radius = 10.dp),
 *     // An opaque card would hide the blur, which is behind its content
 *     colors = CardDefaults.cardColors(containerColor = Color.Transparent),
 *   ) {
 *     Text("Frosted Glass Card")
 *   }
 * }
 * ```
 *
 * ## State Lifecycle
 *
 * 1. [Sky] is created via [rememberSky]
 * 2. [Modifier.sky] captures content to [backgroundLayer]
 * 3. [Modifier.cloudy] with sky parameter reads and blurs the captured content
 * 4. The overlays follow the background by themselves, see [invalidate] for the exceptions
 *
 * @see rememberSky
 * @see Modifier.sky
 * @see Modifier.cloudy
 */
@Stable
public class Sky internal constructor(followsContent: Boolean = true) {

  /** During a transition the last source to attach records until it leaves. */
  internal val sources = mutableListOf<SkyModifierNode>()

  internal var followsContent = followsContent
    set(value) {
      if (field == value) return
      field = value
      sources.lastOrNull()?.followingChanged()
    }

  /**
   * GraphicsLayer containing the captured background content.
   * Set by [Modifier.sky] and read by [Modifier.cloudy].
   *
   * This is `null` initially and when the sky modifier is detached.
   *
   * Published as a plain (non-snapshot) reference: an overlay re-reads the current layer every
   * time it draws (the recorder always records into the SAME instance per recorder), and the
   * per-frame refresh is driven by [SkyFrameDriver], not by a snapshot read. Writing this as
   * snapshot state during the recorder's draw is what created the original idle redraw loop —
   * the descendant overlay read the state, got invalidated, and forced another frame forever.
   */
  internal var backgroundLayer: GraphicsLayer? = null

  /**
   * Bounds of the sky container in local coordinates. Updated from [Modifier.sky]'s
   * `onGloballyPositioned`. Plain field: read during the overlay's draw, which the frame driver
   * already re-runs each frame, so no snapshot observation is needed.
   */
  internal var sourceBounds: Rect = Rect.Zero

  /** Where the sky container is, once it is placed. */
  internal var sourceCoordinates: LayoutCoordinates? = null

  /**
   * Tells the overlays that the sky container was placed or recorded. One in another window may have to
   * redraw then: its window moves and draws on its own.
   */
  internal val onSourceChanged: MutableList<() -> Unit> = mutableListOf()

  /**
   * `true` while this sky's [Modifier.sky] recorder is recording the blur source.
   *
   * A backdrop [Modifier.cloudy] overlay is a descendant of the recorder, so the capture pass
   * re-enters the overlay's draw. The overlay reads this and draws NOTHING during capture: if it
   * drew its blur (which samples [backgroundLayer]) into the layer being recorded, that layer would
   * sample a layer that samples it — a cyclic `RenderNode` graph that overflows the render thread
   * stack (https://github.com/skydoves/Cloudy/issues/112).
   *
   * Scoped to this instance, so an overlay of a different sky is never suppressed. Supports exactly
   * ONE recorder per sky (the single backdrop container per screen). Plain (non-snapshot): capture
   * and the nested draws run synchronously on one draw pass, so no snapshot observation is needed.
   */
  internal var isCapturing: Boolean = false

  /** The node recording this sky. It tells an overlay where it sits relative to the capture. */
  internal var recorder: TraversableNode? = null

  /**
   * The overlays inside the last recording of [backgroundLayer]. It outlives the [recorder]: a layer that shows
   * this sky keeps the recording until it is drawn again. Only for a [SkyCircle].
   */
  internal var insiders: Insiders? = null

  /** Canvas of the capture in progress, or of the last one. */
  internal var captureCanvas: Canvas? = null

  /** Invalidators of the overlays that a capture recorded and that have not redrawn since. */
  internal val redrawAfterCapture: MutableList<() -> Unit> = mutableListOf()

  /** Lets the drawing that follows a capture refresh the overlays the capture recorded. */
  internal fun requestPendingRedraws() {
    if (redrawAfterCapture.isNotEmpty()) redrawAfterCapture.toList().forEach { it() }
  }

  /**
   * Takes the overlays that drawing did not reach. They need another drawing but no other capture, and only
   * once: one that its parent does not draw would be asked forever.
   */
  internal fun takePendingRedraws(): List<() -> Unit> = if (redrawAfterCapture.isEmpty()) {
    emptyList()
  } else {
    redrawAfterCapture.toList().also {
      redrawAfterCapture.clear()
    }
  }

  /** Runs [block] with this sky marked as capturing. */
  internal inline fun <T> capturing(block: () -> T): T {
    val wasCapturing = isCapturing
    isCapturing = true
    try {
      return block()
    } finally {
      isCapturing = wasCapturing
    }
  }

  /**
   * Per-frame refresh driver that keeps the blur tracking the backdrop while content moves.
   *
   * A `Modifier.sky` recorder on a non-scrolling container is not draw-invalidated by a list
   * scrolling underneath it, so its [backgroundLayer] would freeze while the list moves. The driver
   * re-invalidates the recorder + overlays while scrolling, then parks so the app idles at zero
   * frames when untouched. @see SkyFrameDriver.
   */
  internal val frameDriver: SkyFrameDriver = SkyFrameDriver()

  /** Rasterized captures of [backgroundLayer], shared by all overlays. Skiko only uses them for overlays below another layer. */
  internal val snapshots: SkySnapshotCache = SkySnapshotCache(
    invalidateOverlays = frameDriver::invalidateOverlays,
    requestCapture = { (recorder as? SkyRecorderNode)?.requestCapture() },
  )

  /**
   * Content version counter that increments every time [invalidate] (or the legacy capture path)
   * signals a background change. Used by the API < 31 bitmap blur to key its cache.
   *
   * NOT bumped per-draw anymore: an unconditional per-draw bump wrote snapshot state read during
   * the overlay's draw, re-invalidating it and self-perpetuating the idle redraw loop. The frame
   * driver now drives per-frame refresh, and this counter only marks discrete, explicit changes.
   */
  internal var contentVersion: Long = 0L
    private set

  /** Increments the content version, signaling a discrete background-content change. */
  internal fun incrementContentVersion() {
    contentVersion++
  }

  /**
   * How often the background itself changed, whichever node recorded it. See
   * [com.skydoves.cloudy.internal.Picture].
   */
  internal var changes: Long = 0L

  /**
   * The skies that this one shows and is shown by, where overlays draw layers instead of captures, or `null`. One
   * of the overlays there has to use a capture, see [SkyCircle].
   */
  internal var circle: SkyCircle? = null

  /** The [contentVersion] that [backgroundLayer] shows. */
  internal var recordedVersion: Long = 0L
    private set

  /** Called once [backgroundLayer] is recorded. */
  internal fun markRecorded() {
    recordedVersion = contentVersion
  }

  /**
   * The version to key captures of [backgroundLayer] with. It differs from [contentVersion] while an
   * overlay in another window draws before the sky does. The reader still redraws with [contentVersion].
   */
  internal fun observeRecordedVersion(): Long = recordedVersion

  /**
   * Invalidates the captured background content.
   *
   * The overlays follow scrolls, animations and changed content by themselves. Call this method for a
   * change they cannot see:
   *
   * - Content that redraws without a Compose state, such as a video in an `AndroidView`.
   * - On Android, content where only a render effect or a shadow changes, such as an animated `Modifier.blur`.
   * - On Android, a dash effect or a color matrix that a draw block makes from a value it does not read from
   *   a state itself, such as a parameter of the composable.
   * - On Android, a background with a draw block that draws something else each time it runs, unless a state
   *   that a draw block reads changes too.
   * - On platforms other than Android, any change but a scroll gesture, when the overlay sits inside the sky
   *   with a layer in between, such as an item of a `LazyColumn` in the sky.
   * - On desktop with `compose.layers.type` set to `WINDOW` or `COMPONENT`, any change but a scroll gesture,
   *   when the overlay sits in a popup or a dialog.
   *
   * With `followsContent = false` on Android this requests one new capture. For an animation,
   * use the overload that takes a duration.
   *
   * ## Example
   *
   * ```kotlin
   * val sky = rememberSky()
   *
   * Box(modifier = Modifier.sky(sky)) {
   *   AndroidView(
   *     factory = ::ChartView,
   *     update = { it.onRedraw = { sky.invalidate() } } // A View redraws without a Compose state
   *   )
   *
   *   Card(
   *     modifier = Modifier.cloudy(sky = sky, radius = 8.dp),
   *     colors = CardDefaults.cardColors(containerColor = Color.Transparent),
   *   ) {
   *     Text("Glass Card")
   *   }
   * }
   * ```
   */
  public fun invalidate() {
    if (!followsContent && backdropNeedsAcyclicSnapshot()) {
      sources.lastOrNull()?.refreshOnce()
      return
    }
    incrementContentVersion()
    frameDriver.requestRefresh()
  }

  /**
   * Like [invalidate], for a change that lasts [durationMillis]. The overlays keep refreshing for that
   * long, where a plain [invalidate] would stop partway.
   */
  public fun invalidate(durationMillis: Long) {
    if (durationMillis == 0L) return invalidate()
    require(durationMillis >= 0) { "durationMillis must be non-negative, but was $durationMillis" }
    incrementContentVersion()
    frameDriver.requestRefresh(durationMillis)
  }
}

/**
 * Creates and remembers a [Sky] instance for background blur functionality.
 *
 * This function should be called at the top of your composable hierarchy
 * where you want to enable backdrop blur effects.
 *
 * ## Example
 *
 * ```kotlin
 * @Composable
 * fun GlassmorphismScreen() {
 *   val sky = rememberSky()
 *
 *   Box(modifier = Modifier.sky(sky)) {
 *     BackgroundImage()
 *     GlassCard(modifier = Modifier.cloudy(sky = sky, radius = 8.dp))
 *   }
 * }
 * ```
 *
 * @return A remembered [Sky] instance that persists across recompositions.
 * @see Sky
 * @see Modifier.sky
 * @see Modifier.cloudy
 */
@Composable
public fun rememberSky(): Sky = rememberSky(followsContent = true)

/**
 * Remembers the same [Sky] when [followsContent] changes. Passing true follows changes to
 * the captured backdrop, just like calling rememberSky(). On Android, pass false to keep the last capture until a scroll gesture,
 * [Sky.invalidate], a resize, or a new backdrop or overlay. Live layers continue to update.
 */
@Composable
public fun rememberSky(followsContent: Boolean): Sky {
  val sky = remember { Sky(followsContent) }
  SideEffect { sky.followsContent = followsContent }
  return sky
}
