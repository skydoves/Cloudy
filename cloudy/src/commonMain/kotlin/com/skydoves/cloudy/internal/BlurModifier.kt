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

package com.skydoves.cloudy.internal

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isFinite
import com.skydoves.cloudy.CloudyProgressive
import com.skydoves.cloudy.CloudyState
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageClock
import com.skydoves.cloudy.Sky

/** Also rejects [Dp.Unspecified], which is NaN. */
internal fun requireBlurRadius(radius: Dp) = require(radius.value >= 0f && radius.isFinite) {
  "Blur radius must be finite and non-negative, but was $radius"
}

/** Applies the platform blur [effect] to the content, or to the region of [sky] behind it if there is one. */
internal fun Modifier.blurEffect(
  effect: Effect,
  radius: Dp,
  onStateChanged: (CloudyState) -> Unit,
  sky: Sky? = null,
  progressive: CloudyProgressive = CloudyProgressive.None,
  postProcess: PostProcess = PostProcess(RectangleShape, Color.Transparent, light = null),
  effectKey: Any = Unit,
): Modifier = this.then(
  EffectElement(
    effect = effect,
    sky = sky,
    clock = MirageClock.Paused,
    enabled = true,
    stages = listOf(Stage.PlatformFilter(radius, progressive)),
    postProcess = postProcess,
    effectKey = effectKey,
    onStateChanged = onStateChanged,
  ),
)
