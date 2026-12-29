package app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun Player(
  cover: @Composable () -> Unit,
  controls: @Composable BoxScope.() -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize()) {
    Box(modifier = Modifier.fillMaxSize()) { cover() }
    Box(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(16.dp)
        .fillMaxWidth()
        .height(80.dp),
      content = controls,
    )
  }
}
