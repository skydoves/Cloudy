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

import android.view.Surface

internal class FakeDisplayRotationSource(override var current: Int = Surface.ROTATION_0) :
  DisplayRotationSource {
  var startCount = 0
  var stopCount = 0
  private var onChange: (() -> Unit)? = null
  val observed: Boolean get() = onChange != null

  override fun start(onChange: () -> Unit) {
    startCount++
    this.onChange = onChange
  }

  override fun stop() {
    stopCount++
    onChange = null
  }

  fun rotateTo(rotation: Int) {
    current = rotation
    onChange?.invoke()
  }
}
