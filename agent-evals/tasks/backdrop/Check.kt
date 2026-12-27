package app

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertTrue

class Check {
  private val rows = List(60) { if (it % 2 == 0) Color.Black else Color.White }
  private val picture = render { FeedScreen(rows) }

  private fun contrast(x: Int, ys: IntRange) = ys.maxOf { picture[x, it].red } - ys.minOf { picture[x, it].red }

  @Test
  fun blursBehindTheBar() = assertTrue(contrast(120, 40..72) < 0.3f, "contrast ${contrast(120, 40..72)}")

  @Test
  fun leavesTheFeedSharp() = assertTrue(contrast(120, 120..200) > 0.9f)

  @Test
  fun followsTheRoundedCorners() = assertTrue(contrast(18, 17..24) > 0.9f)

  @Test
  fun tintsWhite() {
    for (channel in listOf(Color::red, Color::green, Color::blue)) {
      val mean = (40..72).map { channel(picture[120, it]) }.average()
      assertTrue(mean in 0.54..0.68, "mean $mean")
    }
  }

  @Test
  fun blursOnOldAndroid() = assertTrue(Regex("fallback\\s*=\\s*BlurFallback\\.CpuBlur") in source, "the CPU blur is not chosen")
}
