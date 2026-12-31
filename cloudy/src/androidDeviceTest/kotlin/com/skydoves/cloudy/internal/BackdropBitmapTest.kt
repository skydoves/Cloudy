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
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

internal class BackdropBitmapTest {
  private fun bitmap() = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)

  @Test
  fun aFailedFillReleasesTheDestination() {
    val output = bitmap()
    val error = UnsatisfiedLinkError()
    val result = runCatching { output.recycleOnFailure { throw error } }
    assertSame(error, result.exceptionOrNull())
    assertTrue(output.isRecycled)
  }

  @Test
  fun aCancelledHandoffReleasesTheResult() = runBlocking {
    val output = bitmap()
    val task = launch(start = CoroutineStart.UNDISPATCHED) {
      val owner = coroutineContext[Job]!!
      blurOnWorker {
        owner.cancel()
        output
      }
    }
    task.join()
    assertTrue(task.isCancelled)
    assertTrue(output.isRecycled)
  }

  @Test
  fun aDeliveredResultStillBelongsToTheCaller() = runBlocking {
    val output = bitmap()
    try {
      assertSame(output, blurOnWorker { output.recycleOnFailure { } })
      assertFalse(output.isRecycled)
    } finally {
      output.recycle()
    }
  }
}
