package com.skydoves.cloudy

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** Logs when a still screen draws. Blurred content in a layer of its own holds a glass over the sky around it. */
internal class StillLoopTest {
  private val main = Handler(Looper.getMainLooper())
  private val tick = mutableIntStateOf(0)
  private val unrelated = mutableIntStateOf(0)

  private fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

  @Test fun inALayer1() = round("layer 1", true)
  @Test fun inALayer2() = round("layer 2", true)
  @Test fun inALayer3() = round("layer 3", true)
  @Test fun inALayer4() = round("layer 4", true)
  @Test fun inALayer5() = round("layer 5", true)
  @Test fun inALayer6() = round("layer 6", true)
  @Test fun inALayer7() = round("layer 7", true)
  @Test fun inALayer8() = round("layer 8", true)
  @Test fun noLayer1() = round("no layer 1", false)
  @Test fun noLayer2() = round("no layer 2", false)

  private fun round(name: String, layer: Boolean) =
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      val frames = CopyOnWriteArrayList<Long>()
      val sky = Sky()
      scenario.onActivity {
        it.window.addOnFrameMetricsAvailableListener({ _, _, _ -> frames += SystemClock.elapsedRealtime() }, main)
        it.setContentView(
          ComposeView(it).apply {
            setContent {
              Box(Modifier.fillMaxSize().background(Color.Black).sky(sky)) {
                val own = if (layer) Modifier.graphicsLayer() else Modifier
                Box(Modifier.fillMaxSize().then(own).cloudy(radius = 20.dp)) {
                  val color = if (tick.intValue % 2 == 0) Color.Black else Color.White
                  Box(Modifier.fillMaxSize().background(color))
                  Box(Modifier.size(120.dp).cloudy(sky = sky, radius = 12.dp, fallback = BlurFallback.CpuBlur))
                }
              }
            }
          },
        )
      }
      fun watch(phase: String, millis: Long, busy: Boolean) {
        val done = AtomicBoolean(!busy)
        val writer = thread { while (!done.get()) { onMain { unrelated.intValue++ }; Thread.sleep(16) } }
        frames.clear()
        val version = sky.contentVersion
        val start = SystemClock.elapsedRealtime()
        Thread.sleep(millis)
        val at = frames.map { it - start }
        val perSecond = (0 until millis / 1000).map { s -> at.count { it / 1000 == s } }
        Log.i("LOOP", "$name | $phase | frames per second $perSecond | last at ${at.lastOrNull()} ms | refreshes ${sky.contentVersion - version}")
        done.set(true)
        writer.join()
      }
      Thread.sleep(1000)
      watch("start, busy", 6000, true)
      repeat(3) { onMain { tick.intValue++ }; Thread.sleep(700) }
      onMain { sky.invalidate() }
      watch("invalidate, busy", 10_000, true)
      watch("quiet", 4000, false)
    }
}
