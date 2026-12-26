package app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun FeedScreen(rows: List<Color>, modifier: Modifier = Modifier) {
  Box(modifier = modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize()) {
      rows.forEach { color -> Box(Modifier.fillMaxWidth().weight(1f).background(color)) }
    }
    // TODO: frosted glass
    Box(
      modifier = Modifier
        .align(Alignment.TopCenter)
        .padding(16.dp)
        .fillMaxWidth()
        .height(80.dp),
    )
  }
}
