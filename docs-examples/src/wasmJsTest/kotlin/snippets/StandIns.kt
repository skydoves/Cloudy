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
package snippets

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.painter.Painter
import com.skydoves.cloudy.Sky

// What the code in the pages takes from the app around it. The code is compiled and never runs.

class Drawable

object Res {
  @Suppress("ktlint:standard:class-naming")
  object drawable {
    val photo = Drawable()
    val image = Drawable()
    val background = Drawable()
  }
}

class Poster(
  val id: Long,
  val name: String,
  val description: String,
  val image: Drawable,
  val imageUrl: String,
)

val posters: List<Poster> get() = TODO()
val posterModel: Poster get() = TODO()
val painter: Painter get() = TODO()
val imageUrl: String get() = TODO()
val selectedTab: Int get() = TODO()
val lensCenter: Offset get() = TODO()
val center: Offset get() = TODO()
val sky: Sky get() = TODO()

@Composable
fun painterResource(drawable: Drawable): Painter = TODO("$drawable")

@Composable
fun GridPosterItem(poster: Poster): Unit = TODO("$poster")

@Composable
fun AsyncImage(
  model: Any?,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  onSuccess: () -> Unit = {},
): Unit = TODO("$model $contentDescription $modifier $onSuccess")
