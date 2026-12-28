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
package snippets.shaders

import com.skydoves.cloudy.FilterShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.edsl.ContentScope
import com.skydoves.cloudy.edsl.Float2
import com.skydoves.cloudy.edsl.Half4

val content: ContentScope get() = TODO()
val src: Half4 get() = TODO()
val tint: Half4 get() = TODO()
val p: Float2 get() = TODO()
val resolution: Float2 get() = TODO()
val MyMosaic: FilterShader<ShaderUniforms> get() = TODO()
val MyLens: FilterShader<ShaderUniforms> get() = TODO()
