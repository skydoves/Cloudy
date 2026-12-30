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
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import kotlin.math.sqrt

/**
 * Creates a motion-driven [LiquidGlassLight] whose direction tracks the device tilt, so the
 * Liquid Glass rim specular sweeps as the phone is tilted (à la iOS 26 "lights move in space").
 *
 * The light sits at the world's up: tilting the device moves the highlight toward whichever part of
 * the screen currently points up, and a flat device rests at [base].
 *
 * Pass the result to [Modifier.liquidGlass]'s `light` parameter. The returned holder has a
 * stable identity; only its value changes (throttled, smoothed), so it invalidates the draw
 * without recomposing the modifier.
 *
 * ## Behavior & fallbacks
 * - **Android API < 33**: no-op (the Liquid Glass fallback has no shader). The light stays at
 *   [base] and no sensors are registered.
 * - **No motion sensor / Desktop / Web**: no-op; light stays at [base].
 * - **Reduce Motion** (Android `ANIMATOR_DURATION_SCALE == 0`, iOS `isReduceMotionEnabled`):
 *   the light is frozen at [base] and sensors are not started; observed live so toggling the
 *   setting while on screen takes effect.
 *
 * ## Usage in lists
 * Hoist this **once** above a list and share the returned [LiquidGlassLight] across items — one
 * call registers one sensor listener. Calling it per item registers one listener per item.
 *
 * ## iOS
 * The consuming app's `Info.plist` **must** declare `NSMotionUsageDescription`, or recent iOS
 * terminates the app on the first device-motion read.
 *
 * @param enabled When false, the light is frozen at [base] and no sensors are registered.
 * @param hz Target emit rate (Hz). The value is throttled to this rate regardless of the raw
 *   sensor rate. Values below 1 are treated as 1.
 * @param base The resting light direction used when flat / disabled / unsupported. Defaults to
 *   [LiquidGlassDefaults.LIGHT_DIR].
 * @param tiltGain How strongly tilt displaces the light from [base]. Higher = more sweep.
 */
@ExperimentalLiquidGlassMotion
@Composable
public fun rememberGyroLightSource(
  enabled: Boolean = true,
  hz: Int = 30,
  base: Offset = LiquidGlassDefaults.LIGHT_DIR,
  tiltGain: Float = 1.2f,
): LiquidGlassLight {
  val dirState = remember { mutableStateOf(base) }
  // Platform actual owns sensor registration/teardown, throttling, smoothing and gating.
  rememberTiltSource(enabled = enabled, hz = hz, base = base, tiltGain = tiltGain, out = dirState)
  // Stable holder identity; only dirState.value changes per tick.
  return remember(dirState) { LiquidGlassLight(dirState) }
}

/**
 * Platform sensor binding. Writes a smoothed, throttled screen-space light direction into [out].
 * Implemented with a real provider on Android/iOS and as a no-op elsewhere.
 */
@Composable
internal expect fun rememberTiltSource(
  enabled: Boolean,
  hz: Int,
  base: Offset,
  tiltGain: Float,
  out: MutableState<Offset>,
)

// Pure math — platform-independent so it is unit-testable (commonTest) and reused by actuals.

/** Fraction of the way each sensor sample moves the smoothed value toward itself. */
internal const val TILT_SMOOTHING: Float = 0.2f

/** Smallest change worth emitting: ~0.17° on a unit vector, below the sensor noise floor. */
private const val TILT_EMIT_EPSILON = 0.003f

/**
 * Smooths a stream of projected light directions and decides which of them to emit, about [hz] times
 * per second.
 *
 * Not thread-safe: confine an instance to the thread its sensor callbacks run on.
 */
internal class TiltLightSmoother(private val base: Offset, hz: Int) {
  private val minEmitNs = 1_000_000_000L / hz.coerceAtLeast(1)
  private var smooth = base
  private var lastSent = base
  private var nextEmitNs: Long? = null

