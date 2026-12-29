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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.LiquidGlassLight
import com.skydoves.cloudy.Sky
import com.skydoves.cloudy.rememberGyroLightSource
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.sky
import demo.component.GlassChrome
import demo.component.LoupeGlass
import demo.component.Recipe
import demo.stage.Stage
import demo.stage.aimsCamera
import demo.stage.pause
import demo.theme.LocalLettering

/** Hosts one open world: its scene feeds a [com.skydoves.cloudy.Sky] that the glass controls refract. */
@Composable
fun WorldScene(world: World, artwork: Artwork, stage: Stage, onBack: () -> Unit) {
  val sky = rememberSky()
  val sun = rememberSun()
  val light = if (world == World.City) rememberCityLight(sun) else rememberGyroLightSource()
  val recipe = remember(world) { mutableStateOf<Recipe?>(null) }
  val art = artwork.worlds.getValue(world)

  Box(Modifier.fillMaxSize()) {
    // Only the scene steers the camera. Under a finger on a slider it would sway with the dial.
    Box(Modifier.fillMaxSize().sky(sky).aimsCamera(stage)) {
      val publish: (Recipe) -> Unit = { recipe.value = it }
      when (world) {
        World.Castle -> CastleWorld(art, stage, publish)
        World.Frost -> FrostWorld(art, artwork.frost, stage, publish)
        World.Lanterns -> LanternWorld(art, artwork.lantern, stage, publish)
        World.Reef -> ReefWorld(art, stage, publish)
        World.Treasure -> TreasureWorld(art, stage, publish)
        World.City -> CityWorld(artwork, sun, stage, publish)
      }
    }
    if (world == World.Treasure) LoupeGlass(sky, Modifier.align(BiasAlignment(0.8f, 0.5f)))
    Caption(world)
    recipe.value?.let {
      if (world == World.City) {
        CityChrome(sky, light, it, sun, onBack)
      } else {
        GlassChrome(sky, light, it, world.accent, onBack)
      }
    }
  }
}

/** Its own composable, so that a new hour does not recompose the scene. */
@Composable
private fun BoxScope.CityChrome(
  sky: Sky,
  light: LiquidGlassLight,
  recipe: Recipe,
  sun: Sun,
  onBack: () -> Unit,
) = GlassChrome(sky, light, recipe, World.City.accent, onBack, rememberCityGlass(sun))

@Composable
private fun Caption(world: World) {
  val lettering = LocalLettering.current
  val presence = remember { Animatable(0f) }
  LaunchedEffect(world) {
    presence.animateTo(1f, tween(900))
    pause(3.2f)
    presence.animateTo(0f, tween(1400))
  }
  Box(Modifier.fillMaxSize().graphicsLayer { alpha = presence.value }) {
    Column(
      Modifier.align(
        Alignment.BottomCenter,
      ).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 44.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      BasicText(world.title, style = lettering.title.copy(textAlign = TextAlign.Center))
      BasicText(
        world.invitation,
        style = lettering.body.copy(textAlign = TextAlign.Center),
        modifier = Modifier.padding(top = 6.dp),
      )
    }
  }
}
