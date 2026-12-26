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

/** The uniforms of [MirageShaders.ThinFilm] with other defaults, so that it still runs its program. */
internal class ThinFilmLookUniforms(
  gain: Float,
  krgb: FloatArray,
  floor: Float,
  washout: Float,
  modulate: Float,
  rimBoost: Float,
) : MirageLensUniforms() {
  val thinFilmIntensity by uniform(0.6f)
  val thinFilmGain by uniform(gain)
  val thinFilmKRGB by uniform4(krgb)
  val thinFilmFloor by uniform(floor)
  val thinFilmWashout by uniform(washout)
  val thinFilmModulate by uniform(modulate)
  val thinFilmRimBoost by uniform(rimBoost)
  val thinFilmPoolFrac by uniform(0.7f)
}

/** Shaders that share one kernel and differ only in their uniform defaults. */
internal object ThinFilmLooks {
  val Saturated = look(5.5f, floatArrayOf(1f, 1.30f, 1.72f, 0f), 0.05f, 0.07f, 0.75f, 0f)
  val Pale = look(2.4f, floatArrayOf(1f, 1.07f, 1.18f, 0f), 0.46f, 0.58f, 0.20f, 0.45f)
  val Metallic = look(3.6f, floatArrayOf(1f, 1.26f, 1.62f, 0f), 0.03f, 0.05f, 0.82f, 0.45f)

  private fun look(
    gain: Float,
    krgb: FloatArray,
    floor: Float,
    washout: Float,
    modulate: Float,
    rimBoost: Float,
  ): ImageFilterShader<ThinFilmLookUniforms> = MirageShader.imageFilter(
    "thinFilm",
    { ThinFilmLookUniforms(gain, krgb, floor, washout, modulate, rimBoost) },
    agsl = MirageShaders.ThinFilm.agsl,
  )
}
