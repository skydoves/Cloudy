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

import android.content.Context
import android.database.ContentObserver
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.provider.Settings
import android.view.Display
import android.view.Surface
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Android tilt source. Streams a smoothed, throttled screen-space light direction from the
 * device's motion sensors. Hard no-op below API 33 (the Liquid Glass fallback has no shader),
 * when disabled, in inspection/preview, when Reduce Motion is on, or when no sensor exists.
 */
@Composable
internal actual fun rememberTiltSource(
  enabled: Boolean,
  hz: Int,
  base: Offset,
  tiltGain: Float,
  out: MutableState<Offset>,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  // Hard no-op: below API 33 there is no RuntimeShader to consume lightDir, and preview stays static.
  if (!enabled ||
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
    LocalInspectionMode.current
  ) {
    SideEffect { out.value = base }
    return
  }

  // Live Reduce Motion state, backed by a ContentObserver on ANIMATOR_DURATION_SCALE.
  val reduceMotion by rememberReduceMotionState(context)

  // Remembered outside the lifecycle effect (not re-created per register/unregister) so the owned
  // HandlerThread is created and torn down exactly once and does not leak.
  val provider = remember(base, tiltGain, hz) {
    val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    val mainHandler = Handler(Looper.getMainLooper())
    TiltLightProvider(
      registrar = RealSensorRegistrar(sensorManager, hz),
      rotationSource = RealDisplayRotationSource(context, mainHandler),
      base = base,
      tiltGain = tiltGain,
      hz = hz,
      mainHandler = mainHandler,
      onLight = { out.value = it },
    )
  }

  // Registration lifetime: start while STARTED (unless reduce-motion), stop on ON_STOP/dispose.
  DisposableEffect(provider, lifecycleOwner, reduceMotion) {
    // A resting or missing sensor never emits, so a changed base has to be written here.
    out.value = base
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START ->
          if (!reduceMotion) {
            provider.start()
          } else {
            provider.stop()
            out.value = base
          }

        Lifecycle.Event.ON_STOP -> provider.stop()

        else -> Unit
      }
    }
    // If already STARTED when this effect (re)runs, reflect the current state immediately.
    if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
      if (!reduceMotion) {
        provider.start()
      } else {
        provider.stop()
        out.value = base
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      provider.stop()
      out.value = base
    }
  }

  // Tear down the HandlerThread when the provider leaves composition or is re-keyed; without
  // shutdown()'s quitSafely() the thread leaks.
  DisposableEffect(provider) {
    onDispose { provider.shutdown() }
  }
}

/** Live [Reduce Motion][isReduceMotionEnabled] state, observed via a [ContentObserver]. */
@Composable
private fun rememberReduceMotionState(context: Context): MutableState<Boolean> {
  val state = remember { mutableStateOf(isReduceMotionEnabled(context)) }
  DisposableEffect(context) {
    val resolver = context.contentResolver
    val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
    val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
      override fun onChange(selfChange: Boolean) {
        state.value = isReduceMotionEnabled(context)
      }
    }
    resolver.registerContentObserver(uri, false, observer)
    onDispose { resolver.unregisterContentObserver(observer) }
  }
  return state
}

/**
 * Reduce Motion proxy: [Settings.Global.ANIMATOR_DURATION_SCALE] == 0 means the user disabled
 * animations. There is no public reduce-motion boolean below API 33, so this is the correct
 * cross-version signal (the setting exists since API 17, safe at minSdk 23).
 */
private fun isReduceMotionEnabled(context: Context): Boolean = Settings.Global.getFloat(
  context.contentResolver,
  Settings.Global.ANIMATOR_DURATION_SCALE,
  1f,
) == 0f

/**
 * Register/unregister seam for the tilt sensor. Owns the sensor selection, the background
 * [HandlerThread] the listener runs on, and thread teardown. Extracted behind an interface so a
 * fake can drive the provider's lifecycle in unit tests without a real [SensorManager].
 */
internal interface SensorRegistrar {
  /** True when a usable motion sensor exists. When false the provider stays frozen at base. */
  val hasSensor: Boolean

  /** Registers [listener] to receive events on the sensor thread. No-op when [hasSensor] is false. */
  fun register(listener: SensorEventListener)

  /** Unregisters [listener]. Idempotent. */
  fun unregister(listener: SensorEventListener)

  /** Tears down the sensor thread (safe drain). Called once from [TiltLightProvider.shutdown]. */
  fun quit()
}

/** Production [SensorRegistrar] over a real [SensorManager] + a dedicated [HandlerThread]. */
private class RealSensorRegistrar(private val sensorManager: SensorManager, hz: Int) :
  SensorRegistrar {
  // Sensor rate hint (not honored exactly; we re-throttle).
  private val periodUs = 1_000_000 / hz.coerceAtLeast(1)

  // Pick ONE sensor for the whole lifetime so there is no scale jump from runtime switching.
  private val sensor: Sensor? =
    sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
      ?: sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
      ?: sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
      ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

  private val thread = HandlerThread("cloudy-tilt").apply { start() }
  private val sensorHandler = Handler(thread.looper)

  override val hasSensor: Boolean get() = sensor != null

  override fun register(listener: SensorEventListener) {
    val s = sensor ?: return
    sensorManager.registerListener(listener, s, periodUs, sensorHandler)
  }

  override fun unregister(listener: SensorEventListener) {
    sensorManager.unregisterListener(listener)
  }

  override fun quit() {
    thread.quitSafely()
  }
}

