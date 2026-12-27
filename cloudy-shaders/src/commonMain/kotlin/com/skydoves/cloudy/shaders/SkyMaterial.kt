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
package com.skydoves.cloudy.shaders

import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.FilterShader
import com.skydoves.cloudy.MirageFallback
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.Sky
import com.skydoves.cloudy.mirage

/**
 * Makes a panel out of [material], over the backdrop that [sky] records.
 *
 * It clips to [shape], draws the backdrop through [material], and covers that with [scrim]. The content of
 * the panel comes on top.
 * ```kotlin
 * Box(
 *   Modifier.skyMaterial(
 *     sky = sky,
 *     material = CloudyShaders.Reeded,
 *     shape = RoundedCornerShape(24.dp),
 *     scrim = Color.Black.copy(alpha = 0.4f),
 *   ) {
 *     ribWidth(24.dp)
 *   },
 * )
 * ```
 *
 * The panel shows [fallback] in every frame that cannot draw the material: always on Android 6 to 9, unless
 * the material has a color matrix, and on Android 10 to 12L until the first result is ready and after a change
 * of size. It also lies under the material, where it shows through the parts of the backdrop that [sky]
 * records as transparent, such as a background that a parent of the `Modifier.sky` paints. Set it to the color
 * of that background. A material can also be a filter of your own.
 *
 * @param sky the backdrop, recorded by a `Modifier.sky` around the panel.
 * @param material the filter to draw the backdrop with, such as [CloudyShaders.Reeded].
 * @param shape the shape of the panel.
 * @param scrim a color over the material that makes text on the panel easier to read.
 * @param fallback the color of the panel without the material. The default is an opaque [scrim], which is
 *   black when you set neither. Keep it opaque for a material that hides the backdrop, such as
 *   [CloudyShaders.Mosaic].
 * @param uniforms sets the parameters of [material]. It runs for every draw, so reading animated state in it
 *   does not recompose.
 */
@ExperimentalMirage
public fun <P : ShaderUniforms> Modifier.skyMaterial(
  sky: Sky,
  material: FilterShader<P>,
  shape: Shape = RectangleShape,
  scrim: Color = Color.Transparent,
  fallback: Color = scrim.copy(alpha = 1f),
  uniforms: (P.() -> Unit)? = null,
): Modifier = clip(shape)
  // An empty pipeline always draws its fallback. It lies under the material, so a sky with transparent
  // parts does not leave the backdrop on the screen visible. A plain background would be recorded into
  // the sky, and the material would then draw that instead of the backdrop.
  .mirage(sky = sky, fallback = MirageFallback.Solid(fallback)) {}
  .mirage(sky = sky, fallback = MirageFallback.Solid(Color.Transparent)) {
    filter(material, uniforms)
  }
  .background(scrim)
