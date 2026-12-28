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

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.takeOrElse
import com.skydoves.cloudy.internal.MiragePipelineBuilder
import com.skydoves.cloudy.internal.PostProcess
import com.skydoves.cloudy.internal.mirageElement

/**
 * The look of a surface, such as ribbed glass. It is not a bitmap: an image that a shader reads is a
 * [UniformTexture], declared with [texture][ShaderUniforms.texture].
 *
 * `Modifier.cloudy(sky, texture)` draws the backdrop with it instead of a blur. Every [FilterShader] is a
 * texture. Call the shader to set its parameters:
 * ```kotlin
 * val Ripple = MirageShader.imageFilter("ripple", ::RippleUniforms) { content, xy ->
 *   val from = xy + float2(sin(xy.y * 0.05f) * strength, 0f)
 *   content.eval(clamp(from, float2(0.5f, 0.5f), mirageResolution - 0.5f))
 * }
 *
 * val Calm: CloudyTexture = Ripple
 * val Rough: CloudyTexture = Ripple { strength(12f) }
 * ```
 * So is a [MirageFilter], which brings its own values and takes no block.
 */
@ExperimentalMirage
public sealed interface CloudyTexture

@OptIn(ExperimentalMirage::class)
internal data class TextureWithUniforms<P : ShaderUniforms>(
  val shader: FilterShader<P>,
  val uniforms: P.() -> Unit,
) : CloudyTexture

/**
 * Draws the backdrop with the look of a surface, a [CloudyTexture], instead of a blur. [texture] is not a
 * bitmap. For an image that a shader reads, see [UniformTexture].
 *
 * ```kotlin
 * Modifier.cloudy(
 *   sky = sky,
 *   texture = Ripple { strength(12f) },
 *   tint = Color.Black.copy(alpha = 0.4f),
 *   shape = RoundedCornerShape(24.dp),
 * )
 * ```
 *
 * The node's own content is drawn on top. `Modifier.sky(sky)` records the backdrop, on a parent of this node
 * or on a sibling behind it.
 *
 * ## Together with a blur
 * `Modifier.cloudy(sky, 8.dp).cloudy(sky, texture)` does not mix the two. Each draws the backdrop anew, so
 * the texture covers the blur. To blur the result of a texture, put a [cloudy] with only a radius before it,
 * on a node without content of its own: `Modifier.cloudy(radius = 6.dp).cloudy(sky, texture)`. The blur
 * spreads over the edge, so add a `Modifier.clip` in front. On Android 11 and older, do this only on a node
 * outside the `Modifier.sky`. Inside it, the blur would blur its own last result again and again.
 *
 * ## Platform support
 * A texture draws where [mirage] over a sky draws the same shader. On Android 6 to 9 that is only a color
 * filter with a color matrix. On Android 10 to 12L the first result arrives a few frames late, and a
 * [raw][MirageShader.raw] shader or one that reads `mirageTime` or an image does not draw, except for a color
 * filter with a color matrix. [fallback] shows instead.
 *
 * @param sky the backdrop to draw.
 * @param texture the look to draw it with.
 * @param tint a color over the texture, for example to keep text on it readable.
 * @param enabled `false` draws only the node's own content, without the backdrop.
 * @param fallback the color in place of the texture in every frame that cannot draw it, under the [tint]. It
 *   also lies under the texture where that is transparent. By default it is [tint] made opaque, which is
 *   black without a tint. Keep it opaque for a texture that has to hide the backdrop, because a translucent
 *   color lets the backdrop show through. [Color.Unspecified] is the same as the default.
 * @param shape the shape that the backdrop is clipped to. The node's own content is not clipped. Use it for
 *   round corners: a `Modifier.clip` smooths the edges of the texture and of [fallback] one after the other, so
 *   a thin line of [fallback] can show there.
 */
@ExperimentalMirage
public fun Modifier.cloudy(
  sky: Sky,
  texture: CloudyTexture,
  tint: Color = Color.Transparent,
  enabled: Boolean = true,
  fallback: Color = tint.copy(alpha = 1f),
  shape: Shape = RectangleShape,
): Modifier {
  val over = tint.takeOrElse { Color.Transparent }
  val under = fallback.takeOrElse { over.copy(alpha = 1f) }
  val stages = MiragePipelineBuilder().apply { draw(texture) }.stages
  val postProcess = PostProcess(shape, over, light = null, cover = under, coverLiesUnder = true)
  return this.then(mirageElement(sky, MirageClock.Auto, enabled, stages, postProcess))
}

@OptIn(ExperimentalMirage::class)
private fun MirageScope.draw(texture: CloudyTexture) = when (texture) {
  is MirageFilter -> filter(texture)
  is FilterShader<*> -> filter(texture)
  is TextureWithUniforms<*> -> filterWithUniforms(texture)
}

@OptIn(ExperimentalMirage::class)
private fun <P : ShaderUniforms> MirageScope.filterWithUniforms(texture: TextureWithUniforms<P>) =
  filter(texture.shader, texture.uniforms)
