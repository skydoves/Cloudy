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

/**
 * Captures [defaults] now and gives [create] a fresh copy on every invocation, including shader
 * probes. Use the supplied array for all size-dependent constructor state. Other values captured
 * by [create] are not frozen. Return a fresh uniforms instance each time.
 *
 * Pass the resulting factory to a shader, for example `snapshotUniforms(weights, ::Kernel)`.
 * Pass the factory directly. Wrapping it in another lambda keeps the snapshot but follows the
 * ordinary modifier reuse path, which shares the uniforms object between nodes.
 * To change the declared length, build a new factory and shader.
 */
@ExperimentalMirage
public fun <P : ShaderUniforms> snapshotUniforms(
  defaults: FloatArray,
  create: (FloatArray) -> P,
): () -> P {
  require(defaults.isNotEmpty()) { "an array uniform needs at least one element" }
  val snapshot = defaults.copyOf()
  return SnapshotFactory { create(snapshot.copyOf()) }
}

internal class SnapshotFactory<P>(private val make: () -> P) : () -> P {
  override fun invoke(): P = make()
}
