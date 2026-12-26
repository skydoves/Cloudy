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

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.internal.Effect
import com.skydoves.cloudy.internal.EffectElement
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import io.kotest.matchers.types.shouldNotBeSameInstanceAs

/** The effect holds the blur layers and bitmaps, so an update must keep it unless its config changed. */
internal class BlurEffectReuseTest :
  FunSpec({

    test("equal arguments build equal modifiers, so a recomposition skips the node") {
      val sky = Sky()
      Modifier.sky(sky) shouldBe Modifier.sky(sky)
      Modifier.cloudy() shouldBe Modifier.cloudy()
      Modifier.cloudy(sky) shouldBe Modifier.cloudy(sky)
    }

    test("arguments that may change per frame keep the effect") {
      val sky = Sky()
      val before = Modifier.cloudy(sky, 4.dp)
      for (after in listOf(
        Modifier.cloudy(sky, 8.dp),
        Modifier.cloudy(sky, 4.dp, progressive = CloudyProgressive.TopToBottom()),
        Modifier.cloudy(sky, 4.dp, shape = CircleShape),
        Modifier.cloudy(sky, 4.dp) { },
        Modifier.cloudy(Sky(), 4.dp),
      )) {
        val (old, new) = effectsAcrossUpdate(before, after)
        new shouldBeSameInstanceAs old
      }
      val (old, new) = effectsAcrossUpdate(Modifier.cloudy(4.dp), Modifier.cloudy(8.dp))
      new shouldBeSameInstanceAs old
    }

    test("two nodes of one modifier do not share an effect") {
      val element = Modifier.cloudy(4.dp).effectElement()
      element.create().effect shouldNotBeSameInstanceAs element.create().effect
    }
  })

/** The effect of a node before and after its modifier changed from [before] to [after]. */
internal fun effectsAcrossUpdate(before: Modifier, after: Modifier): Pair<Effect, Effect> {
  val node = before.effectElement().create()
  val old = node.effect
  after.effectElement().update(node)
  return old to node.effect
}

private fun Modifier.effectElement(): EffectElement = checkNotNull(
  foldIn<EffectElement?>(null) { found, element ->
    found ?: element as? EffectElement
  },
)
