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
@file:OptIn(ExperimentalForeignApi::class)

package com.skydoves.cloudy.shaders

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readBytes
import platform.Foundation.NSData
import platform.Foundation.NSProcessInfo
import platform.Foundation.dataWithContentsOfFile

/** The simulator reads the files of the Mac it runs on. */
internal actual fun referencePng(name: String): ByteArray? {
  val folder =
    checkNotNull(NSProcessInfo.processInfo.environment["REFERENCES"]) { "run it with Gradle" }
  val data = checkNotNull(NSData.dataWithContentsOfFile("$folder/$name.png")) { "no $name.png" }
  return checkNotNull(data.bytes).readBytes(data.length.toInt())
}

internal actual fun recordReference(name: String, png: ByteArray): Unit =
  error("run the desktop test")
