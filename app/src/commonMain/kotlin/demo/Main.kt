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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.graphicsLayer
import demo.shelf.Shelf
import demo.stage.rememberStage
import demo.theme.LocalLettering
import demo.theme.Palette
import demo.theme.rememberLettering
import demo.tilt.TiltScene
import demo.world.World
import demo.world.WorldScene
import demo.world.rememberArtwork

/**
 * The Cloudy showcase: a shelf of snow globes, each holding a world built on a different Cloudy
 * effect. Entering a world grows its glass until the visitor is inside it.
 *
 * @param backStack The screens on the navigation stack, starting with the shelf. Must not be empty.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CloudyDemoApp(
  backStack: SnapshotStateList<Route> = remember { mutableStateListOf(Route.Shelf) },
) {
  CompositionLocalProvider(LocalLettering provides rememberLettering()) {
    Box(Modifier.fillMaxSize().background(Palette.Night)) {
      val artwork = rememberArtwork() ?: return@Box
      val stage = rememberStage()
      val destination = (backStack.last() as? Route.Inside)?.world
      val tilting = backStack.last() == Route.TiltLight
      val onBack: () -> Unit = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }
      BackHandler(enabled = backStack.size > 1, onBack = onBack)

      var inside by remember { mutableStateOf<World?>(null) }
      val opening = remember { Animatable(0f) }
      val reveal = remember { Animatable(0f) }
      val carousel = remember { Animatable(0f) }
      LaunchedEffect(destination) {
        if (destination != null) {
          inside = destination
          opening.animateTo(1f, tween(OPEN_MILLIS, easing = GlassEasing))
          reveal.animateTo(1f, tween(REVEAL_MILLIS))
        } else {
          reveal.animateTo(0f, tween(REVEAL_MILLIS))
          opening.animateTo(0f, tween(CLOSE_MILLIS, easing = GlassEasing))
          inside = null
        }
      }

      Box(Modifier.fillMaxSize()) {
        if (reveal.value < 1f && !tilting) {
          Shelf(
            artwork = artwork,
            stage = stage,
            carousel = carousel,
            opening = { opening.value },
            enabled = destination == null && inside == null,
            onEnter = { backStack.add(Route.Inside(it)) },
            onTiltLight = { backStack.add(Route.TiltLight) },
          )
        }
        inside?.takeIf { opening.value >= 1f }?.let { world ->
          Box(Modifier.fillMaxSize().graphicsLayer { alpha = reveal.value }) {
            WorldScene(world, artwork, stage, onBack)
          }
        }
        if (tilting) TiltScene(artwork.worlds.getValue(World.Castle), onBack)
      }
    }
  }
}

private val GlassEasing = CubicBezierEasing(0.62f, 0.02f, 0.18f, 1f)
private const val OPEN_MILLIS = 1250
private const val CLOSE_MILLIS = 950
private const val REVEAL_MILLIS = 260
