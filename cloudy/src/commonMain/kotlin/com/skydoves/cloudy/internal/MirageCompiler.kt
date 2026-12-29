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

import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.FilterShader
import com.skydoves.cloudy.GeneratorShader
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.edsl.MirageDiagnosticCode
import com.skydoves.cloudy.edsl.MirageShaderException
import com.skydoves.cloudy.edsl.typeToken

/**
 * Lowers an authored [MirageShader] into a per-dialect [CompiledProgram]. Pure and side-effect-free: it
 * touches no GPU, Compose-UI, or Node type, only strings and the schema captured from a probe uniforms
 * instance. That purity is the point of this layer - every codegen decision is unit-testable off any
 * device.
 *
 * The emitted source is assembled from four parts, gated by what the kernel actually references so an
 * unused input never reaches the shader:
 *   1. preamble (lens helpers) - ImageFilter / Generate only; ColorFilter is point-wise and needs none;
 *   2. standard uniforms - each of `mirageResolution` / `mirageTime` / `mirageDensity` only if the
 *      kernel text names it;
 *   3. schema uniforms - one declaration per [UniformSchema] entry, in declaration order;
 *   4. content sampler + kernel body - ColorFilter wraps `kernel(...)` in a content-sampling `main`;
 *      ImageFilter / Generate splice the author's `main` directly.
 *
 * A raw shader ([FilterShader.skipLint]) bypasses all four: its source is authored complete, so it is
 * emitted verbatim.
 */
internal object MirageCompiler {

  /**
   * Builds the [UniformSchema] for a shader by minting one probe uniforms instance from [uniformsFactory]
   * and reading the slots its `by uniform(...)` delegates registered (declaration order = bind order).
   * The probe is discarded; the engine mints its own per-node instance for actual draws.
   */
  fun schemaOf(uniformsFactory: () -> ShaderUniforms): UniformSchema =
    UniformSchema(uniformsFactory().schemaEntries)

  /** Lowers [shader] into a ready-to-run program for [dialect], declaring the uniforms of [schema]. */
  fun compile(
    shader: MirageShader<*>,
    dialect: Dialect,
    schema: UniformSchema = schemaOf(shader.uniformsFactory),
  ): CompiledProgram {
    val category = categoryOf(shader)
    val kernel = kernelOf(shader, dialect)

    val tokens = tokensOf(kernel)

    // Naming a standard uniform declares it, and the node writes exactly the declared ones: Android refuses a write
    // to a uniform that is not declared. Naming the time also makes the node draw in every frame.
    val names = tokens.filter { it.kind == AgslToken.Kind.Name }.map { it.text }.toSet()
    val frameUniforms = FrameUniform.entries.filter { it.uniformName in names }

    // A raw shader owns its full source (uniform declarations included) and is treated as ImageFilter,
    // so it always samples content. Emit it verbatim: no preamble, no generated declarations, no wrap.
    if (isRaw(shader)) {
      return CompiledProgram(
        name = shader.name,
        source = kernel,
        schema = schema,
        usesContent = true,
        frameUniforms = frameUniforms,
        category = ShaderCategory.ImageFilter,
        isRaw = true,
      )
    }

    lint(tokens, category)

    val usesContent = category != ShaderCategory.Generate
    val declarations = declarationsOf(schema, category, frameUniforms, usesContent)

    return CompiledProgram(
      name = shader.name,
      source = declarations + bodyOf(kernel, category),
      schema = schema,
      usesContent = usesContent,
      frameUniforms = frameUniforms,
      category = category,
      linesBeforeKernel = declarations.count { it == '\n' },
    )
  }

  /**
   * Rejects kernel tokens that fail to compile as a runtime shader or contradict [category].
   *
   * Compile-breakers (any category): derivative functions (AGSL fixes GLSL ES 1.0, which has none),
   * any preprocessor directive, and the raw fragment-coord builtin (the runtime provides coords via
   * `main`'s argument). Category contradictions: a ColorFilter kernel must reach content only through
   * its `src` argument, and a Generate overlay must not reach content at all - a `content` token in
   * either means the author actually wanted a ImageFilter.
   *
   * A comment may contain any of them.
   */
  fun lint(kernelSource: String, category: ShaderCategory): Unit =
    lint(tokensOf(kernelSource), category)

