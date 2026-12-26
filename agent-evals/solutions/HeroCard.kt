@file:OptIn(ExperimentalMirage::class)

package app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShaders
import com.skydoves.cloudy.mirage
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.sky

@Composable
fun HeroCard(
  image: @Composable () -> Unit,
  title: @Composable () -> Unit,
  modifier: Modifier = Modifier,
) {
  val sky = rememberSky()
  Box(modifier = modifier.fillMaxSize()) {
    Box(modifier = Modifier.fillMaxSize().sky(sky)) { image() }
    Box(
      modifier = Modifier
        .fillMaxSize()
        .mirage(sky = sky) {
          filter(MirageShaders.Chromatic) { cornerRadius(0f) }
        },
    )
    Box(modifier = Modifier.align(Alignment.BottomStart)) { title() }
  }
}
