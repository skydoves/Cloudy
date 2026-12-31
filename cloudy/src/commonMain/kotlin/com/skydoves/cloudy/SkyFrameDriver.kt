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

import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/**
 * Keeps a [Sky]'s captured backdrop and its [Modifier.cloudy] overlays refreshing while content
 * behind the glass moves (scroll, animation), then parks so the app idles at zero frames.
 *
 * A `Modifier.sky` recorder re-records the backdrop only when its own `draw()` runs, and an overlay
 * re-blurs only when its draw runs. A scroll or a cross-fade of the recorded subtree repaints the
 * subtree but does NOT re-invoke the recorder's or overlays' `draw()`, so the captured backdrop and
 * the composited blur would freeze while sharp content moves behind the glass. The recorder forwards
 * scroll/fling deltas (via a nested-scroll connection) to [onScrollActivity], and the app forwards
 * discrete content changes to [requestRefresh]; both arm a short refresh window during which the
 * driver re-invalidates the recorder (re-capture) and the overlays (re-blur) each frame.
 *
 * The window is measured in TIME, not frame count, so it covers a fixed-duration animation
 * identically at 60Hz and 120Hz (a frame count would halve the wall-clock tail on a 120Hz display).
 *
 * Idle stays at zero frames: the window is re-armed ONLY by real activity ([onScrollActivity] /
 * [requestRefresh]), never by the loop's own invalidations, so it always elapses and the loop exits.
 * [withFrameNanos] does post a Choreographer frame to resume the loop, but once the window has
 * elapsed the loop stops calling it, so nothing keeps the window producing frames.
 */
internal class SkyFrameDriver(
  private val timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
) {

  private val overlays = mutableListOf<() -> Unit>()

  private var recorderScope: CoroutineScope? = null
  private var recorderInvalidate: (() -> Unit)? = null
  private var pumpJob: Job? = null

  // Frame time in nanos until which the loop should keep refreshing. Re-armed by activity.
  private var refreshUntilNanos: Long = 0L

  // When the last window that was asked for ends. The loop runs in the scope of the recorder and needs an
  // overlay, so a new recorder or a new first overlay starts it again for what is left until then. That
  // can be less than an animation needs that starts late, after a slow first frame.
  private var requestedUntil: ComparableTimeMark? = null

  private companion object {
    // Tail kept refreshing after the last activity, so the settled post-fling/post-animation frame
    // is captured. Small, so the app idles within ~tens of ms of the motion stopping.
    const val SETTLE_TAIL_MS = 80L
  }

  /** Registers the `Modifier.sky` recorder: [scope] hosts the loop, [invalidate] forces a capture. */
  fun attachRecorder(scope: CoroutineScope, invalidate: () -> Unit) {
    // The new recorder may come before the old one leaves, and the loop would end with the old scope.
    if (recorderScope !== scope) stopLoop()
    recorderScope = scope
    recorderInvalidate = invalidate
    resumeWindow()
  }

  fun detachRecorder(scope: CoroutineScope) {
    if (recorderScope === scope) {
      stopLoop()
      recorderScope = null
      recorderInvalidate = null
    }
  }

  val hasOverlays: Boolean get() = overlays.isNotEmpty()

  /** Redraws every overlay once, e.g. when an asynchronous capture lands. */
  fun invalidateOverlays() {
    for (i in overlays.indices) overlays[i]()
  }

  /** Registers an overlay's re-blur invalidator. */
  fun addOverlay(invalidate: () -> Unit) {
    if (overlays.any { it === invalidate }) return
    overlays += invalidate
    resumeWindow()
  }

  fun removeOverlay(invalidate: () -> Unit) {
    overlays.removeAll { it === invalidate }
    if (overlays.isEmpty()) stopLoop()
  }

  private fun stopLoop() {
    pumpJob?.cancel()
    pumpJob = null
    pendingExtensionMs = 0L
    refreshUntilNanos = 0L
  }

  private fun resumeWindow() {
    val leftMs = requestedUntil?.let { -it.elapsedNow().inWholeMilliseconds } ?: return
    if (leftMs > 0L) startLoop(leftMs)
  }

  /**
   * Reports scroll/fling activity behind the glass (forwarded from the recorder's nested-scroll
   * connection). Re-arms the settle tail and starts the loop if it had parked.
   */
  fun onScrollActivity() {
    extendWindow(SETTLE_TAIL_MS)
  }

  /**
   * Requests a refresh window of at least [durationMs] (default the settle tail). The app passes the
   * duration of a discrete content change — e.g. a cross-fade between tabs — so the blur tracks the
   * whole animation instead of freezing partway once a short tail elapses ([Sky.invalidate]).
   */
  fun requestRefresh(durationMs: Long = SETTLE_TAIL_MS) {
    extendWindow(durationMs)
  }

  private fun extendWindow(durationMs: Long) {
    val until = timeSource.markNow() + durationMs.milliseconds
    requestedUntil = requestedUntil?.let { maxOf(it, until) } ?: until
    startLoop(durationMs)
  }

  // Refreshes for at least [durationMs] from the next frame on, as an animation that starts now does. The
  // loop adds it to its own frame time.
  private fun startLoop(durationMs: Long) {
    if (recorderScope == null || overlays.isEmpty()) return
    pendingExtensionMs = maxOf(pendingExtensionMs, durationMs)
    ensurePump()
  }

  // Set by startLoop, folded into refreshUntilNanos by the loop on its next frame (the only place
  // frame-time "now" is known). Cleared once applied.
  private var pendingExtensionMs: Long = 0L

  private fun ensurePump() {
    if (pumpJob?.isActive == true) return
    if (overlays.isEmpty()) return
    val scope = recorderScope ?: return
    lateinit var job: Job
    job = scope.launch {
      try {
        var keepGoing = true
        // A frame ends the loop before this coroutine resumes. An overlay drawn in between still sees
        // an active pump, so its request is only pending here.
        while (isActive && (keepGoing || pendingExtensionMs > 0L)) {
          // withFrameNanos parks until the next window frame and hands back its frame time. It is the
          // only clock the loop trusts: deadline math and the exit test both use this `now`.
          keepGoing = withFrameNanos { now ->
            if (pendingExtensionMs > 0L) {
              val extension = pendingExtensionMs.milliseconds.inWholeNanoseconds
              val deadline = if (now > Long.MAX_VALUE - extension) {
                Long.MAX_VALUE
              } else {
                now + extension
              }
              refreshUntilNanos = maxOf(refreshUntilNanos, deadline)
              pendingExtensionMs = 0L
            }
            val active = now < refreshUntilNanos
            // A silent change may have landed between the last frame and the deadline.
            // Capture on this final callback without waiting for another frame.
            if (refreshUntilNanos != 0L) {
              if (!active) refreshUntilNanos = 0L
              recorderInvalidate?.invoke()
              invalidateOverlays()
            }
            // Stay in the loop while still inside the window; the work above schedules the next frame.
            active
          }
        }
      } finally {
        // Clear only if we are still the current pump: a cancelled job's finally runs asynchronously,
        // after a newer pump may already have been launched and stored, so a blind null would drop it.
        if (pumpJob === job) pumpJob = null
      }
    }
    pumpJob = job
  }
}
