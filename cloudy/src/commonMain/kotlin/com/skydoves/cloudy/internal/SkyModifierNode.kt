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

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.TraversableNode.Companion.TraverseDescendantsAction
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.node.traverseDescendants
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.toSize
import com.skydoves.cloudy.Sky
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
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

  override val insiders = Insiders()

  override var contentCanvas: Canvas? = null
    private set

  private var graphicsLayer: GraphicsLayer? = null

  // Stable invalidator the frame driver pumps each scroll frame to re-capture the moved backdrop.
  // Advances contentVersion so the API < 31 bitmap-blur cache (keyed on it) recomputes while scrolling.
  private val recapture: () -> Unit = {
    // Asked for by the app, or by a scroll.
    refresh(ownChange = true)
  }

  private fun refresh(ownChange: Boolean) {
    if (!isAttached || !active) return
    if (ownChange) this.ownChange = true
    sky.incrementContentVersion()
    invalidateDraw()
  }

  /** Whether [requestCapture] waits for the sky to be recorded. */
  private var captureRequest: Any? = null

  // Not a refresh for a while: each of its frames would outdate the capture that an overlay starts a slow blur
  // with, and the overlay would ask again once that is done.
  override fun requestCapture() {
    if (!active || captureRequest != null) return
    val source = sky
    val request = Any()
    captureRequest = request
    coroutineScope.launch {
      awaitEndOfDrawing()
      if (!active || source !== sky) return@launch
      when (captureRequest) {
        request -> if (sky.contentVersion == sky.recordedVersion) refreshCaptures(ownChange = false)

        // A second recording already served this request. Only its readers are behind.
        null -> sky.frameDriver.invalidateOverlays()

        else -> return@launch
      }
      requestFrame()
    }
  }

  /** Whether the next capture shows a change of the sky itself, not only of an overlay inside it. */
  private var ownChange = true

  // Forward descendant scroll/fling to the frame driver: a scrollable's scroll does not re-invoke
  // this recorder's draw, so this is the "backdrop moving now" signal that triggers re-capture + re-blur.
  private val scrollConnection = object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
      if (following || source == NestedScrollSource.UserInput) onScroll(ended = false)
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

  private val comparison = DrawingComparison()

  private var check: Job? = null

  /** Whether a frame was drawn that [check] has not looked at. */
  private var unchecked = false

  /**
   * Whether anything may have changed unseen, because no overlay needed a capture. Overlays come and go in many
   * ways: they are added, enabled, or get another effect.
   */
  private var missedChanges = false

  /** Whether an overlay inside shows another picture since [check] last looked. */
  private var insideChanged = false
  private val insideNews = Channel<Unit>(Channel.CONFLATED)

  override fun onPictureInside() {
    if (!isAttached || !active || !following || sky.circle != null) return
    insideChanged = true
    if (!sky.snapshots.samplesCaptures) return
    insideNews.trySend(Unit)
    lookSoon()
  }

  private fun lookSoon() {
    if (check?.isActive != true) check = coroutineScope.launch { checkFrames() }
  }

  /**
   * Captures again when an overlay inside shows something else than the last capture. This needs no
   * comparison, and no change of the app: a slow blur inside lands whenever it is done.
   */
  private suspend fun followInside() {
    if (!insideChanged) return
    // A layer can report a completed blit while Android is still drawing its parent.
    if (backdropNeedsAcyclicSnapshot()) withFrameNanos { }
    insideChanged = false
    val picture = sky.snapshots.picture ?: return
    if (picture.inside == insiders.pictures(sky)) return
    // Android draws an overlay with a render effect into a texture. A capture can come before the render thread
    // updated the one from the last frame, but it updates those of layers recorded in the same frame itself.
    insiders.redrawChangedSince(picture)
    refreshCaptures(ownChange = false)
  }

  /** Waits, though not with [followInside]. */
  private suspend fun pause(duration: Duration) {
    val end = TimeSource.Monotonic.markNow() + duration
    while (end.hasNotPassedNow()) {
      withTimeoutOrNull(-end.elapsedNow()) { insideNews.receive() }
      followInside()
    }
  }

  /** A change in the last frame predicts motion only until the screen comes to rest. */
  private var lastMotion: TimeMark? = null

  /** Whether a capture since the last look of [check] showed something else than the one before. */
  private var changedInCapture = false

  // A comparison can see an unapplied write that missed the recording. Its next
  // frame still owes a capture even if the main queue was blocked past LONG_REST.
  private var pendingWrite = false

  /** Whether the last capture was made without a look at what it shows. */
  private var unknownCapture = false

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

  /** When the backdrop last scrolled, and whether that scroll ended. */
  private var lastScroll: TimeMark? = null
  private var scrollEnded = false

  /**
   * How long a scroll still goes on. Overscroll ends at once when [comparison] draws it, so there is no
   * comparing until it had the time to go back by itself. Not every scroll reports its end, and a finger
   * may hold still, so one without an end counts for longer.
   */
  private fun scrollRest(): Duration {
    val since = lastScroll?.elapsedNow() ?: return Duration.ZERO
    return (if (scrollEnded) OVERSCROLL else HELD_SCROLL) - since
  }

  private fun onScroll(ended: Boolean) {
    if (!active) return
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
    if (!isAttached) return
    sky.circle?.let { return followCircle(it, changes) }
    if (!sky.snapshots.samplesCaptures) {
      missedChanges = true
      return
    }
    if (missedChanges) {
      missedChanges = false
      refreshCaptures(ownChange = true)
    }
    if (insideChanged) lookSoon()
    val echo = takeEcho()
    if (!changes.take()) {
      guessed = false
      return
    }
    guess(echo)
    // Also when it stopped by now. The capture before may lack what another thread wrote meanwhile, and the
    // comparison would already know it.
    val moving = lastMotion?.let { it.elapsedNow() < LONG_REST } == true
    if (pendingWrite || moving || guessed || scrollRest() > Duration.ZERO) {
      refreshCaptures(ownChange = true)
    }
    pendingWrite = false
    unchecked = true
    lookSoon()
  }

  private fun followCircle(circle: SkyCircle, changes: StateChanges) {
    if (!changes.take()) return
    circle.onChange(sky)
    invalidateDraw()
  }

  /** Whether the last refresh caused this frame. */
  private fun takeEcho(): Boolean {
    if (echoes == 0) return false
    echoes--
    val echo = lastEcho?.let { it.elapsedNow() < ECHO } ?: false
    lastEcho = TimeSource.Monotonic.markNow()
    return echo
  }

  /** Decides whether this frame refreshes a backdrop that [comparison] cannot judge. */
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
    while (unchecked || owed || insideChanged) {
      followInside()
      if (!unchecked && !owed) continue
      if (!unchecked) {
        // The last frame of a motion can be missing: it was skipped, or Compose updated a layer inside an
        // unchanged one after the capture.
        // The last of them waits longer: values may arrive in step with the refreshes before.
        pause(if (repeats < MAX_REPEATS - 1) REST else LONG_REST)
        if (unchecked) continue
        owed = false
        repeats++
        echoes = 1
        refreshing = true
        lastEcho = TimeSource.Monotonic.markNow()
        refreshCaptures(ownChange = true)
        continue
      }
      val rest = scrollRest()
      if (rest > Duration.ZERO) {
        pause(rest)
        continue
      }
      unchecked = false
      val layer = sky.backgroundLayer ?: return
      val outdated = comparison.hasChanged(layer) || unknownCapture
      unknownCapture = false
      lastMotion = if (outdated || changedInCapture) TimeSource.Monotonic.markNow() else null
      changedInCapture = false
      // Comparing records a layer that waits for a redraw, with the last drawing of the overlay in it. The
      // overlay may have been what it waited for.
      sky.requestPendingRedraws()
      // The comparison knows the change by now, so the one before the capture finds nothing new.
      if (outdated) refreshCaptures(ownChange = true)
    }
  }

  /** Joins the frame that is about to be drawn, if there is one. */
  fun refreshOnce() = refreshCaptures(ownChange = true)

  private fun refreshCaptures(ownChange: Boolean) {
    refresh(ownChange)
    sky.frameDriver.invalidateOverlays()
  }

  private val active get() = sky.sources.lastOrNull() === this
  private val following get() = sky.followsContent || !backdropNeedsAcyclicSnapshot()
  private var position: LayoutCoordinates? = null

  private fun attachToSky() {
    sky.sources.lastOrNull()?.stopRecording()
    sky.sources += this
    startRecording()
    sky.onSourceChanged.forEach { it() }
  }

  private fun detachFromSky() {
    val wasActive = active
    sky.sources.remove(this)
    if (!wasActive) return
    stopRecording()
    sky.sources.lastOrNull()?.let {
      it.startRecording()
      it.invalidateDraw()
    }
    if (sky.sources.isEmpty()) {
      sky.frameDriver.invalidateOverlays()
      sky.onSourceChanged.forEach { it() }
    }
  }

  fun followingChanged() {
    if (!backdropNeedsAcyclicSnapshot()) return
    stopFollowing()
    if (following) {
      startFollowing()
      refreshCaptures(ownChange = true)
    }
  }

  private fun startFollowing() {
    val changes = StateChanges(Unit)
    // Where this could cause frames, nothing compares backdrops. Only skies that show each other follow a change
    // without that, see [SkyCircle], and captures while overscroll may still go back.
    val stop = beforeEachFrame(
      mayCauseFrames = {
        sky.circle != null || (sky.snapshots.samplesCaptures && scrollRest() > Duration.ZERO)
      },
    ) { followBackdrop(changes) }
    stopWatching = {
      stop()
      changes.dispose()
    }
  }

  private fun startRecording() {
    if (following) startFollowing()
    if (!backdropNeedsAcyclicSnapshot()) {
      traverseDescendants(SkyTreeKey) { inside: TraversableNode ->
        (inside as? EffectNode)?.enterNewHolder()
        TraverseDescendantsAction.ContinueTraversal
      }
    }
    position?.takeIf { it.isAttached }?.let { onGloballyPositioned(it) }
    sky.frameDriver.attachRecorder(coroutineScope, recapture)
    // Results from the recorder before would pass for those of this one.
    sky.incrementContentVersion()
    sky.frameDriver.invalidateOverlays()
    sky.snapshots.attach(coroutineScope, requireGraphicsContext()) {
      isAttached &&
        capturesReplayDrawings()
    }
  }

  private fun stopFollowing() {
    stopWatching?.invoke()
    stopWatching = null
    check?.cancel()
    check = null
    unchecked = false
    lastMotion = null
    pendingWrite = false
    changedInCapture = false
    unknownCapture = false
    missedChanges = false
    captureRequest = null
    insideChanged = false
    // Nobody knows the content that comes next.
    ownChange = true
    guessed = false
    owed = false
    echoes = 0
    refreshing = false
    lastEcho = null
    repeats = 0
    lastScroll = null
  }

  private fun stopRecording() {
    stopFollowing()
    sky.snapshots.sourceStopped()
    sky.frameDriver.detachRecorder(coroutineScope)
    sky.snapshots.detach(coroutineScope)
    sky.backgroundLayer = null
    sky.sourceCoordinates = null
    if (sky.recorder === this) sky.recorder = null
  }

  override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
    position = coordinates
    if (!active) return
    sky.sourceBounds = Rect(coordinates.positionInRoot(), coordinates.size.toSize())
    sky.sourceCoordinates = coordinates
    sky.onSourceChanged.forEach { it() }
  }

  override fun ContentDrawScope.draw() {
    if (!active || drawContext.canvas.isComparing) {
      // A sky inside another one: comparing must not record or capture anything.
      drawContent()
      return
    }
    if (DrawingReplay.isOn(drawContext.canvas)) {
      // The same for a capture of the sky around this one.
      drawContent()
      return
    }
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
    val sizeBefore = layer.size
    recordContent(layer, recordedSky)
    // Otherwise a capture of another size would have the same version, and an overlay could not tell.
    if (layer.size != sizeBefore && recordedSky.contentVersion == recordedSky.recordedVersion) {
      ownChange = true
      recordedSky.incrementContentVersion()
    }
    if (recordedSky.contentVersion != recordedSky.recordedVersion ||
      recordedSky.snapshots.picture == null
    ) {
      compareBeforeCapture(layer)
      takePicture()
    } else if (unchecked && compareBeforeCapture(layer)) {
      // A draw after an idle interval can already contain the change the next check would find.
      recordedSky.incrementContentVersion()
      takePicture()
      recordedSky.frameDriver.invalidateOverlays()
    }
    recordedSky.markRecorded()
    captureRequest = null
    val canvas = drawContext.canvas
    val size = drawContext.size
    val parentLayer = drawContext.graphicsLayer
    with(recordedSky.snapshots) { captureRequested(layer, recordedSky.recordedVersion) }
    recordedSky.snapshots.comparedReplay = null
    // A capture runs draw blocks again. One that throws there leaves this scope with the canvas it had.
    drawContext.canvas = canvas
    drawContext.size = size
    drawContext.graphicsLayer = parentLayer
    // An overlay in a layer that was recorded with the sky redraws in one more frame.
    if (refreshing && recordedSky.redrawAfterCapture.isNotEmpty()) echoes++
    refreshing = false
    recordedSky.requestPendingRedraws()

    // Plain (non-snapshot) field: the overlay re-reads it each draw and the frame driver re-runs the
    // overlay, so no snapshot observation is needed. A snapshot write here caused an idle redraw loop.
    sky.backgroundLayer = layer
    sky.onSourceChanged.forEach { it() }

    drawContent()
    recordedSky.circle?.run { onDrawn(recordedSky) }
    val missed = recordedSky.takePendingRedraws()
    // An invalidation made while drawing schedules nothing, and only the end of the frame tells which of the
    // overlays drew before this.
    coroutineScope.launch {
      val sky = sky
      if (missed.isEmpty() && !sky.snapshots.hasOverlayBehind(sky.recordedVersion)) return@launch
      awaitEndOfDrawing()
      missed.forEach { it() }
      sky.snapshots.catchUp(sky.recordedVersion)
      requestFrame()
    }
  }

  private fun ContentDrawScope.recordContent(layer: GraphicsLayer, recordedSky: Sky) =
    layer.record {
      recordedSky.capturing {
        recordedSky.captureCanvas = drawContext.canvas
        this@recordContent.drawContent()
      }
    }

  /** Notes what the capture that follows shows. */
  private fun takePicture() {
    if (ownChange) sky.changes++
    ownChange = false
    val picture = Picture(sky, sky.changes, insiders.pictures(sky))
    // Otherwise the same one again, so that its viewers find nothing new.
    if (picture != sky.snapshots.picture) sky.snapshots.picture = picture
  }

  /**
   * Compares the content at the moment of the capture that follows. Compose records a changed layer inside
   * an unchanged one only after this draw, so without this the capture would show the frame before.
   */
  private fun compareBeforeCapture(layer: GraphicsLayer): Boolean {
    if (!following || !sky.snapshots.samplesCaptures) return false
    if (scrollRest() > Duration.ZERO) {
      unknownCapture = true
      return false
    }
    // The sky does not draw what the layers inside it read.
    val changed = Snapshot.withoutReadObservation { comparison.hasChanged(layer) }
    if (changed) {
      if (Snapshot.current.hasPendingChanges()) pendingWrite = true
      changedInCapture = true
      ownChange = true
    }
    unknownCapture = false
    sky.snapshots.comparedReplay = comparison.canReplay
    return changed
  }

  override fun onDetach() {
    position = null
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
