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

package com.skydoves.cloudy.internal

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.isUnspecified
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.TraversableNode.Companion.TraverseDescendantsAction
import androidx.compose.ui.node.UnplacedAwareModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.node.traverseDescendants
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.skydoves.cloudy.CloudyState
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.IgnoreState
import com.skydoves.cloudy.MirageClock
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.Sky
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Orchestrates a pipeline against a stage-0 source: a null [sky] runs it over the node's own content, a
 * non-null [sky] over the offset [Sky][com.skydoves.cloudy.Sky] region behind it. The
 * node owns the ordered [stages], the [MirageClock] frame loop, the layer-pool [chain], the
 * [PostProcess] (clip/tint/highlight) around the effect, and (for a backdrop) the positioning +
 * frame-driver lifecycle; the [Effect] owns the actual draw. It never compiles a shader or owns
 * effect-cache state — that lives in the [Effect] (blur layer/effect, legacy bitmaps) or
 * [MirageProgramCache] (programs).
 *
 * ## Effect adoption on config change
 * [update] swaps [stages]/[postProcess]/[onStateChanged] on the cheap path, but a change to an
 * *effect-config* value (blur's fallback / scrim tint) can't be swapped into the existing
 * effect — those are constructor state of the [Effect]. When the [effectFactory] differs, [update]
 * treats it as a structural change and creates a new effect, releasing the old one's caches first.
 *
 * ## #112 cyclic RenderNode guard
 * A backdrop node is a descendant of the Sky recorder, so the capture pass re-enters its draw. Drawing
 * a backdrop-sampling effect into the layer being recorded would form a cyclic `RenderNode` graph that
 * overflows the render thread (https://github.com/skydoves/Cloudy/issues/112), so [draw] draws nothing
 * new while the sky is capturing.
 */
@OptIn(ExperimentalMirage::class)
internal class EffectNode(
  private var effectFactory: EffectFactory,
  var sky: Sky?,
  var clock: MirageClock,
  var enabled: Boolean,
  stages: List<Stage>,
  var postProcess: PostProcess,
  var onStateChanged: ((CloudyState) -> Unit)?,
) : Modifier.Node(),
  DrawModifierNode,
  UnplacedAwareModifierNode,
  PictureHolder,
  GlobalPositionAwareModifierNode,
  CompositionLocalConsumerModifierNode,
  TraversableNode {

  override val traverseKey: Any get() = SkyTreeKey

  var effect: Effect = effectFactory.create()
    private set

  var stageDeclaration: Any? = null

  var stages: List<Stage> = stages
    private set

  /** Owns the filter-layer pool and the stage-chaining draw for program stages; blur bypasses it. */
  val chain = MirageFilterChain()

  /** Reusable clip-path / highlight-brush caches for [applyPostProcess]; released on detach. */
  val postProcessCache = PostProcessCache()

  /** Kept here because a config change replaces the [effect], but not what is on screen. */
  val shownContent = ShownContent()

  // Async GLES backdrop runner (API 29-32 band, where a mirage filter is a Blit, not a RenderEffect).
  // Lazily used only when an applicable filter reports FilterApplication.Blit; null-cost otherwise.
  private val glesBackdrop = MirageGlesBackdrop()

  /** Backdrop-only: this node's root position, from which the backdrop sample offset is derived. */
  private var positionInRoot: Offset = Offset.Zero

  private var coordinates: LayoutCoordinates? = null

  /** The offset of the last draw, unspecified if it did not show the sky. */
  private var drawnOffset: Offset = Offset.Unspecified

  /** The [Sky.recordedVersion] of the last draw, or -1 if there was none yet. */
  private var drawnVersion: Long = -1L

  /** The size of the sky in the last draw. */
  private var drawnSkySize: IntSize? = null

  /**
   * Redraws for a sky in another window. Either window can move while nothing moves inside it, and this
   * one may have drawn before the sky was recorded.
   */
  private val followWindows: () -> Unit = {
    val sky = sky
    if (sky != null && isAttached) {
      updateMissingSkyWarning()
      val other = isInOtherWindow()
      watchOtherWindow(other)
      if (other && drawnOffset.isSpecified) {
        val changed = sampleOffset() != drawnOffset || sky.recordedVersion != drawnVersion ||
          sky.backgroundLayer?.size != drawnSkySize
        if (changed) invalidateDraw()
      }
    }
  }

  private var otherWindow: Job? = null

  /**
   * Redraws the glass after every change of a state, which anything that moves goes through, where
   * [popupsKeepTheirPicture]. It does so for two frames, because the sky may draw after it in the first.
   */
  private fun watchOtherWindow(other: Boolean) {
    if (!other || !popupsKeepTheirPicture()) {
      otherWindow?.cancel()
      otherWindow = null
      return
    }
    if (otherWindow?.isActive == true) return
    otherWindow = coroutineScope.launch {
      val changes = Channel<Unit>(Channel.CONFLATED)
      // Apply observers run on the thread that applied the snapshot.
      val observer = Snapshot.registerApplyObserver { _, _ -> changes.trySend(Unit) }
      try {
        for (change in changes) {
          if (drawnOffset.isUnspecified) continue
          invalidateDraw()
          withFrameNanos { }
          invalidateDraw()
        }
      } finally {
        observer.dispose()
      }
    }
  }

  /** mirageTime, in seconds. Plain field (not snapshot state); the clock loop invalidateDraw()s. */
  private var timeSeconds: Float = 0f

  /** Wall-clock nanos of the first Auto frame, so timeSeconds is measured from attach. */
  private var startNanos: Long = -1L

  /** True if any program stage's compiled kernel references mirageTime (computed at warm time). */
  private var pipelineUsesTime: Boolean = false

  // The running Auto-clock frame loop, if any. Cancelled before a re-warm launches a new one.
  private var frameLoopJob: Job? = null

  // Stable re-blur invalidator (a field, not a fresh lambda) so the frame driver can identity-match it.
  // One that is not placed, such as an item that a list made in advance, has no layer of its own yet: its
  // invalidation would redraw the whole list. It draws when it is placed.
  private val reblur: () -> Unit = {
    if (isAttached && placed) invalidateDraw()
  }

  /** What this node shows on the screen, or `null` when nobody has to know. */
  var shown: Shown? = null
    private set

  /** The sky whose layer the last drawing of this node refers to, or `null` when it holds only pixels. */
  var liveSky: Sky? = null
    private set

  /**
   * The layer of [liveSky] as a node inside another sky draws it. A recording of that sky can outlive a change here,
   * but it only refers to this layer. So emptying it takes [liveSky] out of all recordings at once.
   */
  private var link: GraphicsLayer? = null

  private fun linkTo(layer: GraphicsLayer): GraphicsLayer {
    val link = link ?: requireGraphicsContext().createGraphicsLayer().also { link = it }
    link.record(Density(1f), LayoutDirection.Ltr, layer.size) { drawLayer(layer) }
    return link
  }

  /** Called when the drawing of this node is outdated. */
  private fun cutLink(isDrawing: Boolean = false) {
    if (liveSky == null) return
    liveSky = null
    link?.record(Density(1f), LayoutDirection.Ltr, IntSize(1, 1)) {}
    if (isDrawing) checkCirclesAfterDrawing() else checkCircles()
  }

  /**
   * Called when the skies around may not form a circle any more. A node that is drawn for a sky and for the screen
   * may be live again before the frame is over.
   */
  private fun checkCirclesAfterDrawing() {
    if (circlesAround.isEmpty()) return
    coroutineScope.launch {
      awaitEndOfDrawing()
      checkCircles()
    }
  }

  private val circlesAround
    get() = holders.keys.mapNotNullTo(LinkedHashSet()) {
      (it as? SkyRecorderNode)?.recordedSky?.circle
    }

  private fun checkCircles() = circlesAround.forEach { it.checkAgain() }

  /** Whether it shows a capture only because its sky and one around it show each other. */
  var closesCircle = false
    private set

  private var circleLayer: GraphicsLayer? = null

  private fun leaveCircle(sky: Sky) {
    circleLayer?.let {
      sky.snapshots.removeReturn(it, skiesAround)
      requireGraphicsContext().releaseGraphicsLayer(it)
      circleLayer = null
    }
    closesCircle = false
    sky.circle?.endIfOpen()
  }

  /** Tells this node from others in a [Picture]. Another one after it was gone, as for any new overlay. */
  var pictureKey: Any = Any()
    private set

  override val insiders = Insiders()

  /** Whether [insiders] belong to a picture of this node. */
  val holdsContent: Boolean get() = sky == null && enabled && effect.holdsContent(this)

  private var holders: Map<PictureHolder, Set<Sky>> = emptyMap()

  /** Tells those whose pictures contain this node when it shows something else than before. */
  fun reportShown(now: Shown?) {
    if (closesCircle &&
      now?.picture != shown?.picture
    ) {
      sky?.let { it.circle?.onNewCaptureShown(it) }
    }
    val found = if (now == null) emptyMap() else pictureHolders()
    if (found != holders) {
      for (holder in holders.keys) if (holder !in found) holder.insiders.remove(this)
      for ((holder, leftOutOf) in found) holder.insiders.add(this, leftOutOf)
      holders = found
    } else if (now == shown) {
      return
    }
    shown = now
    for (holder in found.keys) holder.onPictureInside()
  }

  /** Called when a sky is put around this node, which does not make it draw. */
  fun enterNewHolder() {
    if (shown == null) return
    skiesAround = findSkiesAround()
    val found = pictureHolders()
    for ((holder, leftOutOf) in found) holder.insiders.add(this, leftOutOf)
    holders = holders + found
    invalidate()
  }

  override fun onPictureInside() = effect.onPictureInside(this)

  private fun circleScale(): Int {
    val blur = stages.singleOrNull() as? Stage.PlatformFilter ?: return 1
    return captureScaleFor(radiusPx(blur))
  }

  private fun leaveHolders() {
    cutLink()
    sky?.let(::leaveCircle)
    drawn = Shown.Nothing
    for (holder in holders.keys) holder.insiders.remove(this)
    holders = emptyMap()
    shown = null
  }

  /** Whether this node was drawn since it was last taken off the screen. */
  private var placed = false

  private var warning: Job? = null
  private var warned = false

  private fun updateMissingSkyWarning() {
    if (warned || !backdropNeedsAcyclicSnapshot()) return
    val source = sky
    if (!enabled || !placed || source == null || source.sources.isNotEmpty()) {
      warning?.cancel()
      warning = null
    } else if (warning == null) {
      warning = coroutineScope.launch {
        delay(5_000)
        warned = true
        warnMissingSky()
      }
    }
  }

  override fun onReset() {
    warned = false
    onUnplaced()
  }

  override fun onUnplaced() {
    placed = false
    updateMissingSkyWarning()
    leaveHolders()
  }

  /** Whether nothing of the sky ever shows here, so it needs no capture. */
  private val showsOnlyCover: Boolean
    get() = postProcess.cover.isSpecified && !pipelineRendersOverSky(stages)

  private val captureOverlay = object : SkySnapshotCache.Overlay {
    private val draws get() = isAttached && enabled && stages.isNotEmpty() && !showsOnlyCover

    override val nextScale: Int?
      get() = when {
        !draws -> null
        closesCircle || isRecordedToo -> circleScale()
        else -> this@EffectNode.effect.captureScale(this@EffectNode)
      }

    override val samplesCaptures: Boolean
      get() = draws && (closesCircle || this@EffectNode.effect.samplesCaptures(this@EffectNode))

    private var askedFor = -1L
    private var askedSky: Sky? = null

    override fun isBehind(version: Long): Boolean {
      if (!draws || !placed) return false
      if (closesCircle && drawnVersion == version) return isBehindInCircle()
      // Each sky counts its versions on its own.
      if (drawnVersion == version || (askedFor == version && askedSky === sky)) return false
      // A layer of the sky changes by itself once it is drawn, but it has to be there first. What was drawn
      // decides, not what the effect usually does: a layer in between makes it use a capture.
      return !drawn.isLive || drawnVersion == -1L
    }

    override fun onSourceStopped() = cutLink()

    override val closesCircle: Boolean get() = this@EffectNode.closesCircle

    override fun checkCircle() {
      val source = sky ?: return
      if (skiesInCircle(source) != null) return
      // A hidden parent may never draw this node again.
      leaveCircle(source)
      invalidate()
    }

    private var askedInCircle: Picture? = null

    /** The version stays the same there, see [SkyCircle]. */
    private fun isBehindInCircle(): Boolean {
      val newest = sky?.snapshots?.picture
      return shown?.picture != newest && askedInCircle != newest
    }

    override fun catchUp(version: Long) {
      askedInCircle = sky?.snapshots?.picture
      askedFor = version
      askedSky = sky
      invalidateDraw()
    }
  }

  // Last state relayed to onStateChanged, so a steady-state frame does not re-notify the same state.
  private var lastNotifiedState: CloudyState? = null

  fun update(
    effectFactory: EffectFactory,
    sky: Sky?,
    clock: MirageClock,
    enabled: Boolean,
    stages: List<Stage>,
    postProcess: PostProcess,
    onStateChanged: ((CloudyState) -> Unit)?,
  ) {
    // Re-home the scroll-refresh overlay when the sky changes. This covers all four transitions the
    // same node can see when a call site swaps Modifier.mirage/cloudy between a content source (null
    // sky) and a backdrop: null->null no-ops, X->null removes the old overlay (else it leaks forever),
    // null->X registers on the new sky, X->Y removes-then-adds.
    val previous = this.sky
    if (previous !== sky && isAttached) {
      warning?.cancel()
      warning = null
      previous?.let(::leaveSky)
      sky?.let(::joinSky)
      // The cached snapshot / GLES blit came from the old sky's layer and key on contentVersion + size;
      // any real sky change (including a drop to null) makes them stale, so drop both. Only when there
      // was actually an old sky to invalidate from.
      if (previous != null) {
        glesBackdrop.release()
      }
    }

    // An effect-config change (blur fallback / scrim tint) can't be swapped into the live
    // effect instance, so a differing factory is a structural change that creates a new one.
    val effectChanged = effectFactory != this.effectFactory
    val structuralChange = effectChanged || sky != this.sky || clock != this.clock ||
      enabled != this.enabled || !sameStructure(this.stages, stages)

    val continuesClock = sky == this.sky && clock == this.clock && enabled == this.enabled &&
      differsOnlyInNumbers(this.stages, stages)

    if (structuralChange && isAttached) {
      cutLink()
      // Release the old effect's caches before adopting the new one / a new pipeline structure.
      this.effect.detach(this)
    }

    if (effectChanged) {
      this.effectFactory = effectFactory
      this.effect = effectFactory.create()
    }
    this.sky = sky
    if (clock is MirageClock.Paused) timeSeconds = resolveTime()
    this.clock = clock
    this.enabled = enabled
    if (isAttached) updateMissingSkyWarning()
    this.stages = stages
    this.postProcess = postProcess
    if (onStateChanged == null || onStateChanged === IgnoreState) lastNotifiedState = null
    this.onStateChanged = onStateChanged

    if (!structuralChange) {
      if (isAttached) invalidateDraw()
      return
    }

    if (isAttached) {
      chain.release(requireGraphicsContext())
      // The result of another pipeline may show what the new one has to hide.
      if (postProcess.cover.isSpecified) glesBackdrop.release()
      warmAndSchedule(continuesClock)
      invalidateDraw()
    }
  }

  override fun onAttach() {
    warmAndSchedule()
    sky?.let(::joinSky)
  }

  override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
    this.coordinates = coordinates
    if (sky == null) return
    val newPosition = coordinates.positionInRoot()
    if (newPosition != positionInRoot) {
      positionInRoot = newPosition
      if (isAttached) invalidateDraw()
    }
    followWindows()
  }

  /**
   * Resolve every program stage (so it is known whether one reads the time, and the draw loop enters with programs ready),
   * then start the frame loop when the clock is Auto and some stage is time-driven. The time starts from 0,
   * unless the pipeline [continuesClock].
   */
  private fun warmAndSchedule(continuesClock: Boolean = false) {
    var usesTime = false
    for (stage in stages) {
      if (stage !is Stage.Program) continue
      if (FrameUniform.Time in stage.program?.compiled?.frameUniforms.orEmpty()) usesTime = true
    }
    pipelineUsesTime = usesTime
    if (!continuesClock) startNanos = -1L
    if (enabled) {
      val overSky = sky != null
      skippedStages(stages, overSky).forEach { warnSkippedStage(it, overSky) }
    }

    frameLoopJob?.cancel()
    frameLoopJob = if (enabled && clock is MirageClock.Auto && usesTime) {
      coroutineScope.launch {
        while (isActive) {
          withFrameNanos { now ->
            if (startNanos < 0L) startNanos = now
            timeSeconds = ((now - startNanos) / 1_000_000_000f) % TIME_WRAP_SECONDS
            invalidateDraw()
          }
        }
      }
    } else {
      null
    }
  }

  /** The snapshot states that the last [draw] read. */
  private val drawnStates = mutableSetOf<Any>()

  override fun ContentDrawScope.draw() {
    if (drawContext.canvas.isComparing) return compareDrawing()
    if (DrawingReplay.isOn(drawContext.canvas)) return replayDrawing()
    if (!placed) {
      placed = true
      updateMissingSkyWarning()
    }
    // The last drawing of a sky that is capturing stays on the screen, with what it read.
    if (sky?.isCapturing != true) drawnStates.clear()
    val closedCircle = closesCircle
    Snapshot.observe(readObserver = { drawnStates += it }) { drawNode() }
    if (sky?.isCapturing != true) {
      if (!drawn.isLive) cutLink(isDrawing = true)
      if (closedCircle && !closesCircle) {
        // The next drawing in this frame may close it again, which has to find the same circle.
        coroutineScope.launch {
          awaitEndOfDrawing()
          if (!closesCircle) this@EffectNode.sky?.let(::leaveCircle)
        }
      }
      reportShown(
        when {
          sky != null -> if (enabled) drawn else Shown.Nothing
          holdsContent -> effect.contentShown(this@EffectNode)
          else -> null
        },
      )
    }
    if (sky != null && DrawingReplay.isRunning) DrawingReplay.recorded(reblur)
  }

  /**
   * Stands in for [draw] while a sky around this node is captured, see [DrawingReplay]. Where it does not
   * draw, it reads what [draw] did for the same reason as [compareDrawing].
   */
  private fun ContentDrawScope.replayDrawing() {
    val sky = sky
    if (sky != null && DrawingReplay.leavesOut(sky.snapshots)) {
      drawnStates.stateValues()
    } else if (sky != null && sky.isCapturing) {
      // A sky further out is being recorded. Its overlays keep their last drawing until that is done.
      overlayLayers[sky]?.let { drawLayer(it) }
      drawnStates.stateValues()
    } else {
      // The screen still shows what was drawn before this, also when the sky was captured since.
      val onScreen = drawn
      val offset = drawnOffset
      val version = drawnVersion
      val skySize = drawnSkySize
      drawEffect(layered = overlayLayers.isNotEmpty())
      drawn = onScreen
      drawnOffset = offset
      drawnVersion = version
      drawnSkySize = skySize
      // It may draw less than on the screen, such as a finished blur without the content below it.
      drawnStates.stateValues()
    }
  }

  /**
   * Stands in for [draw] while the sky around this node is compared. The layer around it unsubscribes from
   * every state that this run does not read, so it reads what [draw] did.
   */
  private fun ContentDrawScope.compareDrawing() {
    // A glass is no part of its own backdrop.
    if (sky?.isCapturing == true) {
      return drawContext.canvas.withoutComparing { drawnStates.stateValues() }
    }
    drawContext.canvas.compare(drawnStates.stateValues())
    drawContext.canvas.compare(timeSeconds)
    drawContext.canvas.compare(
      stages.filterIsInstance<Stage.PlatformFilter>().map { it.radius to it.progressive },
    )
    drawContext.canvas.compare(postProcess.copy(shape = RectangleShape))
    drawOutline(postProcess.shape.createOutline(size, layoutDirection, this), Color.Black)
    drawContext.canvas.compare(effectFactory)
    if (enabled) {
      val skipped = skippedStages(stages, overSky = sky != null)
      for (stage in stages) if (stage is Stage.Program && stage !in skipped) compareStage(stage)
    }
    // The content below a blur is not on the screen. The blur compares it, and reports what it shows.
    val hidesContent = holdsContent && effect.hidesContent
    drawContext.canvas.compare(hidesContent)
    if (!hidesContent) drawContent()
  }

  /** A recomposition can put other values into the blocks of a stage without a state that they read. */
  private fun DrawScope.compareStage(stage: Stage.Program) {
    val canvas = drawContext.canvas
    canvas.compare(stage.shader)
    resetToDefaults(stage.uniforms, UniformSchema(stage.uniforms.schemaEntries))
    stage.uniformsBlock?.invoke(stage.uniforms)
    for (value in uniformValues(stage.uniforms)) {
      if (value is Pair<*, *>) {
        canvas.compare(value.first)
        canvas.compare(value.second)
      } else {
        canvas.compare(value)
      }
    }
    // These are no part of the hash of the shader.
    canvas.compare(colorMatrixOf(stage)?.values?.toList())
    if (stage is Stage.ProgramFilter) canvas.compare(stage.contentBlur(density))
  }

  private fun ContentDrawScope.drawNode() {
    // #112: sample nothing while this sky is recording. Must be the first statement.
    val sky = sky
    if (sky != null && sky.isCapturing) {
      if (sky.snapshots.isRasterizing) return
      if (sky.recorder != null && drawContext.canvas !== sky.captureCanvas) {
        // A layer sits between the sky and this node, and the screen shows the recording made here, so
        // drawing nothing would erase the overlay. Draw it as a layer the capture can hide, and
        // refresh that layer when the capture is over. Below two layers the refresh misses this frame, see
        // [Sky.takePendingRedraws], so a new layer starts with the cover.
        val recording = recordingSky(sky)
        val isNew = recording !in overlayLayers
        val overlay = overlayLayer(recording, sky)
        if (recording === sky) onRecordedInOwnSky(true)
        if (isNew && enabled &&
          postProcess.cover.isSpecified
        ) {
          recordOverlay(overlay) { drawCover() }
        }
        drawLayer(overlay)
        // In a replay the redraw comes in this frame, see [DrawingReplay.recorded].
        if (!DrawingReplay.isRunning &&
          reblur !in sky.redrawAfterCapture
        ) {
          sky.redrawAfterCapture += reblur
        }
      } else {
        onRecordedInOwnSky(false)
      }
      return
    }
    sky?.redrawAfterCapture?.remove(reblur)
    val placement = sky?.placementOf(this@EffectNode, drawContext.canvas)
    if (sky != null && placement == OverlayPlacement.Layered) {
      val recording = recordingSky(sky)
      val overlay = overlayLayer(recording, sky)
      if (recording === sky) {
        isEffectInOverlay = true
        onRecordedInOwnSky(true)
      }
      recordOverlay(overlay) { drawEffect(layered = true) }
      drawLayer(overlay)
    } else {
      isRecordedToo = overlayLayers.keys.any { it !== sky }
      releaseOverlayLayers()
      drawEffect(layered = false)
    }
  }

  private fun ContentDrawScope.recordOverlay(
    overlay: GraphicsLayer,
    block: ContentDrawScope.() -> Unit,
  ) {
    // While recording, this scope's density is the scope itself, so reading it would never return.
    val drawDensity = Density(density, fontScale)
    val canvasAround = drawContext.canvas
    overlay.record {
      this@recordOverlay.drawContext.density = drawDensity
      canvasAroundOverlay = canvasAround
      overlayCanvas = drawContext.canvas
      try {
        this@recordOverlay.block()
      } finally {
        overlayCanvas = null
        canvasAroundOverlay = null
      }
    }
  }

  /** The sky whose recording this node is drawn for now. The one of a layer between is taken as that of [sky]. */
  private fun DrawScope.recordingSky(sky: Sky): Sky =
    (if (backdropNeedsAcyclicSnapshot()) null else recordingSky(drawContext.canvas)) ?: sky

  /** The canvas of an overlay layer while it is recorded, and the one that the layer is drawn on. */
  var overlayCanvas: Canvas? = null
    private set
  var canvasAroundOverlay: Canvas? = null
    private set

  /**
   * Everything this node draws, while a layer sits between it and its sky. There is one for each sky that records
   * it, because what the others show must not get into the one that this node shows.
   */
  private val overlayLayers = mutableMapOf<Sky, GraphicsLayer>()

  /**
   * Whether the last frame also drew this node for the recording of another sky. That one shows a capture, which has
   * to be there before: asking for it then takes another frame, which would ask again.
   */
  private var isRecordedToo = false

  private fun overlayLayer(recording: Sky, sky: Sky): GraphicsLayer =
    overlayLayers.getOrPut(recording) {
      requireGraphicsContext().createGraphicsLayer().also(sky.snapshots::addLayeredOverlay)
    }

  private fun releaseOverlayLayers() {
    if (overlayLayers.isEmpty()) return
    for (overlay in overlayLayers.values) {
      sky?.snapshots?.removeLayeredOverlay(overlay)
      requireGraphicsContext().releaseGraphicsLayer(overlay)
    }
    overlayLayers.clear()
  }

  /**
   * Whether the last recording of [sky] contains the content of this node. That is so when this node is in a layer
   * there, and until the sky records for the first time with this node.
   */
  var isInOwnSky = true
    private set

  /** Whether a layer in [overlayLayers] for [sky], maybe one from before, contains the layers of the effect. */
  private var isEffectInOverlay = false

  private fun onRecordedInOwnSky(isInside: Boolean) {
    if (isInOwnSky == isInside || backdropNeedsAcyclicSnapshot()) return
    isInOwnSky = isInside
    contentEntersSky(isInside)
  }

  /** Called when the sky now contains the overlays in the content of this node too, or no longer does. */
  private fun contentEntersSky(enters: Boolean) {
    if (backdropNeedsAcyclicSnapshot()) return
    traverseDescendants(SkyTreeKey) { inside: TraversableNode ->
      if (inside is EffectNode) {
        // It may not draw what shows it.
        if (enters) inside.cutLink(isDrawing = true)
        inside.invalidate()
      }
      TraverseDescendantsAction.ContinueTraversal
    }
  }

  /** The other skies whose layers contain what this node draws. */
  var skiesAround: Set<Sky> = emptySet()
    private set

  /** What the last [drawEffect] of a node with a sky showed. */
  private var drawn: Shown = Shown.Nothing

  private fun ContentDrawScope.drawEffect(layered: Boolean) {
    val sky = sky
    drawnOffset = Offset.Unspecified
    drawn = Shown.Nothing
    closesCircle = false
    if (!enabled || (stages.isEmpty() && postProcess.cover.isUnspecified)) {
      drawContent()
      return
    }

    val width = size.width
    val height = size.height
    if (width <= 0f || height <= 0f) {
      drawContent()
      return
    }

    val intSize = IntSize(width.toInt(), height.toInt())

    val recordSource: DrawScope.() -> Unit
    if (sky == null) {
      recordSource = { this@drawEffect.drawContent() }
    } else {
      val backgroundLayer = sky.backgroundLayer
      val backdropOffset = sampleOffset()
      if (!showsOnlyCover) {
        drawnOffset = backdropOffset
        drawnVersion = if (backgroundLayer == null) -1L else sky.observeRecordedVersion()
        drawnSkySize = backgroundLayer?.size
      }
      if (backgroundLayer == null || showsOnlyCover) {
        // No captured backdrop yet, or none that shows: draw this node's own content and relay any state.
        drawCover()
        drawContent()
        relayState()
        return
      }

      var captured = true
      var snapshot: SkySnapshotCache.Snapshot? = null
      if (!backdropNeedsAcyclicSnapshot()) {
        val around = findSkiesAround()
        if (!around.containsAll(skiesAround)) checkCirclesAfterDrawing()
        skiesAround = around
      }
      closesCircle = !layered && !backdropNeedsAcyclicSnapshot() && wouldCloseCircle(sky)
      if (!layered && !closesCircle && liveSky == null && skiesAround.isNotEmpty() &&
        sky.snapshots.awaitingSource(skiesAround)
      ) {
        drawCover()
        drawContent()
        relayState()
        return
      }
      if (layered || closesCircle || backdropNeedsAcyclicSnapshot()) {
        cutLink(isDrawing = true)
        // Android: sample the sky's shared rasterized capture rather than a live
        // drawLayer(backgroundLayer), which would close the issue-112 RenderNode cycle. Blur samples a
        // capture at its own scale and ignores this source, so it must not pay for a full-size one.
        val blur = stages.singleOrNull() as? Stage.PlatformFilter
        snapshot = if (blur != null && backdropNeedsAcyclicSnapshot()) {
          null
        } else {
          val scale = if (blur != null) captureScaleFor(radiusPx(blur)) else 1
          with(sky.snapshots) { obtain(backgroundLayer, sky.observeRecordedVersion(), scale) }
        }
        val drawn = snapshot
        captured = drawn != null && drawn.covers(backgroundLayer, backdropOffset, size)
        recordSource = { drawn?.let { drawSnapshotRegion(it, backdropOffset) } }
      } else {
        // Skiko: the capture reaches no overlay that draws here, so sample the live sky layer directly,
        // synchronous in this draw pass (no async snapshot latency).
        if (isEffectInOverlay) {
          // The recording of the sky contains the layers of the effect. It must not end up in there itself.
          effect.detach(this@EffectNode)
          chain.release(requireGraphicsContext())
          isEffectInOverlay = false
        }
        val source = linkTo(backgroundLayer)
        liveSky = sky
        recordSource = {
          drawContext.canvas.save()
          drawContext.canvas.translate(-backdropOffset.x, -backdropOffset.y)
          drawLayer(source)
          drawContext.canvas.restore()
        }
      }

      drawn = when {
        snapshot != null -> Shown(snapshot.picture)

        // Nothing captured yet, and nothing to draw. The effect tells when it takes a capture of its own.
        layered || closesCircle || backdropNeedsAcyclicSnapshot() -> Shown.Nothing

        else -> Shown(sky.snapshots.picture, isLive = true)
      }

      // API 29-32 GLES band: a mirage filter is a Blit (async FBO capture) the synchronous chain cannot
      // run, so it is routed to the async GLES runner here — before the generic Effect path, which
      // cannot express a suspend blit. Returns true if it handled this frame. Android-only (GLES is
      // never resolved on skiko: prepareGlesBlit returns null there), backdrop-only, and mirage-only
      // (blur is never a Blit); every other band falls through to the generic path below.
      val covers = postProcess.cover.isSpecified
      val isCurrent = snapshot?.isCurrent(backgroundLayer, sky.observeRecordedVersion()) == true
      if (drawBackdropGles(
          sky,
          isCurrent,
          backdropOffset,
          intSize,
          recordSource,
          snapshot,
          backgroundLayer.size,
        )
      ) {
        drawContent()
        relayState()
        return
      }
      if (covers && (!captured || !pipelineRenders(stages))) {
        drawn = Shown.Nothing
        drawCover()
        drawContent()
        relayState()
        return
      }
    }

    // Scrim tier (API < 31 scrim): draw the scrim over the backdrop region, then this node's content
    // behind, without running the effect. The scrim carries the tint itself (no PostProcess tint or
    // highlight), so only the shape clip applies.
    if (effect.shouldDrawContentBehind(this@EffectNode)) {
      val contentScope = this
      clipToShape(postProcess.shape, intSize, postProcessCache, clipRectangle = true) {
        with(effect) { contentScope.drawScrim(this@EffectNode, recordSource) }?.let { drawn = it }
      }
      if (sky != null) drawContent()
      relayState()
      return
    }

    // A backdrop is always clipped to the node bounds (its blur layer's CLAMP bloom must not smear
    // over siblings); the content-source blur is deliberately unclipped so its bloom bleeds like the
    // pre-pipeline graphicsLayer render effect did. See [clipToShape].
    fun ContentDrawScope.render() {
      applyPostProcess(postProcess, intSize, postProcessCache, clipRectangle = sky != null) {
        drawOverCover {
          with(effect) { draw(this@EffectNode, recordSource) }?.let { drawn = it }
        }
      }
    }
    if (closesCircle && sky != null) {
      val layer = circleLayer ?: requireGraphicsContext().createGraphicsLayer().also {
        circleLayer = it
        sky.snapshots.addReturn(it)
      }
      recordOverlay(layer) { render() }
      drawLayer(layer)
    } else {
      render()
    }

    // A content-source pipeline's filters replace the content, so the chain already drew it. A backdrop
    // grades the region behind the node, so the node's own content is drawn on top.
    if (sky != null) drawContent()
    relayState()
  }

  /**
   * API 29-32 GLES mirage backdrop: if the first applicable filter is a [FilterApplication.Blit] (async
   * FBO capture the sync chain cannot run), route it to the [glesBackdrop] runner and return `true`.
   * Returns `false` for every other case (self-lit is filtered upstream; blur is never a Blit; AGSL /
   * skiko / API < 33 apply through the generic chain path), leaving the caller to run the normal path.
   *
   * The input is the part of the shared snapshot behind this node, which [recordRaw] draws. A capture of the
   * sky per node does not work: on API 30 and 32 only the first of several in a row has pixels. The blit only
   * runs while [isCurrent], or it would cache an older backdrop under the current version. Until then the
   * last result stays, or the placeholder: the snapshot itself or the [PostProcess.cover].
   */
  private fun ContentDrawScope.drawBackdropGles(
    sky: com.skydoves.cloudy.Sky,
    isCurrent: Boolean,
    offset: Offset,
    area: IntSize,
    recordRaw: DrawScope.() -> Unit,
    snapshot: SkySnapshotCache.Snapshot?,
    skySize: IntSize,
  ): Boolean {
    val (width, height) = size
    val density = density()
    val time = resolveTime()

    val blitStage = blitStageOf(stages) ?: return false
    val blitProgram = blitStage.program ?: return false

    val glesBlit = blitProgram.backend.prepareGlesBlit(
      blitProgram,
      blitStage.uniforms,
      blitStage.uniformsBlock,
      width,
      height,
      density,
      time,
      contentBlur = { blitStage.contentBlur(density) },
    ) ?: return false

    val visible = visibleSky(offset, skySize, size)
    if (visible.isEmpty) {
      if (!DrawingReplay.isOn(drawContext.canvas)) glesBackdrop.release()
      drawn = Shown.Nothing
      drawCover()
      return true
    }
    val picture = snapshot?.picture
    val placeholder: DrawScope.() -> Unit = when {
      postProcess.coverLiesUnder -> ({})
      postProcess.cover.isSpecified -> ({ drawRect(postProcess.cover) })
      else -> recordRaw
    }
    applyPostProcess(postProcess, area, postProcessCache, clipRectangle = false) {
      drawOverCover {
        clipRect(visible.left, visible.top, visible.right, visible.bottom) {
          with(glesBackdrop) {
            drawn = this@drawOverCover.draw(
              context = graphicsContext(),
              scope = coroutineScope,
              blit = glesBlit,
              key = GlesBackdropKey(
                contentVersion = sky.observeRecordedVersion(),
                size = IntSize(
                  width.roundToInt().coerceAtLeast(1),
                  height.roundToInt().coerceAtLeast(1),
                ),
                offset = offset,
                density = density,
                program = blitProgram.backend,
                uniforms = uniformValues(blitStage.uniforms),
                contentBlur = blitStage.contentBlur(density),
              ),
              hasInput = isCurrent,
              picture = picture,
              placeholder = Shown(picture.takeIf { !postProcess.cover.isSpecified }, "placeholder"),
              recordRaw = placeholder,
              recordInput = {
                if (snapshot != null && visible.size != size) {
                  drawExtendedSky(snapshot.bitmap, offset)
                } else {
                  recordRaw()
                }
              },
              captureInput = { it.toImageBitmap() },
              invalidate = { if (isAttached) invalidateDraw() },
            )
          }
        }
      }
    }
    return true
  }

  /** Draws [effect], over the cover if that [lies under it][PostProcess.coverLiesUnder]. */
  private inline fun ContentDrawScope.drawOverCover(effect: ContentDrawScope.() -> Unit) {
    if (!postProcess.coverLiesUnder) return effect()
    // At the edge of a clip each drawing blends on its own, so the cover would show there as a line around
    // the effect. A layer blends once.
    val blendsAtEdge = postProcess.shape !== RectangleShape
    if (blendsAtEdge) drawContext.canvas.saveLayer(size.toRect(), Paint())
    drawRect(postProcess.cover)
    effect()
    if (blendsAtEdge) drawContext.canvas.restore()
  }

  private fun ContentDrawScope.drawCover() {
    if (postProcess.cover.isUnspecified) return
    val area = IntSize(size.width.toInt(), size.height.toInt())
    clipToShape(postProcess.shape, area, postProcessCache, clipRectangle = false) {
      drawRect(postProcess.cover)
      if (postProcess.tint != Color.Transparent) drawRect(postProcess.tint)
    }
  }

  /** Draws the region of the sky at [offset] from [snapshot]. */
  private fun DrawScope.drawSnapshotRegion(snapshot: SkySnapshotCache.Snapshot, offset: Offset) {
    val region = snapshot.regionFor(offset, size)
    placeRegion(region) {
      drawImage(
        image = snapshot.bitmap,
        srcOffset = region.srcOffset,
        srcSize = region.srcSize,
        dstSize = region.srcSize,
      )
    }
  }

  private fun joinSky(sky: Sky) {
    sky.frameDriver.addOverlay(reblur)
    sky.onSourceChanged += followWindows
    sky.snapshots.addOverlay(captureOverlay)
    if (!sky.followsContent && backdropNeedsAcyclicSnapshot()) {
      (sky.recorder as? SkyRecorderNode)?.requestCapture()
    }
  }

  /** Unregisters from [sky], freeing its captures when this was the last overlay sampling it. */
  private fun leaveSky(sky: Sky) {
    leaveCircle(sky)
    contentEntersSky(true)
    isInOwnSky = true
    sky.redrawAfterCapture.remove(reblur)
    releaseOverlayLayers()
    sky.frameDriver.removeOverlay(reblur)
    sky.onSourceChanged -= followWindows
    watchOtherWindow(false)
    sky.snapshots.removeOverlay(captureOverlay)
    if (!sky.frameDriver.hasOverlays) sky.snapshots.clear()
  }

  private fun relayState() {
    val s = effect.currentState(this) ?: return
    // Without a callback nobody heard of this state, so one that comes later still has to.
    val callback = onStateChanged?.takeIf { it !== IgnoreState } ?: return
    if (s != lastNotifiedState) {
      lastNotifiedState = s
      effect.onStateReported(s)
      callback(s)
    }
  }

  /** Resolves the current mirageTime for this draw; called by the [Effect] when binding uniforms. */
  fun resolveTime(): Float = when (val clock = clock) {
    is MirageClock.Auto -> if (pipelineUsesTime) timeSeconds else 0f
    is MirageClock.Paused -> timeSeconds
    is MirageClock.Fixed -> clock.seconds
  }

  // Node-scoped accessors for the [Effect]: these are extension functions on the node's receiver,
  // unreachable from an Effect instance, so the node exposes them.
  fun graphicsContext(): GraphicsContext = requireGraphicsContext()

  /** Node-scoped `invalidateDraw()` for the [Effect] (an extension unreachable from a plain instance). */
  fun invalidate() {
    if (isAttached) invalidateDraw()
  }

  fun density(): Float = currentValueOf(LocalDensity).density

  /** Whether this is a design-time preview, which has no native library and draws a single frame. */
  fun isInspecting(): Boolean = currentValueOf(LocalInspectionMode)

  /** The radius the platform blurs take, resolved per draw so that a density change needs no update. */
  fun radiusPx(stage: Stage.PlatformFilter): Int = (stage.radius.value * density()).roundToInt()

  /** Backdrop-relative sample offset for this draw; Zero for a content source. Read by the legacy blur machines. */
  fun sampleOffset(): Offset {
    val sky = sky ?: return Offset.Zero
    return offsetAcrossWindows() ?: (positionInRoot - sky.sourceBounds.topLeft)
  }

  /**
   * The offset to a sky in another window, or null for one in the same window. A popup and a dialog have
   * a root of their own, so only the screen relates their positions to those of the sky.
   */
  private fun offsetAcrossWindows(): Offset? {
    if (!isInOtherWindow()) return null
    val source = sky?.sourceCoordinates ?: return null
    val own = coordinates ?: return null
    return offsetOnScreen(own.positionOnScreen(), source.positionOnScreen())
  }

  private fun isInOtherWindow(): Boolean {
    val source = sky?.sourceCoordinates?.takeIf { it.isAttached } ?: return false
    val own = coordinates?.takeIf { it.isAttached } ?: return false
    return own.findRootCoordinates() !== source.findRootCoordinates()
  }

  override fun onDetach() {
    onUnplaced()
    link?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
    link = null
    pictureKey = Any()
    sky?.let(::leaveSky)
    frameLoopJob?.cancel()
    frameLoopJob = null
    effect.detach(this)
    chain.release(requireGraphicsContext())
    postProcessCache.clear()
    glesBackdrop.release()
    // The blur is gone, and the node may return as another item of a lazy list, whose callback has heard nothing.
    lastNotifiedState = null
  }
}

/** The matrix that draws [stage] where its shader does not run, from its current uniform values. */
@OptIn(ExperimentalMirage::class)
private fun colorMatrixOf(stage: Stage.Program): ColorMatrix? {
  val shader = (stage as? Stage.ProgramFilter)?.shader ?: return null

  // The uniforms came from this shader's own factory, see [MiragePipelineBuilder].
  @Suppress("UNCHECKED_CAST")
  val matrix = shader.colorMatrix as (ShaderUniforms.() -> ColorMatrix)?
  return matrix?.invoke(stage.uniforms)
}

/**
 * The offset of an overlay at [own] to its sky at [source], both on the screen. Null while one of them is
 * unknown: a desktop window has no position before it is shown, nor while it is minimized.
 */
internal fun offsetOnScreen(own: Offset, source: Offset): Offset? =
  if (own.isSpecified && source.isSpecified) own - source else null

/** The GLES input is full resolution. A previous frame may later be shown entirely inside the sky. */
private fun DrawScope.drawExtendedSky(image: ImageBitmap, offset: Offset) {
  val area = size
  translate(-offset.x, -offset.y) {
    drawRect(ShaderBrush(ImageShader(image)), topLeft = offset, size = area)
  }
}
