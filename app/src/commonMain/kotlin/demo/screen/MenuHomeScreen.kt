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
package demo.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import demo.Route
import demo.component.CollapsingAppBarScaffold
import demo.component.MenuCard
import demo.model.MockUtil
import demo.theme.Dimens

private class MenuEntry(
  val title: String,
  val description: String,
  val posterIndex: Int,
  val route: Route,
)

private val menuEntries = listOf(
  MenuEntry(
    title = "Grid List",
    description = "Disney posters in a 2-column grid with static blur",
    posterIndex = 0,
    route = Route.GridList,
  ),
  MenuEntry(
    title = "Radius Items",
    description = "Explore different blur radii with animated detail view",
    posterIndex = 1,
    route = Route.RadiusItems,
  ),
  MenuEntry(
    title = "Blur AppBar",
    description = "Grid with frosted glass app bar overlay",
    posterIndex = 2,
    route = Route.BlurAppBarGrid,
  ),
  MenuEntry(
    title = "Interactive Slider",
    description = "Adjust blur radius in real-time with a slider",
    posterIndex = 3,
    route = Route.InteractiveSlider,
  ),
  MenuEntry(
    title = "Progressive Blur",
    description = "Gradient blur effects: Top-to-Bottom, Bottom-to-Top, Edges",
    posterIndex = 4,
    route = Route.ProgressiveBlur,
  ),
  MenuEntry(
    title = "Liquid Glass",
    description = "Interactive glass lens with magnification and chromatic aberration",
    posterIndex = 5,
    route = Route.LiquidGlass,
  ),
  MenuEntry(
    title = "Issue #112 — BottomNav",
    description = "Backdrop blur on a bottom bar over a scrolling list",
    posterIndex = 6,
    route = Route.Issue112BottomNav,
  ),
  MenuEntry(
    title = "Gyro Lighting",
    description = "Tilt the device to sweep the specular highlight around the glass",
    posterIndex = 5,
    route = Route.GyroLight,
  ),
  MenuEntry(
    title = "Transform Lighting",
    description = "Rotate the glass card in 3D — its own tilt drives the glint " +
      "(no sensor)",
    posterIndex = 5,
    route = Route.TransformLight,
  ),
  MenuEntry(
    title = "Blur Lighting",
    description = "A liquid-glass light pool rides the blurred backdrop — drag " +
      "to sweep it",
    posterIndex = 6,
    route = Route.BlurLight,
  ),
  MenuEntry(
    title = "Shader Effect (pipeline)",
    description = "Apply an open shader pipeline in one modifier block — " +
      "specular vs chromatic",
    posterIndex = 5,
    route = Route.Mirage,
  ),
  MenuEntry(
    title = "Mirage Backdrop",
    description = "Grade the sky backdrop behind a card — a duotone material over a list",
    posterIndex = 6,
    route = Route.MirageSky,
  ),
)

/**
 * Menu home screen displaying a list of blur demo scenarios.
 *
 * @param onNavigate Callback with the route of the selected demo.
 */
@Composable
fun MenuHomeScreen(onNavigate: (Route) -> Unit) {
  val posters = remember { MockUtil.getMockPosters() }

  CollapsingAppBarScaffold(title = "Cloudy Demos") {
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      verticalArrangement = Arrangement.spacedBy(Dimens.contentPadding),
      contentPadding = PaddingValues(Dimens.contentPadding),
    ) {
      items(menuEntries) { entry ->
        MenuCard(
          title = entry.title,
          description = entry.description,
          poster = posters[entry.posterIndex],
          onClick = { onNavigate(entry.route) },
        )
      }
    }
  }
}
