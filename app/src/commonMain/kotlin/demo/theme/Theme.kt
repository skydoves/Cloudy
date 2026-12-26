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
package demo.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.sp
import com.skydoves.cloudydemo.resources.Res
import com.skydoves.cloudydemo.resources.fell_italic
import com.skydoves.cloudydemo.resources.fell_regular
import org.jetbrains.compose.resources.Font

object Palette {
  val Night = Color(0xFF05060F)
  val Parchment = Color(0xFFF7EBD3)
  val ParchmentDim = Color(0xC7F7EBD3)
  val Gold = Color(0xFFFFC46B)
}

@Immutable
class Lettering(
  val title: TextStyle,
  val heading: TextStyle,
  val body: TextStyle,
  val code: TextStyle,
)

val LocalLettering = staticCompositionLocalOf<Lettering> { error("Lettering is not provided") }

@Composable
fun rememberLettering(): Lettering {
  val family =
    FontFamily(Font(Res.font.fell_regular), Font(Res.font.fell_italic, style = FontStyle.Italic))
  val shade = Shadow(Color(0xB3000000), Offset(0f, 2f), blurRadius = 14f)
  return Lettering(
    title = TextStyle(
      fontFamily = family,
      fontSize = 40.sp,
      lineHeight = 44.sp,
      color = Palette.Parchment,
      shadow = shade,
    ),
    heading = TextStyle(
      fontFamily = family,
      fontSize = 24.sp,
      lineHeight = 30.sp,
      color = Palette.Parchment,
    ),
    body = TextStyle(
      fontFamily = family,
      fontStyle = FontStyle.Italic,
      fontSize = 18.sp,
      lineHeight = 25.sp,
      color = Palette.ParchmentDim,
      shadow = shade,
    ),
    code = TextStyle(
      fontFamily = FontFamily.Monospace,
      fontSize = 12.sp,
      lineHeight = 18.sp,
      color = Palette.Parchment,
    ),
  )
}