  /** Feeds one [raw] direction sampled at [nowNs]; returns the unit direction to emit, or null. */
  fun next(raw: Offset, nowNs: Long): Offset? {
    smooth = emaStep(smooth, raw, TILT_SMOOTHING)
    val dueNs = nextEmitNs
    if (dueNs != null && nowNs < dueNs) return null
    val light = normalizeOr(smooth, base)
    if ((light - lastSent).getDistance() < TILT_EMIT_EPSILON) return null
    smooth = light // snap onto the emitted unit vector so a still phone truly stops emitting
    // Counts from the due time: counting from now would drop every second sample of a sensor that keeps
    // to the requested rate but is slightly early. After a pause there is no rate to keep to.
    val keepsRate = dueNs != null && nowNs - dueNs < 2 * minEmitNs
    nextEmitNs = (if (keepsRate) dueNs else nowNs) + minEmitNs
    lastSent = light
    return light
  }
}

/**
 * Displaces the normalized [base] by ([dx], [dy]) scaled by [gain], in screen space (y-down).
 * [base] is normalized first so the sweep magnitude is consistent regardless of base length.
 */
internal fun displaceLight(dx: Float, dy: Float, base: Offset, gain: Float): Offset {
  val b = normalizeOr(base, Offset(-1f, -1f))
  return Offset(b.x + gain * dx, b.y + gain * dy)
}

/**
 * Re-expresses an in-plane device-axis vector (x right, y up in the natural orientation) in the axes
 * of the screen content, which is drawn [quarterTurns] clockwise quarter turns from the device.
 */
internal fun deviceToScreen(x: Float, y: Float, quarterTurns: Int): Offset = when (quarterTurns) {
  1 -> Offset(-y, x)
  2 -> Offset(-x, -y)
  3 -> Offset(y, -x)
  else -> Offset(x, y)
}

/** One step of a 1-pole exponential moving average toward [raw]. [alpha] in (0,1]. */
internal fun emaStep(prev: Offset, raw: Offset, alpha: Float): Offset = prev + (raw - prev) * alpha

/**
 * Projects an Android gravity reading onto a screen-space light direction (y-down).
 *
 * At rest the sensor reports the reaction to gravity, so the reading already points at the world's
 * up, where the light sits: x carries over and y only flips from y-up to y-down.
 *
 * A flat device (gx≈0, gy≈0) yields [base]; tilting displaces the light by `tiltGain` scaled
 * by the in-plane gravity components (normalized by ~g). [base] is normalized first so the
 * sweep magnitude is consistent regardless of base length.
 *
 * @param gx in-plane reading x (screen axes, after any display remap), m/s²
 * @param gy in-plane reading y, m/s²
 */
internal fun gravityToLight(gx: Float, gy: Float, base: Offset, tiltGain: Float): Offset {
  // ~9.81 m/s²; divide so a full 90° tilt maps to ~tiltGain of displacement.
  return displaceLight(dx = gx / 9.81f, dy = -gy / 9.81f, base = base, gain = tiltGain)
}

/** Returns the unit vector of [o], or [fallback] if [o] is ~zero. */
internal fun normalizeOr(o: Offset, fallback: Offset): Offset {
  val len = sqrt(o.x * o.x + o.y * o.y)
  return if (len < 1e-4f) fallback else Offset(o.x / len, o.y / len)
}

/**
 * Projects a gravity vector in **G units** (~[-1, 1], as CoreMotion reports) onto a screen-space
 * light direction (y-down). [gx] and [gy] are in screen axes, after any orientation remap.
 *
 * Unlike [gravityToLight] (m/s², divides by ~9.81), the input here is already in G and used
 * directly; reusing [gravityToLight] would make the sweep ~10x too weak. Used by the iOS provider.
 *
 * CoreMotion reports gravity itself, which points away from the light at the world's up, so both
 * axes are negated; y then flips again from y-up to y-down. A flat device (gx≈gy≈0) returns the
 * normalized [base] exactly.
 */
internal fun projectGravity(gx: Float, gy: Float, base: Offset, tiltGain: Float): Offset =
  displaceLight(dx = -gx, dy = gy, base = base, gain = tiltGain)
