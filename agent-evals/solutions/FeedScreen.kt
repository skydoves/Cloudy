package app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import com.skydoves.cloudy.BlurFallback
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.sky

@Composable
fun FeedScreen(rows: List<Color>, modifier: Modifier = Modifier) {
  val sky = rememberSky()
  Box(modifier = modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize().sky(sky)) {
      rows.forEach { color -> Box(Modifier.fillMaxWidth().weight(1f).background(color)) }
    }
    Box(
      modifier = Modifier
        .align(Alignment.TopCenter)
        .padding(16.dp)
        .fillMaxWidth()
        .height(80.dp)
        .cloudy(
          sky = sky,
          radius = 10.dp,
          tint = Color.White.copy(alpha = 0.2f),
          fallback = BlurFallback.CpuBlur,
          shape = RoundedCornerShape(28.dp),
        ),
    )
  }
}
