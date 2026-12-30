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

import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import com.skydoves.cloudy.ShaderUniforms
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import android.graphics.RenderEffect as AndroidRenderEffect

/**
 * Android backend program — a thin final wrapper over a sealed [AndroidBackend]. The wrapper matches
 * the `expect class` modality (final on both sides); the sealed payload is what the free-function seam
 * branches over exhaustively. (Wrapping rather than making the expect itself sealed keeps the skiko
 * actual an ordinary class, untouched by the band ladder.)
 */
internal actual class MirageBackendProgram(val backend: AndroidBackend, stage: Boolean = false) {
  val bindings = if (stage) StageBindings() else null
}

internal actual fun CachedProgram.forStage(): CachedProgram =
  if (backend.backend is AndroidBackend.Agsl) {
    CachedProgram(compiled, MirageBackendProgram(backend.backend, stage = true))
  } else {
    this
  }

/** Record outside the shared shader lock, including calls from user uniform blocks. */
internal class StageBindings : UniformSink {
  private val writes = ArrayList<UniformSink.() -> Unit>()

  fun reset() = writes.clear()

  fun applyTo(sink: UniformSink) {
    for (i in writes.indices) writes[i](sink)
  }

  override fun contentSize(width: Float, height: Float) {
    writes += { contentSize(width, height) }
  }
  override fun float(name: String, v: Float) {
    writes += { float(name, v) }
  }
  override fun float2(name: String, x: Float, y: Float) {
    writes += { float2(name, x, y) }
  }
  override fun int(name: String, v: Int) {
    writes += { int(name, v) }
  }
  override fun floatArray(name: String, v: FloatArray) {
    val copy = v.copyOf()
    writes += { floatArray(name, copy) }
  }
  override fun color(name: String, c: Color) {
    writes += { color(name, c) }
  }
  override fun texture(name: String, img: ImageBitmap?, tileMode: TileMode) {
    writes += { texture(name, img, tileMode) }
  }
}

@RequiresApi(33)
private inline fun <T> MirageBackendProgram.consume(leaf: AndroidBackend.Agsl, draw: () -> T): T =
  synchronized(leaf) {
    bindings?.applyTo(AndroidUniformSink(leaf))
    draw()
  }

/**
 * One backend leaf per [MirageBackendBand] that runs shaders:
 * - [Agsl] wraps a [RuntimeShader] (API 33+); the original content-bound `RenderEffect` path.
 * - [Gles] runs a translated GLSL ES program on an offscreen FBO (API 29-32); applied by blitting a
 *   read-back [ImageBitmap] rather than a `RenderEffect`.
 */
internal sealed interface AndroidBackend {

  class Agsl
  @RequiresApi(Build.VERSION_CODES.TIRAMISU)
  constructor(
    val shader: RuntimeShader,
    val readsContentSize: Boolean,
  ) : AndroidBackend

  /** API 29-32 GLES program: the AGSL source translated to GLSL ES, run through an offscreen FBO. */
  class Gles(val program: GlProgram) : AndroidBackend
}

/**
 * Compiles [compiled] into the backend program for the running band.
 *
 * - [MirageBackendBand.Agsl] : a [RuntimeShader] from the AGSL source.
 * - [MirageBackendBand.Gles] : a translated GLSL ES [GlProgram]; `null` for shaders this band can't
 *   reproduce (see [MirageGlslEs.whyUnsupported]), which then no-op.
 * - [MirageBackendBand.ColorGrade] : always `null`. Only a shader with a
 *   [colorMatrix][com.skydoves.cloudy.FilterShader.colorMatrix] draws there, without a program.
 *
 * A source that fails to compile on 33+ throws from the `RuntimeShader` constructor (surfaced, not
 * swallowed).
 */
internal actual fun createBackendProgram(compiled: CompiledProgram): MirageBackendProgram? =
  when (MirageBackendBand.resolve(Build.VERSION.SDK_INT)) {
    MirageBackendBand.Agsl -> {
      val source = agslWithTransparentOutside(compiled)
      MirageBackendProgram(
        AndroidBackend.Agsl(
          RuntimeShader(source ?: compiled.source),
          readsContentSize = source != null,
        ),
      )
    }

    MirageBackendBand.ColorGrade -> null

    // API 29-32: translate the AGSL to GLSL ES and build a GL program. The backdrop node runs the
    // result via an async capture, so a self-lit node cannot run it on this band (self-lit has no
    // content-version cache key — see the backdrop path in EffectNode).
    MirageBackendBand.Gles -> {
      fun noEffect(reason: String?): MirageBackendProgram? {
        warnOnce("Android 10 to 12L cannot run the shader '${compiled.name}': $reason.")
        return null
      }
      val reason = MirageGlslEs.whyUnsupported(compiled)
      if (reason != null) {
        noEffect(reason)
      } else {
        try {
          MirageBackendProgram(
            AndroidBackend.Gles(GlProgram(compiled.name, glesSourceOf(compiled))),
          )
        } catch (e: UnsupportedAgslException) {
          noEffect("Cloudy cannot translate it (${e.message})")
        }
      }
    }
  }

