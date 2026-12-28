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

/** What the GLSL ES programs of Android 10 to 12L (API 29-32) share, next to [translateAgsl]. */
internal object MirageGlslEs {

  /** The content sampler + pixel->UV helper. `_glesResolution` is the mirage resolution uniform. */
  internal const val CONTENT_HELPER =
    "uniform sampler2D content;\n" +
      "uniform vec2 _glesResolution;\n" +
      // AGSL content.eval(px) takes pixel coords in the kernel's top-left frame; convert to 0..1 UV.
      // `px` is already the Y-flipped fragCoord (top-left), and GLUtils.texImage2D uploads the bitmap
      // so texture V grows top->bottom, so a direct uv (no extra V flip) keeps content aligned with the
      // kernel frame and the readback. (Verified against the ColorMatrix reference by GlProgramMatchTest.)
      // The texture repeats its edge, so the factor makes the outside transparent, as `content.eval` reads
      // it elsewhere. It fades within half a pixel around the edge, like linear filtering does there.
      "vec4 _glesSampleContent(vec2 px) {\n" +
      "  vec2 c = clamp(px + 0.5, 0.0, 1.0) * clamp(_glesResolution + 0.5 - px, 0.0, 1.0);\n" +
      "  return texture(content, px / _glesResolution) * (c.x * c.y);\n" +
      "}\n"

  /**
   * Why [compiled] cannot run on Android 10 to 12L, as the end of a sentence, or `null` when it can:
   * - a raw shader owns its full source and has no known structure to translate;
   * - this band does not animate;
   * - a Generate overlay is a ShaderBrush rather than a filter;
   * - only the content has a sampler and a pixel-space `eval` here.
   */
  fun whyUnsupported(compiled: CompiledProgram): String? = when {
    compiled.isRaw -> "it is a raw shader. Build it with imageFilter or colorFilter instead"

    FrameUniform.Time in compiled.frameUniforms ->
      "it reads mirageTime, and shaders do not move there"

    compiled.category == ShaderCategory.Generate -> "it is an overlay"

    compiled.schema.entries.any { it.isTexture } -> "it has a texture uniform"

    else -> null
  }

  /** The name that a uniform declared as [name] in the AGSL source has in the translated program. */
  fun glslName(name: String): String = when {
    name in GLSL_ONLY_NAMES -> "_gles_$name"

    // Moves it out of the prefix this translation keeps for its own names. A name that already starts
    // with the new prefix moves as well, so that no two names end up the same.
    name.startsWith("_gles") || name.startsWith("agsl") -> "agsl$name"

    else -> name
  }

  /**
   * Keywords, reserved words and built-in functions of GLSL ES 3.00 that mean nothing in AGSL, so a
   * shader may use them as names there. GLSL ES rejects each of them as a uniform.
   */
  internal val GLSL_ONLY_NAMES: Set<String> = setOf(
    "centroid", "smooth", "patch", "sample", "subroutine", "common", "partition", "active",
    "resource", "coherent", "restrict", "shared", "filter", "packSnorm2x16", "unpackSnorm2x16",
    "packHalf2x16", "unpackHalf2x16", "textureSize", "texture", "textureProj", "textureLod",
    "textureOffset", "texelFetch", "texelFetchOffset", "textureProjOffset", "textureLodOffset",
    "textureProjLod", "textureProjLodOffset", "textureGrad", "textureGradOffset",
    "textureProjGrad", "textureProjGradOffset",
  )
}
