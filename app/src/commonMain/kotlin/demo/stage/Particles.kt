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
package demo.stage

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import kotlin.math.exp
import kotlin.math.sin

class Particle(
  var position: Offset,
  var velocity: Offset,
  val color: Color,
  val radius: Float,
  val lifetime: Float,
  val gravity: Float = 0f,
  val drag: Float = 0f,
  val twinkle: Float = 0f,
) {
  var age = 0f
  val life: Float get() = (1f - age / lifetime).coerceIn(0f, 1f)
}

/** Light-emitting particles. [frame] is snapshot state, so reading it while drawing keeps them moving. */
@Stable
class Particles(private val capacity: Int = 900) {
  private val alive = ArrayList<Particle>(capacity)
  var frame by mutableIntStateOf(0)
    private set

  fun add(particle: Particle) {
    if (alive.size < capacity) alive += particle
  }

  fun advance(delta: Float) {
    if (alive.isEmpty()) return
    var kept = 0
    for (index in alive.indices) {
      val particle = alive[index]
      particle.age += delta
      if (particle.age >= particle.lifetime) continue
      val damping = exp(-particle.drag * delta)
      particle.velocity = Offset(
        particle.velocity.x * damping,
        particle.velocity.y * damping + particle.gravity * delta,
      )
      particle.position += particle.velocity * delta
      alive[kept++] = particle
    }
    while (alive.size > kept) alive.removeAt(alive.lastIndex)
    frame++
  }

  /** Draws each particle as a streak along its velocity; [glow] widens it for the blurred bloom pass. */
  fun draw(scope: DrawScope, glow: Float = 1f, opacity: Float = 1f) = with(scope) {
    frame
    for (index in alive.indices) {
      val particle = alive[index]
      val life = particle.life
      val flicker = if (particle.twinkle > 0f) {
        0.55f + 0.45f * sin(particle.age * particle.twinkle + index)
      } else {
        1f
      }
      // A burst starts with every spark on one point; the bloom waits for them to separate or it clips to white.
      val separation = if (glow > 1f) (particle.age / BLOOM_SECONDS).coerceAtMost(1f) else 1f
      val alpha = (life * (2f - life) * flicker * opacity * separation).coerceIn(0f, 1f)
      drawLine(
        color = lerp(
          particle.color,
          Color.White,
          (life - 0.72f).coerceAtLeast(0f) * 2.6f,
        ).copy(alpha = alpha),
        start = particle.position,
        end = particle.position - particle.velocity * STREAK_SECONDS,
        strokeWidth = particle.radius * (0.45f + 0.55f * life) * glow,
        cap = StrokeCap.Round,
        blendMode = BlendMode.Plus,
      )
    }
  }
}

private const val STREAK_SECONDS = 0.045f
private const val BLOOM_SECONDS = 0.5f