/** Rotation of the display showing the light, as `Surface.ROTATION_*`. Confined to the main thread. */
internal interface DisplayRotationSource {
  val current: Int

  /** Calls [onChange] whenever the rotation may have changed, until [stop]. */
  fun start(onChange: () -> Unit)

  fun stop()
}

/**
 * Production [DisplayRotationSource] over [DisplayManager]. A display listener also reports rotations
 * that never reach the activity: a half-turn changes no configuration, so it triggers neither a
 * recreation nor `onConfigurationChanged`.
 */
internal class RealDisplayRotationSource(context: Context, private val mainHandler: Handler) :
  DisplayRotationSource,
  DisplayManager.DisplayListener {
  private val displayManager =
    context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
  private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
  private var onChange: (() -> Unit)? = null

  @Suppress("DEPRECATION") // context.display is API 30+; defaultDisplay works at minSdk 23
  private val display: Display get() = windowManager.defaultDisplay

  override val current: Int get() = display.rotation

  override fun start(onChange: () -> Unit) {
    this.onChange = onChange
    displayManager.registerDisplayListener(this, mainHandler)
  }

  override fun stop() {
    displayManager.unregisterDisplayListener(this)
    onChange = null
  }

  override fun onDisplayChanged(displayId: Int) {
    if (displayId == display.displayId) onChange?.invoke()
  }

  override fun onDisplayAdded(displayId: Int) = Unit

  override fun onDisplayRemoved(displayId: Int) = Unit
}

/**
 * Reads one motion sensor and emits a smoothed, throttled, gated screen-space light direction.
 *
 * Threading contract:
 * - [start]/[stop]/[shutdown] are called on the MAIN thread (lifecycle + content-observer).
 * - [onSensorChanged] runs on a dedicated background [HandlerThread] (owned by the [registrar]); the
 *   math fields below are confined to it. The only cross-thread hop is the [mainHandler] post of the
 *   emitted value.
 */
internal class TiltLightProvider(
  private val registrar: SensorRegistrar,
  private val rotationSource: DisplayRotationSource,
  private val base: Offset,
  private val tiltGain: Float,
  hz: Int,
  private val mainHandler: Handler,
  private val onLight: (Offset) -> Unit,
) : SensorEventListener {

  // Confined to the main thread.
  private var started = false

  // Display rotation cached on the main thread (Display access is a main-thread contract); read on
  // the sensor thread as a plain @Volatile int. Refreshed in start() and on every display change.
  @Volatile
  private var displayRotation = Surface.ROTATION_0

  // Confined to the sensor HandlerThread (touched only in onSensorChanged).
  private val smoother = TiltLightSmoother(base, hz)
  private val rotM = FloatArray(9)
  private val gFilt = FloatArray(3)

  @Volatile
  private var alive = true

  // Guards against a post queued before stop() running after it and overwriting the frozen base.
  // @Volatile: written on main (start/stop), read on the sensor thread and main.
  @Volatile
  private var generation = 0

  fun start() {
    if (!registrar.hasSensor) return // no sensor → stay frozen at base
    if (started) return
    started = true
    generation++ // invalidate any in-flight post from a prior registration
    rotationSource.start { displayRotation = rotationSource.current }
    displayRotation = rotationSource.current
    registrar.register(this)
  }

  fun stop() {
    if (!started) return
    started = false
    generation++ // invalidate any in-flight mainHandler posts (stale emissions)
    registrar.unregister(this)
    rotationSource.stop()
  }

  fun shutdown() {
    if (!alive) return // idempotent: quit the sensor thread exactly once
    stop()
    alive = false
    registrar.quit()
  }

  override fun onSensorChanged(event: SensorEvent) {
    if (!alive) return
    val raw: Offset = when (event.sensor.type) {
      Sensor.TYPE_GRAVITY -> {
        val (gx, gy) = remapGravityToScreen(event.values[0], event.values[1])
        gravityToLight(gx, gy, base, tiltGain)
      }

      Sensor.TYPE_GAME_ROTATION_VECTOR,
      Sensor.TYPE_ROTATION_VECTOR,
      -> {
        // The 3rd row of the device→world matrix is the world's up in device axes, which is also
        // where TYPE_GRAVITY points at rest.
        SensorManager.getRotationMatrixFromVector(rotM, event.values)
        val (gx, gy) = remapGravityToScreen(rotM[6] * 9.81f, rotM[7] * 9.81f)
        gravityToLight(gx, gy, base, tiltGain)
      }

      Sensor.TYPE_ACCELEROMETER -> {
        // Low-pass to extract gravity from raw acceleration.
        gFilt[0] += TILT_SMOOTHING * (event.values[0] - gFilt[0])
        gFilt[1] += TILT_SMOOTHING * (event.values[1] - gFilt[1])
        val (gx, gy) = remapGravityToScreen(gFilt[0], gFilt[1])
        gravityToLight(gx, gy, base, tiltGain)
      }

      else -> return
    }

    val light = smoother.next(raw, System.nanoTime()) ?: return
    val g = generation // the post drops itself if start()/stop() bumped it before it ran
    mainHandler.post { if (alive && started && g == generation) onLight(light) }
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

  /**
   * Rotates in-plane gravity (device axes) into screen-space, accounting for display rotation.
   * Reads the [displayRotation] cached on the main thread (never touches Display from this sensor
   * thread).
   */
  private fun remapGravityToScreen(gx: Float, gy: Float): Offset =
    deviceToScreen(gx, gy, quarterTurns = displayRotation) // Surface.ROTATION_* count quarter turns
}