/**
 * API 33 and 34 repeat the edge color outside the content, and later versions read transparent. A color
 * filter reads only the pixel it draws, so it needs no change.
 */
private fun agslWithTransparentOutside(compiled: CompiledProgram): String? =
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM &&
    compiled.category == ShaderCategory.ImageFilter
  ) {
    withTransparentOutside(compiled.source)
  } else {
    null
  }

private val warnings = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

/** Every node asks for the program of its shaders again, so the same message would repeat. */
private fun warnOnce(message: String) {
  if (warnings.add(message)) Log.w("Mirage", message)
}

internal actual fun warn(message: String) = warnOnce(message)

internal actual fun warnSkippedStage(stage: Stage.Program, overSky: Boolean) {
  val name = stage.shader.name
  when (MirageBackendBand.resolve(Build.VERSION.SDK_INT)) {
    MirageBackendBand.Agsl -> Unit

    MirageBackendBand.Gles -> when {
      // createBackendProgram gave the reason.
      stage.program == null -> Unit

      overSky -> warnOnce(
        "The shader '$name' is skipped in a pipeline: Android 10 to 12L run only one filter over a sky.",
      )

      else -> warnOnce(
        "The shader '$name' has no effect on the content of a node on Android 10 to 12L. " +
          "Shaders run there only with Modifier.mirage(sky).",
      )
    }

    MirageBackendBand.ColorGrade -> warnOnce(
      "The shader '$name' has no effect on Android 9 and below, which only draw a color filter " +
        "with a colorMatrix.",
    )
  }
}

internal actual fun MirageBackendProgram.uniformSink(): UniformSink = when (val b = backend) {
  is AndroidBackend.Agsl -> bindings?.also { it.reset() } ?: AndroidUniformSink(b)

  // GLES binds through prepareGlesBlit (fresh per-draw list), not this generic sink.
  is AndroidBackend.Gles -> NoOpUniformSink
}

/**
 * Builds a content-bound [RenderEffect]. Only the [AndroidBackend.Agsl] leaf is a RenderEffect
 * (API 33+); the other leaves apply via [FilterApplication.Blit] instead — [RenderEffect] itself is
 * API 31+, unavailable in their bands — so [filterApplication] steers the chain past this for them and
 * a call here is a wiring bug.
 */
internal actual fun MirageBackendProgram.asContentRenderEffect(
  contentBlur: Float,
  size: Size,
): RenderEffect = when (val b = backend) {
  is AndroidBackend.Agsl -> {
    val shader = consume(b) { AndroidRenderEffect.createRuntimeShaderEffect(b.shader, "content") }
    // The framework takes a radius and turns it into a standard deviation of 0.57735 * radius + 0.5.
    val radius = (contentBlur - 0.5f) / 0.57735f
    val effect = if (radius > 0f) {
      val blur = AndroidRenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
      AndroidRenderEffect.createChainEffect(shader, blur)
    } else {
      shader
    }
    effect.asComposeRenderEffect()
  }

  is AndroidBackend.Gles ->
    error("only the Agsl backend applies via RenderEffect; others use FilterApplication.Blit")
}

internal actual val contentRenderEffectNeedsClip: Boolean = true

/**
 * How this backend applies to a stage's content:
 * - AGSL : a content-bound RenderEffect.
 * - GLES : an FBO blit. The [FilterApplication.Blit] here is a **detection marker** (identity) — the
 *   real per-draw transform, with uniforms bound into a fresh list, comes from [prepareGlesBlit]. A
 *   self-lit content node has no async capture path for it, so it treats this marker as unsupported
 *   (GLES is backdrop-only; see the node and pipelineRenders).
 */
internal actual fun MirageBackendProgram.filterApplication(
  contentBlur: Float,
  size: Size,
): FilterApplication = when (val b = backend) {
  is AndroidBackend.Agsl -> FilterApplication.Effect(asContentRenderEffect(contentBlur, size))
  is AndroidBackend.Gles -> FilterApplication.Blit { it }
}

