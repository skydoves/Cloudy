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

import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.requireView

internal actual fun DelegatableNode.beforeEachFrame(
  mayCauseFrames: () -> Boolean,
  block: () -> Unit,
): () -> Unit {
  val view = requireView()
  val listener = ViewTreeObserver.OnPreDrawListener {
    // Invalidating here schedules another pass, which finds nothing to draw. Compose reports a moved layer
    // to the parents of its view only, so the view alone does not tell.
    if (view.isDirty || view.rootView.isDirty) block()
    true
  }
  // Every window has an observer of its own, and a composition can outlive the move to another one.
  val windows = object : View.OnAttachStateChangeListener {
    override fun onViewAttachedToWindow(v: View) {
      // A view that is just being attached gets here twice: from below, and from the view itself.
      onViewDetachedFromWindow(v)
      v.viewTreeObserver.addOnPreDrawListener(listener)
    }

    override fun onViewDetachedFromWindow(v: View) =
      v.viewTreeObserver.removeOnPreDrawListener(listener)
  }
  view.addOnAttachStateChangeListener(windows)
  if (view.isAttachedToWindow) windows.onViewAttachedToWindow(view)
  return {
    view.removeOnAttachStateChangeListener(windows)
    view.viewTreeObserver.removeOnPreDrawListener(listener)
  }
}

internal actual fun DelegatableNode.requestFrame() = requireView().invalidate()

// No overlay draws the layer of a sky that shows it, so there is no such circle.
internal actual fun ImageBitmap.hasPixelsOf(other: ImageBitmap): Boolean = this === other

// The dispatcher of Android always posts.
internal actual suspend fun awaitEndOfDrawing() = Unit

internal actual fun popupsKeepTheirPicture(): Boolean = false
