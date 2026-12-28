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
package demo.world

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color

/**
 * One globe on the shelf. [focus] and [span] frame the plate inside the glass: the point the sphere
 * looks at, and the radius it covers in half plate widths. [rise] is 1 for falling flakes and -1 for
 * motes that float up.
 */
enum class World(
  val title: String,
  val invitation: String,
  val asset: String,
  val focus: Offset,
  val span: Float,
  val rise: Float,
  val dust: Color,
  val accent: Color,
) {
  Castle(
    title = "The Castle",
    invitation = "Tap the sky. Draw with stardust.",
    asset = "castle",
    focus = Offset(0.5f, 0.42f),
    span = 0.95f,
    rise = 1f,
    dust = Color(0xFFFFF1CF),
    accent = Color(0xFFFFC46B),
  ),
  Frost(
    title = "The Frozen Palace",
    invitation = "Wipe the ice before it grows back.",
    asset = "ice",
    focus = Offset(0.5f, 0.46f),
    span = 0.92f,
    rise = 1f,
    dust = Color(0xFFE8F6FF),
    accent = Color(0xFF9BE4FF),
  ),
  Lanterns(
    title = "The Lantern Harbor",
    invitation = "Set a lantern free. Pull the focus.",
    asset = "harbor",
    focus = Offset(0.5f, 0.55f),
    span = 0.92f,
    rise = -1f,
    dust = Color(0xFFFFA850),
    accent = Color(0xFFFFA45C),
  ),
  Reef(
    title = "The Sunken Temple",
    invitation = "Touch the water. Catch a bubble.",
    asset = "reef",
    focus = Offset(0.5f, 0.60f),
    span = 0.90f,
    rise = -1f,
    dust = Color(0xFFBFFFF2),
    accent = Color(0xFF7FF0DA),
  ),
  Treasure(
    title = "The Cave of Gold",
    invitation = "Carry the flame. Rub the lamp.",
    asset = "treasure",
    focus = Offset(0.5f, 0.62f),
    span = 0.86f,
    rise = -1f,
    dust = Color(0xFFFFD27A),
    accent = Color(0xFFFFC04D),
  ),
  City(
    title = "The Lost City",
    invitation = "Turn the sun. The shadows remember.",
    asset = "city",
    focus = Offset(0.5f, 0.50f),
    span = 0.80f,
    rise = -1f,
    dust = Color(0xFFFFC98A),
    accent = Color(0xFFFF9A5C),
  ),
}