  private fun lint(tokens: List<AgslToken>, category: ShaderCategory) {
    val directive = tokens.indexOfFirst { it.text == "#" }
    if (directive >= 0) {
      val isVersion = tokens[directive + 1].let {
        it.text == "version" &&
          it.start == tokens[directive].end
      }
      throw forbiddenTokenException(if (isVersion) "#version" else "#")
    }
    val names = tokens.map { it.text }.toSet()
    FORBIDDEN_IDENTIFIER_TOKENS.firstOrNull {
      it in names
    }?.let { throw forbiddenTokenException(it) }
    when (category) {
      ShaderCategory.ColorFilter ->
        if (samplesContent(tokens)) {
          throw MirageShaderException(
            MirageDiagnosticCode.CONTENT_NOT_AVAILABLE,
            "a color filter samples '$CONTENT_NAME', but it only receives the color of its own pixel",
            "use imageFilter to sample the content",
          )
        }

      ShaderCategory.Generate ->
        if (samplesContent(tokens)) {
          throw MirageShaderException(
            MirageDiagnosticCode.CONTENT_NOT_AVAILABLE,
            "an overlay samples '$CONTENT_NAME', but it has no content",
            "use imageFilter to sample the content",
          )
        }

      ShaderCategory.ImageFilter -> Unit // It may sample the content anywhere.
    }
  }

  private fun forbiddenTokenException(token: String): MirageShaderException = MirageShaderException(
    MirageDiagnosticCode.FORBIDDEN_TOKEN,
    "mirage kernel uses forbidden token '$token': it does not compile as a runtime shader",
    "no derivatives (fwidth/dFdx/dFdy), preprocessor (#), or raw frag-coord (sk_FragCoord) are available",
  )

  /** The tokens of [source]. A comment without an end reaches to the end of the source, as it does in Skia. */
  private fun tokensOf(source: String): List<AgslToken> = try {
    tokenizeAgsl(source)
  } catch (_: UnsupportedAgslException) {
    tokenizeAgsl("$source*/")
  }

  /** Whether `content.eval(` occurs. A uniform may be called `contentOpacity`, so the name alone says nothing. */
  private fun samplesContent(tokens: List<AgslToken>): Boolean =
    tokens.map { it.text }.windowed(CONTENT_EVAL_CALL.size).any { it == CONTENT_EVAL_CALL }

  /** Everything that the source needs before the kernel. It ends with a line break. */
  private fun declarationsOf(
    schema: UniformSchema,
    category: ShaderCategory,
    frameUniforms: List<FrameUniform>,
    usesContent: Boolean,
  ): String = buildString {
    // ColorFilter is point-wise and does not read the lens field, so it gets no preamble.
    if (category != ShaderCategory.ColorFilter) {
      append(MIRAGE_PREAMBLE)
      append('\n')
    }

    for (uniform in frameUniforms) {
      appendLine("uniform ${typeToken(uniform.type)} ${uniform.uniformName};")
    }

    // Schema uniforms, one per entry, in declaration (= bind) order.
    for (entry in schema.entries) {
      appendLine(declarationOf(entry))
    }

    if (usesContent) appendLine("uniform shader $CONTENT_NAME;")

    append('\n')
  }

  // ColorFilter authors only `kernel(p, src)`; codegen adds the content-sampling main. ImageFilter /
  // Generate author the full `main`, spliced as-is.
  private fun bodyOf(kernel: String, category: ShaderCategory): String =
    if (category == ShaderCategory.ColorFilter) "$kernel\n$COLOR_FILTER_MAIN_WRAPPER\n" else kernel

  /**
   * Maps a schema entry to its shader declaration. isColor takes precedence (a color is a float4 with
   * a layout qualifier); isTexture is a child sampler; otherwise the glslType is already the token.
   */
  private fun declarationOf(entry: UniformEntry): String = when {
    entry.isColor -> "layout(color) uniform float4 ${entry.name};"
    entry.isTexture -> "uniform shader ${entry.name};"
    else -> "uniform ${entry.glslType} ${entry.name};"
  }

  // MirageShader is sealed to FilterShader / GeneratorShader, so these accessor branches are exhaustive.

  private fun categoryOf(shader: MirageShader<*>): ShaderCategory = when (shader) {
    is FilterShader<*> -> shader.category
    is GeneratorShader<*> -> ShaderCategory.Generate
  }

  // GlslEs consumes the AGSL body (its GLSL ES feature surface is the base the translator lowers from);
  // Sksl uses the SKSL body; Agsl uses the AGSL body.
  private fun kernelOf(shader: MirageShader<*>, dialect: Dialect): String = when (shader) {
    is FilterShader<*> -> if (dialect == Dialect.Sksl) shader.sksl else shader.agsl
    is GeneratorShader<*> -> if (dialect == Dialect.Sksl) shader.sksl else shader.agsl
  }

  private fun isRaw(shader: MirageShader<*>): Boolean = shader is FilterShader<*> && shader.skipLint

  private val CONTENT_EVAL_CALL = listOf(CONTENT_NAME, ".", "eval", "(")

  /** ColorFilter wrapper: sample content once at the fragment coord and hand the pixel to the kernel. */
  private const val COLOR_FILTER_MAIN_WRAPPER =
    "half4 main(float2 xy) { return kernel(xy, content.eval(xy)); }"
}

/**
 * Built-in names that a runtime shader lacks.
 */
internal val FORBIDDEN_IDENTIFIER_TOKENS: List<String> = listOf(
  "fwidth",
  "dFdx",
  "dFdy",
  "sk_FragCoord",
)
