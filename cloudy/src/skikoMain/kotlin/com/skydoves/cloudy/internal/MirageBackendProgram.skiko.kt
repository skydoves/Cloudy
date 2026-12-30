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
package com.skydoves.cloudy.internal

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import com.skydoves.cloudy.ShaderUniforms
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.IRect
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skiko.kotlinBackend
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.math.ceil
import kotlin.math.max
import org.jetbrains.skia.Shader as SkShader

/**
 * Skiko backend program — wraps a [RuntimeShaderBuilder] (its uniforms are the live per-draw state).
 * The source [RuntimeEffect] is retained too: it is the compiled artifact the builder was made from,
 * and keeping a reference keeps the compiled effect reachable for the builder's lifetime.
 *
 * It also holds the per-draw skia peers that [withShaderBrush]/`texture` must rebuild (skia bakes
 * uniforms/children into a `Shader` at build time). Each is closed when replaced so their native
 * resource is freed eagerly instead of piling up until GC runs the finalizer — matching the Android
 * backend, which reuses one persistent `RuntimeShader` and allocates nothing per draw.
 */
internal actual class MirageBackendProgram(
  val builder: RuntimeShaderBuilder,
  private val effect: RuntimeEffect,
) {

  fun newInstance() = MirageBackendProgram(RuntimeShaderBuilder(effect), effect)

  /**
   * Overlay shader from the previous [withShaderBrush] call. It is closed one call late, not at the end
   * of the call that made it: the compose `Paint` refs the native shader (sk_sp) synchronously during
   * the draw that consumes this brush, so by the time the *next* draw rebuilds, the prior draw has
   * flushed and releasing its peer cannot use-after-free.
   */
  private var overlayShader: SkShader? = null

  /** The last child built for each texture uniform, to skip rebuilds. */
  private val textureChildren = mutableMapOf<String, TextureChild>()

  fun swapOverlayShader(next: SkShader): SkShader {
    overlayShader?.close()
    overlayShader = next
    return next
  }

  /** Returns [name]'s child shader for [img]/[tileMode], reusing its last one when the key matches. */
  fun textureChild(name: String, img: ImageBitmap, tileMode: TileMode): SkShader {
    val bitmap = img.asSkiaBitmap()
    // Key on generationId, not just identity: the same ImageBitmap mutated in place bumps the
    // generationId, so a stale Image/shader is not reused.
    val key = TextureKey(img, bitmap.generationId, tileMode)
    val last = textureChildren[name]
    if (last?.key == key) return last.shader
    val tile = tileMode.toSkiaFilterTileMode()
    val image = Image.makeFromBitmap(bitmap)
    val shader = image.makeShader(tile, tile, null)
    textureChildren[name] = TextureChild(key, image, shader)
    last?.shader?.close()
    last?.image?.close()
    return shader
  }
}

internal actual fun CachedProgram.forStage(): CachedProgram =
  CachedProgram(compiled, backend.newInstance())

private class TextureChild(val key: TextureKey, val image: Image, val shader: SkShader)

private data class TextureKey(val image: ImageBitmap, val generationId: Int, val tileMode: TileMode)

/**
 * Compiles [compiled] into a skiko [RuntimeEffect] + [RuntimeShaderBuilder]. Skia is always present,
 * so there is no version gate and this never returns `null`; a source that fails to compile throws
 * from [RuntimeEffect.makeForShader] (surfaced, not swallowed).
 */
internal actual fun createBackendProgram(compiled: CompiledProgram): MirageBackendProgram? {
  val effect = RuntimeEffect.makeForShader(compiled.source)
  return MirageBackendProgram(RuntimeShaderBuilder(effect), effect)
}

@OptIn(ExperimentalAtomicApi::class)
private val warnings = AtomicReference<Set<String>>(emptySet())

@OptIn(ExperimentalAtomicApi::class)
internal actual fun warn(message: String) {
  while (true) {
    val known = warnings.load()
    if (message in known) return
    if (warnings.compareAndSet(known, known + message)) break
  }
  println("Cloudy: $message")
}

/** Skiko runs every stage. */
internal actual fun warnSkippedStage(stage: Stage.Program, overSky: Boolean) = Unit

internal actual fun MirageBackendProgram.uniformSink(): UniformSink = SkikoUniformSink(this)

/** Skiko always runs a content-bound RenderEffect — there is no blit-back path. */
internal actual fun MirageBackendProgram.filterApplication(
  contentBlur: Float,
  size: Size,
): FilterApplication = FilterApplication.Effect(asContentRenderEffect(contentBlur, size))

internal actual val MirageBackendProgram.isBlit: Boolean get() = false

/** Skiko has no GLES blit path — every shader runs as a RenderEffect. */
internal actual fun MirageBackendProgram.prepareGlesBlit(
  cached: CachedProgram,
  uniforms: ShaderUniforms,
  uniformsBlock: (ShaderUniforms.() -> Unit)?,
  width: Float,
  height: Float,
  density: Float,
  time: Float,
  contentBlur: () -> Float,
): (suspend (ImageBitmap) -> ImageBitmap)? = null

/**
 * An input of null feeds the layer's own content as the `content` child, matching the Android
 * createRuntimeShaderEffect(shader, "content") path. A blur in its place reads that content.
 */
internal actual fun MirageBackendProgram.asContentRenderEffect(
  contentBlur: Float,
  size: Size,
): RenderEffect = builder.contentFilter(size, contentBlur).asComposeRenderEffect()

