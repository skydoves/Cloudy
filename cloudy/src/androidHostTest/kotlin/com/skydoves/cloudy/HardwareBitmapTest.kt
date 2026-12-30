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

import android.graphics.Bitmap
import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Image loaders return hardware bitmaps, whose configuration a new bitmap cannot have. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
internal class HardwareBitmapTest {

  @Test
  @Config(sdk = [Build.VERSION_CODES.R, Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
  fun createCompatible_ofAHardwareBitmap_isAnEmptyMutableOne() {
    val hardware = mock(Bitmap::class.java)
    `when`(hardware.width).thenReturn(30)
    `when`(hardware.height).thenReturn(20)
    `when`(hardware.config).thenReturn(Bitmap.Config.HARDWARE)

    val created = hardware.toPlatformBitmap().createCompatible().bitmap

    assertEquals(30, created.width)
    assertEquals(20, created.height)
    assertEquals(Bitmap.Config.ARGB_8888, created.config)
    assertTrue(created.isMutable)
  }
}
