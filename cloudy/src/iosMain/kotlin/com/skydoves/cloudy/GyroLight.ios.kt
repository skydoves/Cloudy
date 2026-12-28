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
@file:OptIn(ExperimentalForeignApi::class)

package com.skydoves.cloudy

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocal
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalWithComputedDefaultOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.uikit.LocalUIView
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreMotion.CMAttitudeReferenceFrameXArbitraryCorrectedZVertical
import platform.CoreMotion.CMMotionManager
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.UIAccessibilityReduceMotionStatusDidChangeNotification
import platform.UIKit.UIInterfaceOrientation
import platform.UIKit.UIInterfaceOrientationLandscapeLeft
import platform.UIKit.UIInterfaceOrientationLandscapeRight
import platform.UIKit.UIInterfaceOrientationPortrait
import platform.UIKit.UIInterfaceOrientationPortraitUpsideDown
import platform.UIKit.UIInterfaceOrientationUnknown
import platform.UIKit.UIView
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * iOS tilt source. Streams a smoothed, throttled screen-space light direction from CoreMotion's
 * device-motion gravity vector. No-op when disabled, when Reduce Motion is on, or when device
 * motion is unavailable (e.g. the simulator).
 *
 * The consuming app's `Info.plist` must declare `NSMotionUsageDescription`, or recent iOS
 * terminates the app on the first device-motion read.
 *
 * Gravity is remapped to the orientation of the window scene hosting this composable. That is not the
 * device orientation, which ignores rotation lock and the orientations the app allows.
 */
@Composable
internal actual fun rememberTiltSource(
  enabled: Boolean,
  hz: Int,
  base: Offset,
  tiltGain: Float,
  out: MutableState<Offset>,
) {
  // Read reduce-motion before any motion start so a reduce-motion user never starts updates (never
  // triggers the NSMotionUsageDescription prompt); keying the effect on it makes toggling reversible.
  val reduceMotion by rememberReduceMotionState()

  val hostView = LocalHostView.current

  TiltLightEffect(
    active = enabled && !reduceMotion,
    hz = hz,
    base = base,
    tiltGain = tiltGain,
    out = out,
    source = SharedMotionManager,
    interfaceOrientation = {
      hostView?.window?.windowScene?.interfaceOrientation ?: UIInterfaceOrientationUnknown
    },
    postToMain = { block -> dispatch_async(dispatch_get_main_queue()) { block() } },
  )
}

/** The [UIView] hosting the composition, or null in one without a view (e.g. an offscreen scene). */
private val LocalHostView: CompositionLocal<UIView?> = compositionLocalWithComputedDefaultOf {
  // LocalUIView has no default and throws when nothing provides it.
  try {
    LocalUIView.currentValue
  } catch (_: IllegalStateException) {
    null
  }
}

/**
 * Subscribes to [source] while [active] and writes the resulting light into [out].
 *
 * Every sample is handled inside [postToMain]: [source] calls back off the main thread, while
 * [interfaceOrientation] reads UIKit and [out] is Compose state. Reading the orientation per sample
 * also catches a half-turn, which changes neither the size nor the layout of the view.
 */
@Composable
internal fun TiltLightEffect(
  active: Boolean,
  hz: Int,
  base: Offset,
  tiltGain: Float,
  out: MutableState<Offset>,
  source: GravitySource,
  interfaceOrientation: () -> UIInterfaceOrientation,
  postToMain: (() -> Unit) -> Unit,
) {
  val currentOrientation by rememberUpdatedState(interfaceOrientation)
  // Not a key below: a restarted effect starts over from base, so the light would jump there.
  val currentTiltGain by rememberUpdatedState(tiltGain)
  // Outlives the effect, so a re-keyed effect still has a value while the orientation is unknown.
  val quarterTurns = remember { mutableIntStateOf(0) }

  DisposableEffect(active, hz, base, source) {
    // A resting device may never emit, so the base has to be written here rather than by a callback.
    out.value = base
    if (!active || !source.available) return@DisposableEffect onDispose { }

    // Confined to main, like the blocks it guards: release() cannot recall a block already queued.
    var disposed = false

    val smoother = TiltLightSmoother(base, hz)

    val token = source.acquire(intervalSec = 1.0 / hz.coerceAtLeast(1)) { gx, gy ->
      val now = (NSProcessInfo.processInfo.systemUptime * 1e9).toLong()
      postToMain {
        if (disposed) return@postToMain
        quarterTurnsOf(currentOrientation())?.let { quarterTurns.intValue = it }
        val (sx, sy) = deviceToScreen(gx, gy, quarterTurns.intValue)
        smoother.next(projectGravity(sx, sy, base, currentTiltGain), now)?.let { out.value = it }
      }
    }

    onDispose {
      disposed = true
      source.release(token)
      out.value = base
    }
  }
}