/**
 * The filter that runs this shader over a layer of [size], see [asContentRenderEffect].
 *
 * Skia assumes that a shader reads its content only where it draws, and skiko cannot tell it otherwise. In
 * a clip, such as a glass that draws its part of the sky, it would then leave out the content that the
 * shader reads from elsewhere. A tile over the whole layer asks for all of it.
 *
 * A layer beyond [maxWholeSide] or [maxWholeArea] keeps what Skia does, so there a shader still finds
 * only the content in the clip.
 */
internal fun RuntimeShaderBuilder.contentFilter(size: Size, contentBlur: Float = 0f): ImageFilter {
  val blur = if (contentBlur > 0f) {
    val nothing = ImageFilter.makeOffset(0f, 0f, null, IRect.makeWH(0, 0))
    // In a clip a shader would read the last pixel of a blur everywhere around it. A merge draws the blur
    // into an image that is transparent there.
    ImageFilter.makeMerge(
      arrayOf(ImageFilter.makeBlur(contentBlur, contentBlur, FilterTileMode.CLAMP), nothing),
      null,
    )
  } else {
    null
  }
  if (max(size.width, size.height) > maxWholeSide || size.width * size.height > maxWholeArea) {
    return ImageFilter.makeRuntimeShader(this, "content", blur)
  }
  // The blur draws up to three standard deviations around the layer.
  val around = ceil(contentBlur * 3)
  val all = Rect.makeLTRB(-around, -around, size.width + around, size.height + around)
  return ImageFilter.makeRuntimeShader(this, "content", ImageFilter.makeTile(all, all, blur))
}

/**
 * The longest side, in px, of a layer that is drawn whole for its shader. Only a scrolled layer is longer, as
 * an 8K screen has 7680 px. Skia draws nothing at all for a layer that exceeds the largest texture of the GPU,
 * which is 16384 px on current Apple devices and 8192 px on older GPUs.
 */
// WebGL on some phones has no texture over 4096 px, which still fits a 4K screen of 3840 px.
internal val maxWholeSide: Float = if (kotlinBackend.isWeb()) 4096f else 8192f

/** The same for the area: a screen fits, while a canvas of 8192 px both ways would take 256 MB. */
private val maxWholeArea = maxWholeSide * maxWholeSide / 2

internal actual val contentRenderEffectNeedsClip: Boolean = false

/**
 * Skia bakes uniforms into the Shader at makeShader() time, so this rebuilds from the builder's
 * current uniforms each call - the node calls it after writing the per-draw values. [asComposeShader]
 * only wraps the same skia peer (no ref/copy), so the program owns and closes it (one call late).
 */
internal actual fun MirageBackendProgram.withShaderBrush(draw: (ShaderBrush) -> Unit) =
  draw(ShaderBrush(swapOverlayShader(builder.makeShader()).asComposeShader()))

private class SkikoUniformSink(private val program: MirageBackendProgram) : UniformSink {

  private val builder: RuntimeShaderBuilder get() = program.builder

  override fun float(name: String, v: Float): Unit = builder.uniform(name, v)

  override fun float2(name: String, x: Float, y: Float): Unit = builder.uniform(name, x, y)

  override fun int(name: String, v: Int): Unit = builder.uniform(name, v)

  override fun floatArray(name: String, v: FloatArray): Unit = builder.uniform(name, v)

  /**
   * Section 8-2 - skiko's RuntimeShaderBuilder has NO color-space-aware setter (verified against the skiko
   * 0.9.37.3 source: it exposes only uniform(Int.../Float.../FloatArray/Matrix...) and child(Shader/
   * ColorFilter) - there is no Color overload and no layout(color) handling). So, unlike Android's
   * setColorUniform, we convert the Color ourselves and write a plain float4. We pick sRGB
   * unpremultiplied as the canonical encoding: Color.convert(Srgb) normalises any source gamut (e.g.
   * a Display-P3 literal) to sRGB before reading components, matching how an sRGB layout(color) on
   * Android is treated. CAVEAT: because the shader receives raw sRGB float4 with no working-color-
   * space conversion, wide-gamut displays may render this color slightly differently from Android,
   * where setColorUniform performs the working-space transform. The bundled presets use only sRGB
   * literals, so this difference is a no-op in practice; it matters only for a wide-gamut color.
   */
  override fun color(name: String, c: Color) {
    val srgb = c.convert(ColorSpaces.Srgb)
    builder.uniform(name, srgb.red, srgb.green, srgb.blue, srgb.alpha)
  }

  /**
   * Bind an image as a child shader, reusing the last-built child when the same bitmap/tiling is
   * re-bound instead of decoding a fresh `Image`+`Shader` every draw. The compose->skia bitmap bridge
   * is public (asSkiaBitmap); the Compose->skia TileMode map is not exported from compose-ui.
   */
  override fun texture(name: String, img: ImageBitmap?, tileMode: TileMode) {
    if (img == null) return
    builder.child(name, program.textureChild(name, img, tileMode))
  }
}

/**
 * Compose TileMode -> skia FilterTileMode. Mirrors compose-ui's internal toSkiaTileMode(), which is
 * not visible outside its package.
 */
private fun TileMode.toSkiaFilterTileMode(): FilterTileMode = when (this) {
  TileMode.Repeated -> FilterTileMode.REPEAT
  TileMode.Mirror -> FilterTileMode.MIRROR
  TileMode.Decal -> FilterTileMode.DECAL
  else -> FilterTileMode.CLAMP
}

internal actual fun warnMissingSky() = Unit
