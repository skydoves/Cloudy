package app

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import kotlin.math.abs

const val SIDE = 240

/** The colors of a rendered [SIDE]-square scene. */
class Picture(private val pixels: Array<Color>) {
  operator fun get(x: Int, y: Int): Color = pixels[y * SIDE + x]
}

/** Pumps frames, running [between] after the first half of them, and returns the last one. */
fun render(between: () -> Unit = {}, density: Float = 1f, content: @Composable () -> Unit): Picture =
  ImageComposeScene(SIDE, SIDE, Density(density), content = content).use { scene ->
    var last: Picture? = null
    for (frame in 1..8) {
      if (frame == 5) between()
      scene.render(frame * 16_000_000L).use { image ->
        if (frame == 8) {
          val map = image.toComposeImageBitmap().toPixelMap()
          last = Picture(Array(SIDE * SIDE) { map[it % SIDE, it / SIDE] })
        }
      }
    }
    last!!
  }

/** Whether the submission writes a shader as text instead of with the DSL. */
fun hasShaderText(): Boolean = Regex("(half4|float4|vec4)\\s+(main|kernel)\\b") in source

/** The largest channel difference, from 0 to 255. */
fun difference(a: Color, b: Color): Float =
  255f * maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue))

fun maxDifference(a: Picture, b: Picture, xs: IntRange, ys: IntRange): Float =
  ys.maxOf { y -> xs.maxOf { x -> difference(a[x, y], b[x, y]) } }

fun meanDifference(a: Picture, b: Picture, xs: IntRange, ys: IntRange): Float =
  ys.map { y -> xs.map { x -> difference(a[x, y], b[x, y]) }.average() }.average().toFloat()