/**
 * Clockwise quarter turns from the device to its content, or null when [orientation] is unknown.
 * Landscape right has the device's top edge at the screen's left.
 */
private fun quarterTurnsOf(orientation: UIInterfaceOrientation): Int? = when (orientation) {
  UIInterfaceOrientationPortrait -> 0
  UIInterfaceOrientationLandscapeRight -> 1
  UIInterfaceOrientationPortraitUpsideDown -> 2
  UIInterfaceOrientationLandscapeLeft -> 3
  else -> null
}

/**
 * Live [Reduce Motion][UIAccessibilityIsReduceMotionEnabled] state. Seeds from the current value and
 * updates via a [UIAccessibilityReduceMotionStatusDidChangeNotification] observer registered for the
 * whole composition (main queue). Mirrors Android's `rememberReduceMotionState`, so toggling the
 * setting while on screen takes effect in both directions.
 */
@Composable
private fun rememberReduceMotionState(): State<Boolean> {
  val state = remember { mutableStateOf(UIAccessibilityIsReduceMotionEnabled()) }
  DisposableEffect(Unit) {
    val observer = NSNotificationCenter.defaultCenter.addObserverForName(
      name = UIAccessibilityReduceMotionStatusDidChangeNotification,
      `object` = null,
      queue = NSOperationQueue.mainQueue,
    ) { _ ->
      state.value = UIAccessibilityIsReduceMotionEnabled()
    }
    onDispose { NSNotificationCenter.defaultCenter.removeObserver(observer) }
  }
  return state
}

/** In-plane device gravity in G units, delivered to token-keyed subscribers off the main thread. */
internal interface GravitySource {
  /** False when the device cannot report motion (e.g. the simulator). */
  val available: Boolean

  /** Starts delivering gravity to [onGravity] and returns the token that [release] takes. */
  fun acquire(intervalSec: Double, onGravity: (gx: Float, gy: Float) -> Unit): Any

  /** Stops delivery for [token]. A callback already running or queued may still arrive. */
  fun release(token: Any)
}

/**
 * App-wide single [CMMotionManager] with ref-counted, token-keyed subscribers. Only this object
 * calls start/stopDeviceMotionUpdates: updates start on the 0→1 subscriber transition and stop on
 * N→0, so no screen can stop another's stream. All subscriber-map mutation and the start/stop
 * happen on the shared serial [queue], so no lock is needed.
 */
private object SharedMotionManager : GravitySource {
  // Lazy so a light that never becomes active does not create the manager.
  private val manager by lazy { CMMotionManager() }
  private val queue = NSOperationQueue().apply { maxConcurrentOperationCount = 1 }
  private val subscribers = mutableMapOf<Any, (Float, Float) -> Unit>()

  override val available: Boolean get() = manager.deviceMotionAvailable

  override fun acquire(intervalSec: Double, onGravity: (gx: Float, gy: Float) -> Unit): Any {
    val token = Any()
    queue.addOperationWithBlock {
      // Fastest requested interval wins; each subscriber still throttles its own emit.
      val current = manager.deviceMotionUpdateInterval
      if (current <= 0.0 || intervalSec < current) {
        manager.deviceMotionUpdateInterval = intervalSec
      }
      val wasEmpty = subscribers.isEmpty()
      subscribers[token] = onGravity
      if (wasEmpty) {
        manager.startDeviceMotionUpdatesUsingReferenceFrame(
          CMAttitudeReferenceFrameXArbitraryCorrectedZVertical,
          queue,
        ) { motion, _ ->
          motion ?: return@startDeviceMotionUpdatesUsingReferenceFrame
          motion.gravity().useContents {
            val gx = x.toFloat()
            val gy = y.toFloat()
            subscribers.values.forEach { it(gx, gy) }
          }
        }
      }
    }
    return token
  }

  override fun release(token: Any) {
    queue.addOperationWithBlock {
      subscribers.remove(token)
      if (subscribers.isEmpty()) {
        manager.stopDeviceMotionUpdates()
      }
    }
  }
}
