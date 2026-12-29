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

  /** An opaque bar can have the right color over the stripes, but it does not change with the feed. */
  @Test
  fun showsTheFeed() {
    fun bar(feed: Color) = render { FeedScreen(List(60) { feed }) }[120, 56].red
    val change = bar(Color.White) - bar(Color.Black)
    assertTrue(change > 0.7f, "change $change")
  }

  @Test
  fun leavesTheFeedSharp() = assertTrue(contrast(120, 120..200) > 0.9f)

  @Test
  fun followsTheRoundedCorners() {
    val dense = render(density = 2f) { FeedScreen(rows) }
    val inset = 16 * 2
    val bottom = inset + 80 * 2
    val radius = 28 * 2
    // A quarter circle leaves this much of its bounding square uncovered.
    val expected = radius * radius * (1 - kotlin.math.PI / 4)
    for (left in listOf(inset, SIDE - inset - radius)) {
      for (top in listOf(inset, bottom - radius)) {
        val centerX = if (left == inset) left + radius else left
        val centerY = if (top == inset) top + radius else top
        var uncovered = 0f
        for (y in top until top + radius) {
          // Normalize against the sharp stripe and the glass on the same row to include antialiased edges.
          val stripe = dense[0, y].red
          val glass = dense[SIDE / 2, y].red
          for (x in left until left + radius) {
            val coverage = (dense[x, y].red - stripe) / (glass - stripe)
            uncovered += 1f - coverage.coerceIn(0f, 1f)
            // Check both sides of the arc, allowing one pixel for antialiasing.
            val distance = kotlin.math.hypot(x + 0.5 - centerX, y + 0.5 - centerY)
            if (kotlin.math.abs(distance - radius) > 1) {
              assertTrue((coverage >= 0.5f) == (distance < radius), "unexpected coverage at ($x, $y): $coverage")
            }
          }
        }
        // A 1 dp radius change moves about 48 pixel equivalents at this density.
        assertTrue(kotlin.math.abs(uncovered - expected) <= 20, "uncovered area at ($left, $top): $uncovered")
      }
    }
  }

  @Test
  fun tintsWhite() {
    for (channel in listOf(Color::red, Color::green, Color::blue)) {
      val mean = (40..72).map { channel(picture[120, it]) }.average()
      assertTrue(mean in 0.54..0.68, "mean $mean")
    }
  }

  @Test
  fun blursOnOldAndroid() {
    // The Int overload forwards cpuBlurEnabled = true to BlurFallback.CpuBlur.
    val cpu = Regex("""\s*(?:fallback\s*=\s*BlurFallback\s*\.\s*CpuBlur|cpuBlurEnabled\s*=\s*true)\s*""")
    // grade.py strips comments but keeps quoted text. Only inspect direct arguments of cloudy.
    val quoted = Regex("\"\"\"[\\s\\S]*?\"\"\"|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])'|`[^`]*`")
    val code = quoted.replace(source, "_")
    val chosen = Regex("""\bcloudy\s*\(""").findAll(code).any { call ->
      var start = call.range.last + 1
      var depth = 0
      for (i in start until code.length) {
        val c = code[i]
        if (depth == 0 && (c == ',' || c == ')')) {
          if (cpu.matches(code.substring(start, i))) return@any true
          if (c == ')') break
          start = i + 1
        } else if (c in "([{") {
          depth++
        } else if (c in ")]}") {
          depth--
        }
      }
      false
    }
    assertTrue(chosen, "the CPU blur is not chosen")
  }
}
