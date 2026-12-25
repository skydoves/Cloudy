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

import androidx.compose.ui.geometry.Offset
import kotlin.test.Test
import kotlin.test.assertEquals

/** Pins the exact output of each tilt projection, including where their axes and units differ. */
internal class TiltProjectionTableTest {

  private val inputs = listOf(
    0f to 0f,
    0.5f to 0f,
    -0.5f to 0f,
    0f to 0.5f,
    0f to -1f,
    0.3f to -0.8f,
    5f to 0f,
    -9.81f to 9.81f,
    30f to -45f,
  )

  private val bases = listOf(
    Offset(-1f, -1f) to 1.2f,
    Offset(3f, 4f) to 0.5f,
    Offset(0f, 0f) to 1f,
  )

  private fun table(project: (Float, Float, Offset, Float) -> Offset): List<Offset> =
    bases.flatMap { (base, gain) -> inputs.map { (a, b) -> project(a, b, base, gain) } }

  private fun assertTable(expected: List<Offset>, actual: List<Offset>, tolerance: Float) {
    assertEquals(expected.size, actual.size)
    expected.zip(actual).forEachIndexed { i, (e, a) ->
      assertEquals(e.x, a.x, tolerance, "row $i x")
      assertEquals(e.y, a.y, tolerance, "row $i y")
    }
  }

  @Test
  fun gravityInMetersPerSecondSquared() {
    assertTable(
      listOf(
        Offset(-0.70710677f, -0.70710677f),
        Offset(-0.7682688f, -0.70710677f),
        Offset(-0.6459447f, -0.70710677f),
        Offset(-0.70710677f, -0.7682688f),
        Offset(-0.70710677f, -0.5847826f),
        Offset(-0.74380404f, -0.60924745f),
        Offset(-1.3187275f, -0.70710677f),
        Offset(0.49289328f, -1.9071069f),
        Offset(-4.3768315f, 4.7974806f),
        Offset(0.6f, 0.8f),
        Offset(0.5745158f, 0.8f),
        Offset(0.6254842f, 0.8f),
        Offset(0.6f, 0.7745158f),
        Offset(0.6f, 0.8509684f),
        Offset(0.5847095f, 0.8407747f),
        Offset(0.34515804f, 0.8f),
        Offset(1.1f, 0.3f),
        Offset(-0.9290519f, 3.0935779f),
        Offset(-1.0f, -1.0f),
        Offset(-1.0509684f, -1.0f),
        Offset(-0.9490316f, -1.0f),
        Offset(-1.0f, -1.0509684f),
        Offset(-1.0f, -0.8980632f),
        Offset(-1.030581f, -0.9184506f),
        Offset(-1.509684f, -1.0f),
        Offset(0.0f, -2.0f),
        Offset(-4.0581036f, 3.5871558f),
      ),
      table(::gravityToLight),
      0f,
    )
  }

  @Test
  fun gravityInGUnits() {
    assertTable(
      listOf(
        Offset(-0.70710677f, -0.70710677f),
        Offset(-0.107106745f, -0.70710677f),
        Offset(-1.3071067f, -0.70710677f),
        Offset(-0.70710677f, -1.3071067f),
        Offset(-0.70710677f, 0.49289328f),
        Offset(-0.34710675f, 0.25289327f),
        Offset(5.2928934f, -0.70710677f),
        Offset(-12.479108f, -12.479108f),
        Offset(35.292892f, 53.292896f),
        Offset(0.6f, 0.8f),
        Offset(0.85f, 0.8f),
        Offset(0.35000002f, 0.8f),
        Offset(0.6f, 0.55f),
        Offset(0.6f, 1.3f),
        Offset(0.75f, 1.2f),
        Offset(3.1f, 0.8f),
        Offset(-4.3050003f, -4.105f),
        Offset(15.6f, 23.3f),
        Offset(-1.0f, -1.0f),
        Offset(-0.5f, -1.0f),
        Offset(-1.5f, -1.0f),
        Offset(-1.0f, -1.5f),
        Offset(-1.0f, 0.0f),
        Offset(-0.7f, -0.19999999f),
        Offset(4.0f, -1.0f),
        Offset(-10.81f, -10.81f),
        Offset(29.0f, 44.0f),
      ),
      table(::projectGravityPortrait),
      0f,
    )
  }

  @Test
  fun rotationInDegrees() {
    // sin() may differ in the last bit between the JVM and native libm.
    assertTable(
      listOf(
        Offset(-0.70710677f, -0.70710677f),
        Offset(-0.70710677f, -0.7175786f),
        Offset(-0.70710677f, -0.69663495f),
        Offset(-0.69663495f, -0.70710677f),
        Offset(-0.72804964f, -0.70710677f),
        Offset(-0.7238614f, -0.71338993f),
        Offset(-0.70710677f, -0.81169367f),
        Offset(-0.50264895f, -0.50264895f),
        Offset(-1.555635f, -1.3071067f),
        Offset(0.6f, 0.8f),
        Offset(0.6f, 0.7956368f),
        Offset(0.6f, 0.80436325f),
        Offset(0.60436326f, 0.8f),
        Offset(0.59127384f, 0.8f),
        Offset(0.59301895f, 0.79738206f),
        Offset(0.6f, 0.75642216f),
        Offset(0.6851908f, 0.8851907f),
        Offset(0.24644664f, 0.55f),
        Offset(-1.0f, -1.0f),
        Offset(-1.0f, -1.0087265f),
        Offset(-1.0f, -0.99127346f),
        Offset(-0.99127346f, -1.0f),
        Offset(-1.0174524f, -1.0f),
        Offset(-1.0139621f, -1.0052359f),
        Offset(-1.0f, -1.0871557f),
        Offset(-0.8296185f, -0.8296185f),
        Offset(-1.7071068f, -1.5f),
      ),
      table(::transformToLight),
      1e-6f,
    )
  }
}
