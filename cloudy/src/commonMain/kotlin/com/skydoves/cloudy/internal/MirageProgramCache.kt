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
 * The [backend] is **shared per source** (see [MirageProgramCache]); [compiled] is **per call**. Two
 * shaders that lower to the same kernel share one GPU program but each keeps its own [compiled], so its
 * own [UniformSchema] defaults reach the binder. Only [CompiledProgram.schema]'s per-entry defaults
 * differ between such shaders — the standard uniforms, category, and source are functions of the source
 * text and are therefore identical.
 */
internal class CachedProgram(val compiled: CompiledProgram, val backend: MirageBackendProgram)

/**
 * Process-wide **backend** cache, keyed by the **generated source text** (not by [MirageShader] identity) so
 * that two shaders that lower to the same kernel — e.g. one preset at two sets of defaults, or a shader
 * hoisted into two different `val`s — share one GPU program instead of compiling twice.
 *
 * ## What is shared vs per-shader
 * Only the compiled GPU program (the expensive artifact) is shared. Each [obtain] returns a fresh
 * [CachedProgram] wrapping **this call's** [CompiledProgram], so the caller always sees its own
 * shader's [UniformSchema] defaults. Sharing the compiled schema instead would alias every same-source
 * shader to whichever compiled first, collapsing all thin-film looks to a single default set.
 *
 * ## Ownership
 * This is a process-wide singleton, deliberately **not** owned by any node's attach/detach lifecycle.
 * A per-node cache would recompile on every re-attach and could not be pre-warmed.
 *
 * ## Concurrency
 * The draw thread reads and fills this, and different draw targets can race on first compile, so the
 * map is an immutable snapshot swapped under a lock-free copy-on-write ([AtomicReference] +
 * compare-and-set). The insert loop re-checks after a lost CAS and returns the concurrent winner, so
 * a given source resolves to exactly one canonical [MirageBackendProgram] instance even under
 * contention — two racing threads may each *compile* once (a rare, harmless duplicate the loser
 * discards), but only one backend is ever stored and handed out.
 *
 * The map is unbounded: it holds one backend per distinct kernel source, with no eviction.
 */
internal object MirageProgramCache {

  private val backends = AtomicReference<Map<String, MirageBackendProgram>>(emptyMap())

  /** How many programs there are, for tests. */
  val size: Int get() = backends.load().size

  /**
   * Returns the program for [shader] under [dialect], compiling and caching the backend on first use.
   * Returns `null` when the platform cannot build the program right now (Android API < 33), which the
   * caller treats as a draw-time no-op.
   *
   * The returned [CachedProgram] carries **this call's** [CompiledProgram] (so the defaults in [schema]
   * reach the binder) over the source-shared backend. Every call lowers the shader source again, only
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

  /**
   * Resolves the source-shared backend for [compiled], compiling it once per source. Returns `null`
   * when the platform cannot build it right now (e.g. API < 33); nothing is cached and the caller
   * no-ops.
   */
  private fun obtainBackend(compiled: CompiledProgram): MirageBackendProgram? {
    val key = compiled.source

    backends.load()[key]?.let { return it }

    // Build the backend once for this source. Null means the platform cannot support it (e.g.
    // API < 33); nothing to cache, the caller no-ops.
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