internal actual val MirageBackendProgram.isBlit: Boolean get() = backend is AndroidBackend.Gles

/**
 * Builds the GLES transform with this draw's uniforms bound into a **fresh** recording list (never a
 * shared field — the GLES program is process-wide, so a shared record would race concurrent nodes /
 * frames). Only the GLES leaf returns a closure; every other backend returns `null`.
 */
internal actual fun MirageBackendProgram.prepareGlesBlit(
  cached: CachedProgram,
  uniforms: ShaderUniforms,
  uniformsBlock: (ShaderUniforms.() -> Unit)?,
  width: Float,
  height: Float,
  density: Float,
  time: Float,
  contentBlur: () -> Float,
): (suspend (ImageBitmap) -> ImageBitmap)? {
  val gles = backend as? AndroidBackend.Gles ?: return null
  val (sink, writes) = gles.program.uniformSink()
  bindUniformsInto(sink, cached, uniforms, uniformsBlock, width, height, density, time)
  val blur = contentBlur()
  return { input ->
    gles.program.render(input.asAndroidBitmap(), writes, blur)?.asImageBitmap() ?: input
  }
}

internal actual fun MirageBackendProgram.withShaderBrush(draw: (ShaderBrush) -> Unit): Unit =
  when (val b = backend) {
    is AndroidBackend.Agsl -> consume(b) { draw(ShaderBrush(b.shader)) }

    // Overlays (Generate shaders) only ever build an Agsl program: a Generate kernel is not translatable
    // to GLES, so that leaf never reaches an overlay brush.
    is AndroidBackend.Gles ->
      error("only the Agsl backend supports an overlay ShaderBrush")
  }

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class AndroidUniformSink(private val leaf: AndroidBackend.Agsl) : UniformSink {
  private val shader = leaf.shader

  override fun contentSize(width: Float, height: Float) {
    if (leaf.readsContentSize) shader.setFloatUniform(CONTENT_SIZE, width, height)
  }

  override fun float(name: String, v: Float): Unit = shader.setFloatUniform(name, v)

  override fun float2(name: String, x: Float, y: Float): Unit = shader.setFloatUniform(name, x, y)

  override fun int(name: String, v: Int): Unit = shader.setIntUniform(name, v)

  override fun floatArray(name: String, v: FloatArray): Unit = shader.setFloatUniform(name, v)

  /**
   * Android's setColorUniform(name, sRGB-int) converts the color into the shader's working color
   * space for us - no manual conversion (contrast the skiko actual, which has no color-aware setter).
   * This is the one platform where layout(color) is safe. toArgb() is the KMP-common sRGB bridge.
   */
  override fun color(name: String, c: Color): Unit = shader.setColorUniform(name, c.toArgb())

  override fun texture(name: String, img: ImageBitmap?, tileMode: TileMode) {
    if (img == null) return
    val tile = tileMode.toAndroidTileMode()
    val bitmapShader = BitmapShader(img.asAndroidBitmap(), tile, tile)
    shader.setInputShader(name, bitmapShader)
  }
}

/**
 * Sink for the GLES leaf when reached through the generic binder (it actually binds via
 * prepareGlesBlit's fresh list): a write has nowhere to go, so it is dropped rather than erroring,
 * because the shared binder walks every schema slot regardless of backend.
 */
private object NoOpUniformSink : UniformSink {
  override fun float(name: String, v: Float) = Unit
  override fun float2(name: String, x: Float, y: Float) = Unit
  override fun int(name: String, v: Int) = Unit
  override fun floatArray(name: String, v: FloatArray) = Unit
  override fun color(name: String, c: Color) = Unit
  override fun texture(name: String, img: ImageBitmap?, tileMode: TileMode) = Unit
}

/**
 * TileMode is a Compose type; map it to the framework enum the BitmapShader wants. Decal is API 31+,
 * which is always satisfied here (this sink only exists on API 33+).
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun TileMode.toAndroidTileMode(): Shader.TileMode = when (this) {
  TileMode.Repeated -> Shader.TileMode.REPEAT
  TileMode.Mirror -> Shader.TileMode.MIRROR
  TileMode.Decal -> Shader.TileMode.DECAL
  else -> Shader.TileMode.CLAMP
}

// Older logcat versions can coalesce identical warnings from two glasses in the same frame.
private val missingSkyWarnings = AtomicInteger()

internal actual fun warnMissingSky() {
  Log.w(
    "Mirage",
    "No element has Modifier.sky for this glass. Apply Modifier.sky(sky) with the same Sky " +
      "to the background behind it. (warning #${missingSkyWarnings.incrementAndGet()})",
  )
}
