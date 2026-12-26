package app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.liquidGlass

@Composable
fun PhotoScreen(
  lens: Offset,
  photo: @Composable () -> Unit,
  caption: @Composable () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize()) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .liquidGlass(
          lensCenter = lens,
          lensSize = DpSize(160.dp, 100.dp),
          cornerRadius = 40.dp,
          refractionHeight = 0.4f,
          refractionAmount = 0.3f,
          dispersion = 0.2f,
          rimWidth = 6.dp,
        ),
    ) {
      photo()
    }
    Box(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .height(60.dp)
        .background(Color.Black),
    ) {
      caption()
    }
  }
}
