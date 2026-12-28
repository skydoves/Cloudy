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

import android.graphics.Bitmap
import android.graphics.Picture
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import com.skydoves.cloudy.internal.Probe

/** Temporary, for a measurement in CI. */
internal fun setProbeCapture(name: String) {
  Probe.hide = name != "picture"
  Probe.isHardware = if (name != "picture") {
    { false }
  } else {
    { it.nativeCanvas.isHardwareAccelerated }
  }
  Probe.capture = if (name != "picture") {
    null
  } else {
    { layer ->
      val picture = Picture()
      val canvas = Canvas(picture.beginRecording(layer.size.width, layer.size.height))
      CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, layer.size.toSize()) {
        drawLayer(layer)
      }
      picture.endRecording()
      Bitmap.createBitmap(picture, layer.size.width, layer.size.height, Bitmap.Config.HARDWARE)
        .asImageBitmap()
    }
  }
  Probe.afterwards = if (name != "second sync") {
    null
  } else {
    { overlays ->
      val picture = object : Picture() {
        override fun beginRecording(width: Int, height: Int) = android.graphics.Canvas()

        override fun endRecording() = Unit

        override fun getWidth() = 1

        override fun getHeight() = 1

        override fun requiresHardwareAcceleration() = true

        override fun draw(canvas: android.graphics.Canvas) {
          CanvasDrawScope().draw(
            Density(1f),
            LayoutDirection.Ltr,
            Canvas(canvas),
            androidx.compose.ui.geometry.Size(1f, 1f),
          ) { overlays.forEach { drawLayer(it) } }
        }
      }
      Bitmap.createBitmap(picture)
    }
  }
}
