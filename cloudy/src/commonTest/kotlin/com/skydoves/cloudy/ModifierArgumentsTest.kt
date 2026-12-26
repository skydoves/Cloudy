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

import io.kotest.core.spec.style.FunSpec

/**
 * Checks the Skiko implementations. Android has its own, which needs Robolectric to compose, so
 * `CloudyModifierTest` and `LiquidGlassParameterTest` run the same assertions there.
 */
internal class ModifierArgumentsTest :
  FunSpec({

    test("cloudy rejects a negative radius") { assertCloudyRejectsNegativeRadius() }

    test("cloudy accepts a zero radius") { assertCloudyAcceptsZeroRadius() }

    test("disabled cloudy returns its receiver") { assertDisabledCloudyReturnsReceiver() }

    test("liquidGlass rejects invalid arguments") { assertLiquidGlassRejectsInvalidArguments() }

    test("liquidGlass in pixels accepts infinite and rejects unspecified lengths") {
      assertPixelLiquidGlassAcceptsInfiniteAndRejectsUnspecifiedLengths()
    }

    test("disabled liquidGlass accepts zeros and returns its receiver") {
      assertDisabledLiquidGlassAcceptsZerosAndReturnsReceiver()
    }
  })
