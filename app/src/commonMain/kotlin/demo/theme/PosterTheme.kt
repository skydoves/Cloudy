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

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

// Material 3 color schemes
private val DarkColorScheme = darkColorScheme(
  background = backgroundDark,
  surface = surfaceDark,
  surfaceContainer = surfaceDark,
  primary = disneyBluePrimary,
  secondary = disneyGold,
  tertiary = pixieCyan,
  outline = borderDark,
  onBackground = onBackgroundDark,
  onSurface = onBackgroundDark,
  onPrimary = onBackgroundDark,
  onSecondary = backgroundDark,
)

private val LightColorScheme = lightColorScheme(
  background = backgroundLight,
  surface = surfaceLight,
  surfaceContainer = surfaceLight,
  primary = disneyBluePrimary,
  secondary = disneyGold,
  tertiary = pixieCyan,
  outline = borderLight,
  onBackground = onBackgroundLight,
  onSurface = onBackgroundLight,
  onPrimary = surfaceLight,
  onSecondary = backgroundDark,
)

/**
 * Applies the app's poster styling (colors and typography) to the given composable content.
 *
 * @param darkTheme Whether to use the dark color palette. Defaults to the system setting.
 * @param content Composable content to render within the themed Material surface.
 */
@Composable
internal fun PosterTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

  MaterialTheme(
    colorScheme = colorScheme,
    typography = PosterTypography,
    content = content,
  )
}
