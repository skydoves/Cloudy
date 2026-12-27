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

package examples

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShaders
import com.skydoves.cloudy.mirage
import stage.Covers
import stage.Props

@Composable
fun FilmAndFoil(props: Props) {
  // docs:start
  Covers(
    Modifier.mirage {
      filter(MirageShaders.ThinFilm) {
        thinFilmIntensity(props.number("filmIntensity", 0.6f, 0f..1f))
        thinFilmGain(props.number("filmRings", 3f, 0f..9f))
      }
      overlay(MirageShaders.Foil, blendMode = BlendMode.Screen) {
        foilBands(props.number("foilBands", 5f, 0f..12f))
        sparkleAmplitude(props.number("sparkle", 0.3f, 0f..1f))
      }
    },
  )
  // docs:end
}
