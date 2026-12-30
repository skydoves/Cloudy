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
@file:OptIn(ExperimentalMirage::class, ExperimentalAtomicApi::class)

package com.skydoves.cloudy.internal

import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShader
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * A compiled program paired with the backend handle it draws through. This is what a node holds and
 * draws through: [compiled] carries the schema the binder walks each draw, [backend] carries the live
 * GPU program the [UniformSink] writes into.
 *
 * The cache shares a backend for compatible sources. Each stage keeps its own live bindings
 * and schema defaults.
 */
internal class CachedProgram(val compiled: CompiledProgram, val backend: MirageBackendProgram)

/**
 * The process-wide cache shares a backend per (source, category, raw) key. A hit must preserve
 * platform eligibility even when a raw shader or overlay has the same source as an image filter.
 * Each [CachedProgram] keeps its own schema defaults. Skiko stages create independent builders from
 * the cached effect. GLES records a fresh set of writes per draw. AGSL stages serialize replay and
 * consumption of their recorded writes on the shared RuntimeShader.
 *
 * Competing insertions may compile twice. After losing a CAS, an inserter adopts the winner for
 * its key or retries with the newer map. The map has no eviction.
 */
internal object MirageProgramCache {

  private data class Key(val source: String, val category: ShaderCategory, val raw: Boolean)

  private val backends = AtomicReference<Map<Key, MirageBackendProgram>>(emptyMap())

  /** How many programs there are, for tests. */
  val size: Int get() = backends.load().size

  /**
   * Returns the program for [shader] under [dialect], compiling and caching the backend on first use.
   * Returns `null` when the platform cannot build the program for this shader, which the
   * caller treats as a draw-time no-op.
   *
   * The returned [CachedProgram] carries **this call's** [CompiledProgram] (so the defaults in [schema]
   * reach the binder) over the cached backend. Every call lowers the shader source again, only
   * the backend is cached, so a draw path goes through [Stage.Program.program] instead.
   */
  fun obtain(
    shader: MirageShader<*>,
    dialect: Dialect,
    schema: UniformSchema = MirageCompiler.schemaOf(shader.uniformsFactory),
  ): CachedProgram? {
    val compiled = MirageCompiler.compile(shader, dialect, schema)
    val backend = obtainBackend(compiled) ?: return null
    return CachedProgram(compiled, backend)
  }

  /** A failed creation leaves the cache unchanged. */
  private fun obtainBackend(compiled: CompiledProgram): MirageBackendProgram? {
    val key = Key(compiled.source, compiled.category, compiled.isRaw)

    backends.load()[key]?.let { return it }

    val fresh = createBackendProgram(compiled) ?: return null

    // Copy-on-write insert. On a lost CAS, re-read: if a concurrent thread stored this key, adopt its
    // (canonical) instance and drop ours; otherwise retry with the newer snapshot.
    while (true) {
      val current = backends.load()
      current[key]?.let { return it }
      val next = current + (key to fresh)
      if (backends.compareAndSet(current, next)) return fresh
    }
  }
}

/**
 * True when at least one of [stages] renders **on a self-lit content node** — i.e. the pipeline
 * produces some output there. False when every stage is unsupported (e.g. a lens shader on Android below
 * API 33), which is when a [com.skydoves.cloudy.MirageFallback.Content] should stand in.
 *
 * A [FilterApplication.Blit] stage (the async GLES path) does **not** count as rendering here: only the
 * backdrop node drives that async capture (it has the `Sky.contentVersion` cache key a self-lit node
 * lacks — see [MirageGlesBackdrop]). A shader with a color matrix renders there without its program.
 *
 * Only program stages count. A blur [Stage.PlatformFilter] renders on its own path and is never gated
 * by a fallback.
 */
internal fun pipelineRenders(stages: List<Stage>): Boolean =
  stages.any { it is Stage.Program && it.rendersInPlace }

/**
 * True when at least one of [stages] renders over a sky: in place, or through the asynchronous
 * [MirageGlesBackdrop], which can run every program that exists.
 */
internal fun pipelineRendersOverSky(stages: List<Stage>): Boolean =
  stages.any { it is Stage.Program && (it.rendersInPlace || it.program != null) }

/**
 * The stage that a node over a sky runs through [MirageGlesBackdrop], if there is one: the first filter whose
 * program cannot draw in place. The node then draws nothing else of the pipeline.
 */
internal fun blitStageOf(stages: List<Stage>): Stage.ProgramFilter? =
  stages.firstNotNullOfOrNull { stage ->
    (stage as? Stage.ProgramFilter)?.takeIf { it.program != null && it.programInPlace == null }
  }

/** The stages of [stages] that a node skips when it draws, see [blitStageOf]. */
internal fun skippedStages(stages: List<Stage>, overSky: Boolean): List<Stage.Program> {
  val programs = stages.filterIsInstance<Stage.Program>()
  val blit = if (overSky) blitStageOf(stages) else null
  return if (blit != null) programs - blit else programs.filterNot { it.rendersInPlace }
}
