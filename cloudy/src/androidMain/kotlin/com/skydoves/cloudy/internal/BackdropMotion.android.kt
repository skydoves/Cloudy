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

import android.graphics.Bitmap
import android.os.Build
import android.view.ViewTreeObserver
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.requireView

internal actual fun DelegatableNode.beforeEachFrame(block: () -> Unit): () -> Unit {
  val view = requireView()
  val observer = view.viewTreeObserver
  val listener = ViewTreeObserver.OnPreDrawListener {
    // Invalidating here schedules another pass, which finds nothing to draw. Compose reports a moved layer
    // to the parents of its view only, so the view alone does not tell.
    if (view.isDirty || view.rootView.isDirty) block()
    true
  }
  observer.addOnPreDrawListener(listener)
  return {
    // The observer of a view changes when the view joins or leaves a window.
    val current = if (observer.isAlive) observer else view.viewTreeObserver
    current.removeOnPreDrawListener(listener)
  }
}

/** On API 28 a layer is a View, and recording it toggles its visibility. */
internal actual val recordingCausesFrame: Boolean = Build.VERSION.SDK_INT == Build.VERSION_CODES.P

internal actual fun ImageBitmap.readable(): ImageBitmap? {
  val bitmap = asAndroidBitmap()
  val hardware =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE
  return if (hardware) bitmap.copy(Bitmap.Config.ARGB_8888, false)?.asImageBitmap() else this
}

internal actual fun samePixels(a: ImageBitmap?, b: ImageBitmap?): Boolean =
  a != null && b != null && a.asAndroidBitmap().sameAs(b.asAndroidBitmap())
