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
package demo

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import demo.screen.BlurAppBarGridScreen
import demo.screen.BlurLightScreen
import demo.screen.GridListScreen
import demo.screen.GyroLightScreen
import demo.screen.InteractiveSliderScreen
import demo.screen.Issue112BottomNavScreen
import demo.screen.LiquidGlassDemoScreen
import demo.screen.MenuHomeScreen
import demo.screen.MirageScreen
import demo.screen.MirageSkyScreen
import demo.screen.ProgressiveBlurDemoScreen
import demo.screen.RadiusDetailScreen
import demo.screen.RadiusItemsScreen
import demo.screen.TransformLightScreen
import demo.theme.PosterTheme

/**
 * Hosts the Cloudy demo UI with menu-driven navigation to multiple blur demo scenarios.
 *
 * Uses Navigation3's NavDisplay for type-safe navigation between screens.
 * The content is wrapped in PosterTheme and transitions between views use animated enter/exit transitions.
 *
 * @param backStack The screens on the navigation stack, starting with the menu. Must not be empty.
 */
@Composable
fun CloudyDemoApp(
  backStack: SnapshotStateList<Route> = remember { mutableStateListOf(Route.MenuHome) },
) {
  PosterTheme {
    // NavDisplay throws on an empty back stack, which rapid back taps would otherwise reach.
    val onBack: () -> Unit = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }

    NavDisplay(
      backStack = backStack,
      onBack = onBack,
      entryProvider = { route ->
        NavEntry(route) {
          when (route) {
            Route.MenuHome -> MenuHomeScreen(onNavigate = { backStack.add(it) })

            Route.RadiusItems -> RadiusItemsScreen(
              onRadiusSelected = { radius -> backStack.add(Route.RadiusDetail(radius)) },
              onBackClick = onBack,
            )

            is Route.RadiusDetail -> RadiusDetailScreen(
              radius = route.radius,
              onBackClick = onBack,
            )

            Route.GridList -> GridListScreen(onBackClick = onBack)

            Route.BlurAppBarGrid -> BlurAppBarGridScreen(onBackClick = onBack)

            Route.InteractiveSlider -> InteractiveSliderScreen(onBackClick = onBack)

            Route.ProgressiveBlur -> ProgressiveBlurDemoScreen(onBackClick = onBack)

            Route.LiquidGlass -> LiquidGlassDemoScreen(onBackClick = onBack)

            Route.Issue112BottomNav -> Issue112BottomNavScreen(onBackClick = onBack)

            Route.GyroLight -> GyroLightScreen(onBackClick = onBack)

            Route.TransformLight -> TransformLightScreen(onBackClick = onBack)

            Route.BlurLight -> BlurLightScreen(onBackClick = onBack)

            Route.Mirage -> MirageScreen(onBackClick = onBack)

            Route.MirageSky -> MirageSkyScreen(onBackClick = onBack)
          }
        }
      },
      transitionSpec = {
        slideInHorizontally { it } + fadeIn() togetherWith
          slideOutHorizontally { -it } + fadeOut()
      },
      popTransitionSpec = {
        slideInHorizontally { -it } + fadeIn() togetherWith
          slideOutHorizontally { it } + fadeOut()
      },
    )
  }
}
