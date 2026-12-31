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
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import android.view.Window
import androidx.annotation.RequiresApi
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RequiresApi(26)
internal fun Window.copyPixels(area: Rect): Bitmap {
  val deadline = SystemClock.uptimeMillis() + 5000
  val main = Handler(Looper.getMainLooper())
  do {
    val bitmap = Bitmap.createBitmap(area.width(), area.height(), Bitmap.Config.ARGB_8888)
    val copied = CountDownLatch(1)
    var status = -1
    PixelCopy.request(this, area, bitmap, {
      status = it
      copied.countDown()
    }, main)
    val remaining = deadline - SystemClock.uptimeMillis()
    check(copied.await(remaining, TimeUnit.MILLISECONDS)) { "PixelCopy timed out for $area" }
    if (status == PixelCopy.SUCCESS) return bitmap
    check(SystemClock.uptimeMillis() < deadline) {
      "PixelCopy failed for $area with status $status"
    }
    Thread.sleep(50)
  } while (true)
}
