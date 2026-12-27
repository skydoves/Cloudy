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

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.node.DelegatableNode

/** Compose offers no such signal here. Only an overlay below another layer needs it, see [SkySnapshotCache]. */
internal actual fun DelegatableNode.beforeEachFrame(block: () -> Unit): () -> Unit = {}

internal actual val recordingCausesFrame: Boolean = false

internal actual fun ImageBitmap.readable(): ImageBitmap? = this

/** Unknown, which costs a redundant refresh at most. */
internal actual fun samePixels(a: ImageBitmap?, b: ImageBitmap?): Boolean = false
