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

import android.opengl.GLES30
import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.sqrt

/**
 * A Gaussian blur of the texture that a [GlProgram] is about to read. Only for [GlEnv]'s GL thread, and
 * every [blur] overwrites the result of the one before it.
 *
 * It runs on the mipmap level where the deviation is 2 to 4 px, so its cost does not grow with the blur. The
 * levels alone are no substitute: they average fixed squares, and lines of text that are about as far apart
 * as these show through.
 */
internal object GlContentBlur {

  private var program = 0
  private var framebuffer = 0
  private val textures = IntArray(2)
  private var width = 0
  private var height = 0

  /**
   * Returns a smaller texture that shows [content], a texture of [contentWidth] by [contentHeight] px, with a
   * blur of [sigma] px. Leaves the framebuffer of the window bound, with its viewport.
   */
  fun blur(content: Int, contentWidth: Int, contentHeight: Int, sigma: Float): Int {
    ensureInitialized()
    val levels = floor(log2(max(contentWidth, contentHeight).toFloat()))
    val level = floor(log2(sigma / 2f)).coerceIn(0f, levels).toInt()
    // Exactly the size of the level, so that every texel of it is read at its center.
    resize(max(1, contentWidth shr level), max(1, contentHeight shr level))

    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, content)
    if (level > 0) GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
    val filter = if (level > 0) GLES30.GL_LINEAR_MIPMAP_NEAREST else GLES30.GL_LINEAR
    filterWith(filter)

    GLES30.glUseProgram(program)
    GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "source"), 0)
    // Shrinking and stretching the texture again blur it too, by variances of 1/12 and 1/6 texels.
    val scaled = sigma / (1 shl level)
    val rest = if (level > 0) sqrt(scaled * scaled - 0.25f) else scaled
    GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "sigma"), rest)
    try {
      GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer)
      GLES30.glViewport(0, 0, width, height)
      pass(content, level, 1, 0, into = textures[0])
      pass(textures[0], 0, 0, 1, into = textures[1])
    } finally {
      // Every shader draws into the window after this, also when the blur failed. The next frame may read
      // [content] without a blur, and then its levels are out of date.
      GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
      GLES30.glViewport(0, 0, contentWidth, contentHeight)
      GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, content)
      filterWith(GLES30.GL_LINEAR)
    }
    return textures[1]
  }

  private fun filterWith(filter: Int) =
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, filter)

  private fun pass(source: Int, level: Int, x: Int, y: Int, into: Int) {
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, source)
    GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "level"), level.toFloat())
    GLES30.glUniform2f(
      GLES30.glGetUniformLocation(program, "direction"),
      x.toFloat(),
      y.toFloat(),
    )
    GLES30.glFramebufferTexture2D(
      GLES30.GL_FRAMEBUFFER,
      GLES30.GL_COLOR_ATTACHMENT0,
      GLES30.GL_TEXTURE_2D,
      into,
      0,
    )
    check(
      GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) ==
        GLES30.GL_FRAMEBUFFER_COMPLETE,
    ) { "no framebuffer for the blur" }
    GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
  }

  private fun ensureInitialized() {
    if (program != 0) return
    val linked = GlProgram.link(VERTEX_SOURCE, FRAGMENT_SOURCE)
    val ids = IntArray(1)
    GLES30.glGenFramebuffers(1, ids, 0)
    framebuffer = ids[0]
    for (i in textures.indices) textures[i] = GlProgram.createTexture()
    program = linked
  }

  private fun resize(width: Int, height: Int) {
    if (width == this.width && height == this.height) return
    // Unknown until every texture has it, so that a failure is tried again.
    this.width = 0
    // GL keeps one error per kind. A lost context may report one forever.
    repeat(8) { GLES30.glGetError() }
    for (texture in textures) {
      GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
      GLES30.glTexImage2D(
        GLES30.GL_TEXTURE_2D,
        0,
        GLES30.GL_RGBA8,
        width,
        height,
        0,
        GLES30.GL_RGBA,
        GLES30.GL_UNSIGNED_BYTE,
        null,
      )
    }
    val error = GLES30.glGetError()
    check(error == GLES30.GL_NO_ERROR) {
      "no texture for the blur: 0x${Integer.toHexString(error)}"
    }
    this.width = width
    this.height = height
  }

  /** One triangle that covers the whole target. */
  private const val VERTEX_SOURCE = """#version 300 es
void main() {
  gl_Position = vec4(float((gl_VertexID & 1) << 2) - 1.0, float((gl_VertexID & 2) << 1) - 1.0, 0.0, 1.0);
}
"""

  /** 12 texels are 3 deviations, as the deviation stays below 4. */
  private const val FRAGMENT_SOURCE = """#version 300 es
precision highp float;
uniform sampler2D source;
uniform float level;
uniform float sigma;
uniform vec2 direction;
out vec4 color;
void main() {
  vec2 size = vec2(textureSize(source, int(level)));
  vec4 sum = vec4(0.0);
  float weights = 0.0;
  for (int i = -12; i <= 12; i++) {
    float weight = exp(-0.5 * float(i * i) / (sigma * sigma));
    sum += textureLod(source, (gl_FragCoord.xy + float(i) * direction) / size, level) * weight;
    weights += weight;
  }
  color = sum / weights;
}
"""
}
