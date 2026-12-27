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
package com.skydoves.cloudy.shaders

import java.io.File

private fun file(name: String) = File(System.getProperty("references"), "$name.png")

/** `./gradlew :cloudy-shaders:desktopTest -PrecordReferences` draws the references again. */
internal actual fun referencePng(name: String): ByteArray? =
  if (System.getProperty("recordReferences").toBoolean()) null else file(name).readBytes()

internal actual fun recordReference(name: String, png: ByteArray) = file(name).writeBytes(png)
