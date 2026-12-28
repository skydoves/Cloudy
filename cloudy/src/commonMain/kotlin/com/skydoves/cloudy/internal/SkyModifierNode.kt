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
package com.skydoves.cloudy.internal

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScrollModifierNode
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.toSize
import com.skydoves.cloudy.Sky
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

internal data class SkyModifierElement(val sky: Sky) : ModifierNodeElement<SkyModifierNode>() {

  override fun InspectorInfo.inspectableProperties() {
    name = "sky"
  }

  override fun create(): SkyModifierNode = SkyModifierNode(sky = sky)

  override fun update(node: SkyModifierNode) {
    node.updateSky(sky)
  }
}

/**
 * Records the content of `Modifier.sky` into the layer that the overlays of [sky] sample, and keeps the
 * sky connected to this recorder.
 */
internal class SkyModifierNode(private var sky: Sky) :
  DelegatingNode(),
  DrawModifierNode,
  GlobalPositionAwareModifierNode,
  SkyRecorderNode {

  override val recordedSky: Sky get() = sky

  override var contentCanvas: Canvas? = null
    private set

  private var graphicsLayer: GraphicsLayer? = null

  /** Whether the next frame captures the backdrop anew, other than for [refreshOnceMore]. */
  private var refreshPending = false

  // Stable invalidator the frame driver pumps each scroll frame to re-capture the moved backdrop.
  // Advances contentVersion so the API < 31 bitmap-blur cache (keyed on it) recomputes while scrolling.
  private val recapture: () -> Unit = {
    if (isAttached) {
      refreshPending = true
      sky.incrementContentVersion()
      invalidateDraw()
    }
  }

  // Forward descendant scroll/fling to the frame driver: a scrollable's scroll does not re-invoke
  // this recorder's draw, so this is the "backdrop moving now" signal that triggers re-capture + re-blur.
  private val scrollConnection = object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
      onScroll(ended = false)
      return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
      onScroll(ended = false)
      return Velocity.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
      onScroll(ended = true)
      return Velocity.Zero
    }
  }

  init {
    delegate(nestedScrollModifierNode(scrollConnection, dispatcher = null))
  }

  override fun onAttach() {
    attachToSky()
  }

  fun updateSky(newSky: Sky) {
    if (newSky === sky) return
    if (!isAttached) {
      // onDetach already left the old sky, and onAttach joins the new one.
      sky = newSky
      return
    }
    detachFromSky()
    sky = newSky
    attachToSky()
    invalidateDraw()
  }

  private var stopWatching: (() -> Unit)? = null

  private var comparison = DrawingComparison()

  private var check: Job? = null

  /** Whether a frame was drawn that [check] has not looked at. */
  private var unchecked = false

  /** Whether the backdrop changed in the last frame [check] looked at. */
  private var moving = false

  /** Whether the last frame refreshed the captures although nobody knew whether the backdrop changed. */
  private var guessed = false

  /** Whether such a motion still needs a last refresh. */
  private var owed = false

  /** How many frames the last refresh still causes, and when it or the last of them was. */
  private var echoes = 0
  private var lastEcho: TimeMark? = null

  /** Whether the frame of the last refresh is still to be drawn. */
  private var refreshing = false

  /** How many last refreshes were made since the last guess. */
  private var repeats = 0

  /** Whether the next frame shows a late result in the content, and whether a frame did since the last check. */
  private var lateResult = false
  private var lateResultShown = false

  /** When the backdrop last scrolled, and whether that scroll ended. */
  private var lastScroll: TimeMark? = null
  private var scrollEnded = false

  /**
   * Whether the captures were made in a frame in which the app changed something. The backdrop may have gone
   * on, or back, before [check] compared it, so only one more refresh makes sure what they show.
   */
  private var unsure = false

  /**
   * How long a scroll still goes on. Overscroll ends at once when [comparison] draws it, so there is no
   * comparing until it had the time to go back by itself. Not every scroll reports its end, and a finger
   * may hold still, so one without an end counts for longer.
   */
  private fun scrollRest(): Duration {
    val since = lastScroll?.elapsedNow() ?: return Duration.ZERO
    return (if (scrollEnded) OVERSCROLL else HELD_SCROLL) - since
  }

  override fun onLateResult() {
    lateResult = true
  }

  private fun onScroll(ended: Boolean) {
    scrollEnded = ended
    lastScroll = TimeSource.Monotonic.markNow()
    sky.frameDriver.onScrollActivity()
  }

  /**
   * Called before a frame that may show a change behind the glass. The first frame of a motion only shows
   * afterwards that the backdrop moves. From then on each frame refreshes the captures with it.
   *
   * Comparing before the frame would be too early: content may not be laid out yet.
   */
  private fun followBackdrop(changes: StateChanges) {
    if (!isAttached || !sky.snapshots.samplesCaptures) return
    val echo = takeEcho()
    val late = lateResult
    lateResult = false
    if (late) lateResultShown = true
    if (!changes.take() && !late) {
      guessed = false
      return
    }
    // Another sky refreshed, and nothing else happened. Comparing tells whether that shows in this one. Going
    // along with it instead would make two skies refresh each other without an end.
    val onlyOthers = changes.onlyOtherSkies && !late
    guess(echo || onlyOthers)
    if (!onlyOthers) {
      val follows = moving || scrollRest() > Duration.ZERO
      // A guess gets its last refreshes anyway, see [owed].
      if (follows || refreshPending) unsure = true
      if (follows || guessed) refreshCaptures()
    }
    unchecked = true
    afterThisFrame(checkFrame)
  }

  /** Compares what the frame has drawn, before other messages change it. */
  private val checkFrame: () -> Unit = {
    if (isAttached && unchecked) {
      // It may be waiting. What it waits for is looked at again.
      check?.cancel()
      check = coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) { checkFrames() }
    }
  }

  /** Whether the last refresh caused this frame. */
  private fun takeEcho(): Boolean {
    if (echoes == 0) return false
    echoes--
    val echo = lastEcho?.let { it.elapsedNow() < ECHO } ?: false
    lastEcho = TimeSource.Monotonic.markNow()
    return echo
  }

  /**
   * Decides whether this frame refreshes a backdrop that [comparison] cannot judge. An [echo] is a frame that a
   * refresh caused, of this sky or of another one.
   */
  private fun guess(echo: Boolean) {
    if (!comparison.isBlind) {
      guessed = false
      return
    }
    if (echo) {
      // It does not start the next motion, or a still screen would keep drawing. The backdrop may have
      // changed in it all the same, so it gets another last refresh, a few times at most.
      guessed = false
      if (repeats < MAX_REPEATS) owed = true
      return
    }
    // A refresh for an overlay in a layer causes one more frame, which must not lead to the next guess.
    guessed = !(guessed && sky.snapshots.hasLayeredOverlays)
    owed = true
    repeats = 0
  }

  private suspend fun checkFrames() {
    while (unchecked || owed) {
      if (!unchecked) {
        // The last frame of a motion can be missing: it was skipped, or Compose updated a layer inside an
        // unchanged one after the capture.
        // The last of them waits longer: values may arrive in step with the refreshes before.
        delay(if (repeats < MAX_REPEATS - 1) REST else LONG_REST)
        if (unchecked) continue
        owed = false
        repeats++
        echoes = 1
        refreshing = true
        lastEcho = TimeSource.Monotonic.markNow()
        refreshOnceMore()
        continue
      }
      val rest = scrollRest()
      if (rest > Duration.ZERO) {
        delay(rest)
        continue
      }
      unchecked = false
      // [comparison] does not see a late result.
      val late = lateResultShown
      lateResultShown = false
      moving = comparison.hasChanged(sky.backgroundLayer ?: return) || late
      // Comparing records a layer that waits for a redraw, with the last drawing of the overlay in it. The
      // overlay may have been what it waited for.
      sky.requestPendingRedraws()
      if (moving) {
        refreshCaptures()
      } else if (unsure) {
        refreshOnceMore()
      }
      unsure = false
    }
  }

  /** Joins the frame that is about to be drawn, if there is one. */
  private fun refreshCaptures() {
    recapture()
    sky.frameDriver.invalidateOverlays()
  }

  /**
   * Refreshes for something that already happened. It does not make the captures [unsure] again, or a state
   * that changes all the time beside a still backdrop would keep the refreshes going. So if the backdrop
   * changes in this very frame, and another thread changes it back before [check] compares, that is missed.
   */
  private fun refreshOnceMore() {
    val pending = refreshPending
    refreshCaptures()
    refreshPending = pending
  }

  private fun attachToSky() {
    if (sky.followsContent) startFollowing()
    sky.onFollowsContentChanged = followsContentChanged
    sky.frameDriver.attachRecorder(coroutineScope, recapture)
    sky.snapshots.attach(coroutineScope, requireGraphicsContext())
    // The overlays may still show what another recorder of this sky left.
    refreshCaptures()
  }

  private val followsContentChanged: () -> Unit = {
    stopFollowing()
    if (sky.followsContent) {
      // The backdrop may have changed since, also in the frame that comes next.
      startFollowing(changed = true)
      refreshCaptures()
    }
  }

  private fun startFollowing(changed: Boolean = false) {
    val changes = StateChanges(sky.contentVersionState, changed)
    val stop = beforeEachFrame { followBackdrop(changes) }
    stopWatching = {
      stop()
      changes.dispose()
    }
  }

  private fun stopFollowing() {
    stopWatching?.invoke()
    stopWatching = null
    check?.cancel()
    check = null
    unchecked = false
    moving = false
    guessed = false
    owed = false
    echoes = 0
    refreshing = false
    unsure = false
    lastEcho = null
    repeats = 0
    // It holds a bitmap of the size of the sky.
    comparison = DrawingComparison()
  }

  private fun detachFromSky() {
    stopFollowing()
    if (sky.onFollowsContentChanged === followsContentChanged) sky.onFollowsContentChanged = null
    lastScroll = null
    lateResult = false
    lateResultShown = false
    sky.frameDriver.detachRecorder(coroutineScope)
    sky.snapshots.detach(coroutineScope)
    sky.backgroundLayer = null
    if (sky.recorder === this) sky.recorder = null
  }

  override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
    sky.sourceBounds = Rect(coordinates.positionInRoot(), coordinates.size.toSize())
  }

  override fun ContentDrawScope.draw() {
    if (drawContext.canvas.isComparing) {
      // A sky inside another one: comparing must not record or capture anything.
      drawContent()
      return
    }
    refreshPending = false
    val context = requireGraphicsContext()
    val layer = graphicsLayer ?: context.createGraphicsLayer().also {
      graphicsLayer = it
    }

    // `sky.capturing` marks overlays absent from the blur source while recording: otherwise an
    // overlay's blur layer (which samples this backdrop) is recorded into the backdrop, forming a
    // cyclic RenderNode graph that overflows the render thread stack (issues/112). It is set inside the
    // recorded block because API 28 re-runs that block to rasterize the layer: with the flag off, the
    // overlay would capture again from within its own capture and recurse until the stack overflows.
    sky.recorder = this@SkyModifierNode
    contentCanvas = drawContext.canvas
    val recordedSky = sky
    val lastSize = layer.size
    layer.record {
      recordedSky.capturing {
        recordedSky.captureCanvas = drawContext.canvas
        this@draw.drawContent()
      }
    }
    with(recordedSky.snapshots) { captureRequested(layer, recordedSky.contentVersion) }
    // An overlay in a layer that was recorded with the sky redraws in one more frame.
    if (refreshing && recordedSky.redrawAfterCapture.isNotEmpty()) echoes++
    refreshing = false
    recordedSky.requestPendingRedraws()

    // Plain (non-snapshot) field: the overlay re-reads it each draw and the frame driver re-runs the
    // overlay, so no snapshot observation is needed. A snapshot write here caused an idle redraw loop.
    sky.backgroundLayer = layer

    drawContent()
    recordedSky.finishRedraws()
    // An overlay in a layer of its own does not draw again just because the sky around it did.
    if (lastSize != IntSize.Zero && lastSize != layer.size) recordedSky.frameDriver.redrawOverlays()
  }

  override fun onDetach() {
    detachFromSky()
    contentCanvas = null
    graphicsLayer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
    graphicsLayer = null
  }

  private companion object {
    /** How long overscroll takes to go back at most. */
    val OVERSCROLL = 1.seconds

    /** How long a finger is taken to hold a scroll that did not end. */
    val HELD_SCROLL = 5.seconds

    /** A few frames. */
    val REST = 50.milliseconds
    val LONG_REST = 300.milliseconds

    /** How long a frame that a last refresh causes takes at most. */
    val ECHO = 150.milliseconds

    /** How many last refreshes there are at most for one motion. */
    const val MAX_REPEATS = 3
  }
}
