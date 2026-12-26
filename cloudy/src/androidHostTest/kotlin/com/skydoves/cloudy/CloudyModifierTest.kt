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

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.internal.BlurTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Argument handling and the per-API blur path of the Android `Modifier.cloudy`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
internal class CloudyModifierTest {

  @Test
  fun `negative radius is rejected`() = assertCloudyRejectsNegativeRadius()

  @Test
  fun `zero radius is accepted`() = assertCloudyAcceptsZeroRadius()

  @Test
  fun `disabled returns the receiver`() = assertDisabledCloudyReturnsReceiver()

  @Test
  fun `blur tier prefers the GPU and uses the scrim only with the scrim fallback`() {
    assertEquals(BlurTier.Gpu, BlurTier.resolve(isApi31Plus = true, fallback = BlurFallback.Blur))
    assertEquals(BlurTier.Gpu, BlurTier.resolve(isApi31Plus = true, fallback = BlurFallback.Scrim))
    assertEquals(BlurTier.Cpu, BlurTier.resolve(isApi31Plus = false, fallback = BlurFallback.Blur))
    assertEquals(
      BlurTier.Scrim,
      BlurTier.resolve(isApi31Plus = false, fallback = BlurFallback.Scrim),
    )
  }

  @Test
  @Config(sdk = [Build.VERSION_CODES.S])
  fun `foreground blur on API 31 reports Applied`() {
    val states = mutableListOf<CloudyState>()
    render {
      Box(
        Modifier
          .size(80.dp)
          .cloudy(radius = 10.dp, onStateChanged = states::add)
          .background(Color.White),
      )
    }
    assertEquals(listOf<CloudyState>(CloudyState.Success.Applied), states)
  }

  @Test
  @Config(sdk = [Build.VERSION_CODES.S])
  fun `backdrop blur on API 31 reports Applied`() {
    assertEquals(CloudyState.Success.Applied, renderBackdrop().last())
  }

  @Test
  @Config(sdk = [Build.VERSION_CODES.R])
  fun `backdrop blur on API 30 without CPU blur reports Scrim`() {
    assertEquals(CloudyState.Success.Scrim, renderBackdrop().last())
  }

  @Test
  fun `only a new fallback or tint replaces the backdrop effect`() {
    val sky = Sky()
    val before = Modifier.cloudy(sky, 4.dp, fallback = BlurFallback.Blur)

    val radius = Modifier.cloudy(sky, 8.dp, fallback = BlurFallback.Blur)
    effectsAcrossUpdate(before, radius).let { (old, new) -> assertSame(old, new) }

    val fallback = Modifier.cloudy(sky, 4.dp, fallback = BlurFallback.Scrim)
    effectsAcrossUpdate(before, fallback).let { (old, new) -> assertNotSame(old, new) }

    val tint = Modifier.cloudy(sky, 4.dp, tint = Color.Red, fallback = BlurFallback.Blur)
    effectsAcrossUpdate(before, tint).let { (old, new) -> assertNotSame(old, new) }
  }

  @Test
  fun `a pipeline that replaces a blur brings its own effect`() {
    val (old, new) = effectsAcrossUpdate(
      Modifier.cloudy(4.dp),
      Modifier.mirage { filter(MirageShaders.Duotone) },
    )
    assertNotSame(old, new)
  }

  @Test
  @Config(sdk = [Build.VERSION_CODES.R])
  fun `a preview on API 30 draws the content without the native blur`() {
    val states = mutableListOf<CloudyState>()
    render {
      CompositionLocalProvider(LocalInspectionMode provides true) {
        Box(Modifier.size(80.dp).cloudy(onStateChanged = states::add).background(Color.White))
      }
    }
    assertEquals(listOf<CloudyState>(CloudyState.Nothing), states)
  }

  private fun renderBackdrop(): List<CloudyState> {
    val sky = Sky()
    val states = mutableListOf<CloudyState>()
    render {
      Box(Modifier.size(100.dp).sky(sky).background(Color.White)) {
        Box(
          Modifier
            .size(50.dp)
            .cloudy(
              sky = sky,
              radius = 10.dp,
              fallback = BlurFallback.Scrim,
              onStateChanged = states::add,
            ),
        )
      }
    }
    return states
  }
}
