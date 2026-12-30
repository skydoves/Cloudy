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

package com.skydoves.cloudy

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageProgramCache
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal class MirageFactorySwitchTest {
  private class Kernel(input: FloatArray) : ShaderUniforms() {
    val weights by uniform(input)
    val scratch = input.copyOf()
  }

  private val input = floatArrayOf(0f, 0f)

  private fun shader(snapshot: Boolean, overlay: Boolean): MirageShader<Kernel> {
    val make = if (snapshot) snapshotUniforms(input, ::Kernel) else ({ Kernel(input) })
    val color = "half4(weights[0],0,0,1)"
    return if (overlay) {
      MirageShader.generate("switch", make, "half4 main(float2 p){return $color;}")
    } else {
      MirageShader.imageFilter(
        "switch",
        make,
        "half4 main(float2 p){return $color*content.eval(p).a;}",
      )
    }
  }

  private fun modifier(shader: MirageShader<Kernel>, block: Kernel.() -> Unit) = Modifier.mirage {
    when (shader) {
      is FilterShader -> filter(shader, block)
      is GeneratorShader -> overlay(shader, uniforms = block)
    }
  }

  @Test fun equalityAndState() {
    val block: Kernel.() -> Unit = { weights(scratch) }
    for (overlay in listOf(false, true)) {
      for (from in listOf(false, true)) {
        for (to in listOf(false, true)) {
          val old = shader(from, overlay)
          val next = shader(to, overlay)
          val a = modifier(old, block)
          val b = modifier(next, block)
          assertTrue(old.runsSameProgram(next))
          assertSame(
            checkNotNull(MirageProgramCache.obtain(old, Dialect.Sksl)).backend,
            checkNotNull(MirageProgramCache.obtain(next, Dialect.Sksl)).backend,
          )
          if (from == to) {
            assertEquals(old.hashCode(), next.hashCode())
            assertEquals(a.hashCode(), b.hashCode())
          }
          assertEquals(from == to, old == next)
          assertEquals(from == to, next == old)
          assertEquals(from == to, a == b)
          assertEquals(from == to, b == a)
          assertEquals(if (from == to) 1 else 2, setOf(old, next).size)
          assertEquals(if (from == to) 1 else 2, setOf(a, b).size)
          val state = mutableStateOf(old)
          state.value = next
          assertSame(if (from == to) old else next, state.value)
        }
      }
    }
  }

  @Test fun filterSwitch() = verify(false)

  @Test fun overlaySwitch() = verify(true)

  private fun verify(overlay: Boolean) = onSwingThread {
    for (from in listOf(false, true)) {
      for (to in listOf(false, true)) {
        var switched by mutableStateOf(false)
        val seen = mutableSetOf<Kernel>()
        val block: Kernel.() -> Unit = {
          val epoch = if (switched) 2f else 1f
          if (scratch[1] != epoch) {
            scratch[0] = if (seen.isEmpty()) 1f else 0f
            scratch[1] = epoch
          }
          seen.add(this)
          weights(scratch)
        }
        val a = modifier(shader(from, overlay), block)
        val b = modifier(shader(to, overlay), block)
        ImageComposeScene(32, 16, Density(1f)) {
          val selected = if (switched) b else a
          Row { repeat(2) { Box(Modifier.size(16.dp).then(selected).background(Color.White)) } }
        }.use { scene ->
          fun checkFrame(time: Long, snapshot: Boolean) {
            val reds = scene.render(time).use { image ->
              Bitmap.makeFromImage(image).use { bitmap ->
                listOf(8, 24).map { (bitmap.getColor(it, 8) ushr 16) and 255 }
              }
            }
            assertEquals(listOf(255, if (snapshot) 0 else 255), reds, "$from -> $to at $time")
            assertEquals(if (snapshot) 2 else 1, seen.size)
          }
          checkFrame(0L, from)
          val original = seen.toSet()
          seen.clear()
          switched = true
          Snapshot.sendApplyNotifications()
          checkFrame(16000000L, to)
          checkFrame(32000000L, to)
          assertEquals(from == to, original == seen)
        }
      }
    }
  }
}
