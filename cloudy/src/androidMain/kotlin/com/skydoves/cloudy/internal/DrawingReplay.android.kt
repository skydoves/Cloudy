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

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Picture
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.requireView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize

internal actual fun DelegatableNode.capturesReplayDrawings(): Boolean =
  Build.VERSION.SDK_INT in Build.VERSION_CODES.Q..Build.VERSION_CODES.R &&
    !mayHoldViews(requireView())

/**
 * Whether [owner], the View that Compose draws into, may hold the View of an `AndroidView`. Compose puts each
 * into a holder, a ViewGroup, and all holders into one child of [owner], from the time they are attached until
 * they are detached. It does not matter how deep in the composition they are.
 *
 * The ripples of Material live in another child, as plain Views that draw a [RippleDrawable] or nothing. They
 * draw on any canvas.
 */
internal fun mayHoldViews(owner: View): Boolean {
  if (owner !is ViewGroup) return true
  for (i in 0 until owner.childCount) {
    val container = owner.getChildAt(i) as? ViewGroup ?: return true
    for (j in 0 until container.childCount) {
      val child = container.getChildAt(j)
      val isRipple =
        child !is ViewGroup && (child.background == null || child.background is RippleDrawable)
      if (!isRipple) return true
    }
  }
  return false
}

// The canvas of a Picture is not hardware accelerated, so Compose runs the drawing of a layer instead of
// referring to its render node.
@SuppressLint("NewApi") // See capturesReplayDrawings.
internal actual fun GraphicsLayer.replayToImageBitmap(onCanvas: (Canvas) -> Unit): ImageBitmap {
  val picture = Picture()
  val canvas = Canvas(picture.beginRecording(size.width, size.height))
  onCanvas(canvas)
  try {
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, size.toSize()) {
      drawLayer(this@replayToImageBitmap)
    }
  } finally {
    picture.endRecording()
  }
  return Bitmap.createBitmap(
    picture,
    size.width,
    size.height,
    Bitmap.Config.HARDWARE,
  ).asImageBitmap()
}
