@file:OptIn(ExperimentalMirage::class)

package app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.shaders.CloudyTextures
import com.skydoves.cloudy.sky

@Composable
fun Player(
  cover: @Composable () -> Unit,
  controls: @Composable BoxScope.() -> Unit,
  modifier: Modifier = Modifier,
) {
  val sky = rememberSky()
  Box(modifier = modifier.fillMaxSize()) {
    Box(modifier = Modifier.fillMaxSize().sky(sky)) { cover() }
    Box(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(16.dp)
        .fillMaxWidth()
        .height(80.dp)
        .cloudy(
          sky = sky,
          texture = CloudyTextures.Reeded { ribWidth(16.dp) },
          tint = Color.Black.copy(alpha = 0.4f),
          fallback = Color.DarkGray,
          shape = RoundedCornerShape(24.dp),
        ),
      content = controls,
    )
  }
}
