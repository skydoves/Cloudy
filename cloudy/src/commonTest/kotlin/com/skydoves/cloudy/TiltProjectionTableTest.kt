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
        Offset(-0.6459447f, -0.70710677f),
        Offset(-0.7682688f, -0.70710677f),
        Offset(-0.70710677f, -0.7682688f),
        Offset(-0.70710677f, -0.5847826f),
        Offset(-0.6704095f, -0.60924745f),
        Offset(-0.095485985f, -0.70710677f),
        Offset(-1.9071069f, -1.9071069f),
        Offset(2.9626179f, 4.7974806f),
        Offset(0.6f, 0.8f),
        Offset(0.6254842f, 0.8f),
        Offset(0.5745158f, 0.8f),
        Offset(0.6f, 0.7745158f),
        Offset(0.6f, 0.8509684f),
        Offset(0.6152905f, 0.8407747f),
        Offset(0.854842f, 0.8f),
        Offset(0.100000024f, 0.3f),
        Offset(2.129052f, 3.0935779f),
        Offset(-1.0f, -1.0f),
        Offset(-0.9490316f, -1.0f),
        Offset(-1.0509684f, -1.0f),
        Offset(-1.0f, -1.0509684f),
        Offset(-1.0f, -0.8980632f),
        Offset(-0.96941894f, -0.9184506f),
        Offset(-0.49031603f, -1.0f),
        Offset(-2.0f, -2.0f),
        Offset(2.0581038f, 3.5871558f),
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
        Offset(-1.3071067f, -0.70710677f),
        Offset(-0.107106745f, -0.70710677f),
        Offset(-0.70710677f, -0.107106745f),
        Offset(-0.70710677f, -1.9071069f),
        Offset(-1.0671067f, -1.6671069f),
        Offset(-6.7071066f, -0.70710677f),
        Offset(11.064895f, 11.064895f),
        Offset(-36.707108f, -54.70711f),
        Offset(0.6f, 0.8f),
        Offset(0.35000002f, 0.8f),
        Offset(0.85f, 0.8f),
        Offset(0.6f, 1.05f),
        Offset(0.6f, 0.3f),
        Offset(0.45000002f, 0.4f),
        Offset(-1.9f, 0.8f),
        Offset(5.505f, 5.7050004f),
        Offset(-14.4f, -21.7f),
        Offset(-1.0f, -1.0f),
        Offset(-1.5f, -1.0f),
        Offset(-0.5f, -1.0f),
        Offset(-1.0f, -0.5f),
        Offset(-1.0f, -2.0f),
        Offset(-1.3f, -1.8f),
        Offset(-6.0f, -1.0f),
        Offset(8.81f, 8.81f),
        Offset(-31.0f, -46.0f),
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
