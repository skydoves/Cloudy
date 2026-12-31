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
package com.skydoves.cloudy.internal

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.traverseAncestors
import com.skydoves.cloudy.Sky

/**
 * Skies that show each other, on a platform where overlays draw the layer of their sky. The overlay that would
 * close the circle shows a capture instead, and all others still draw layers.
 *
 * Nothing tells there whether a change of the app changed a backdrop. So every one of them records again with any
 * change, and each time one has, the captured ones are captured again: the last of them to draw leaves captures of
 * them all as they are on the screen. Only one with other pixels than before is news for its overlay, or a change
 * beside the skies would take one more frame.
 */
internal class SkyCircle(val skies: Set<Sky>, val returns: Set<Sky>) {
  private val toDraw = LinkedHashSet<Sky>()

  /** Those that no newer circle has taken. */
  private val own: List<Sky> get() = skies.filter { it.circle === this }

  /** Puts [skies] into this circle. */
  fun close() {
    val others = skies.mapNotNullTo(LinkedHashSet()) { sky -> sky.circle.takeIf { it !== this } }
    for (sky in skies) sky.circle = this
    toDraw += skies
    for (other in others) other.endIfOpen()
  }

  /** Ends the circle when no overlay shows a capture because of it any more. */
  fun endIfOpen() {
    val own = own
    if (own.none { it.snapshots.hasOverlayInCircle }) {
      for (sky in own) {
        sky.circle = null
        if (!sky.snapshots.samplesCaptures) sky.snapshots.clear()
      }
    }
  }

  /** Redraws the overlays that do not have to close the circle any more. */
  fun checkAgain() = own.forEach { it.snapshots.checkCircle() }

  /** How many more times a new capture may lead to another one, when several overlays show captures. */
  private var rounds = 0

  /** Called for each sky before the frame that shows a change of the app. */
  fun onChange(sky: Sky) {
    toDraw += sky
    rounds = skies.count { it.snapshots.samplesCaptures }
  }

  /** Called when an overlay shows a new capture of [sky], which the captures of the others may contain. */
  fun onNewCaptureShown(sky: Sky) {
    if (--rounds > 0) toDraw += skies.filter { it !== sky }
  }

  /** Called when [sky] is drawn. */
  fun DrawScope.onDrawn(sky: Sky) {
    if (!toDraw.remove(sky)) return
    for (captured in skies) {
      val layer = captured.backgroundLayer ?: continue
      with(captured.snapshots) {
        captureAgain(layer, captured.recordedVersion) {
          captured.changes++
          Picture(captured, captured.changes, emptyMap())
        }
      }
    }
  }
}

/**
 * The skies that a layer of this one reaches, itself included, through overlays that draw the layer of another
 * sky.
 */
private fun Sky.reachedSkies(): MutableSet<Sky> {
  val reached = linkedSetOf(this)
  val open = ArrayDeque(listOf(this))
  while (open.isNotEmpty()) {
    val next = open.removeFirst()
    val inside = (next.recorder as? SkyRecorderNode)?.insiders ?: continue
    for (sky in inside.liveSkies(next)) if (reached.add(sky)) open += sky
  }
  return reached
}

/**
 * Finds the other skies whose layers contain what this node draws. A sky leaves out its glasses with their
 * content, but not one that is a layer in its recording.
 */
internal fun EffectNode.findSkiesAround(): Set<Sky> {
  val leftOutOf = mutableSetOf<Sky>()
  val around = LinkedHashSet<Sky>()
  traverseAncestors(SkyTreeKey) { ancestor: TraversableNode ->
    if (ancestor is SkyRecorderNode) {
      if (ancestor.recordedSky !in leftOutOf) around += ancestor.recordedSky
    } else if (ancestor is EffectNode) {
      if (!ancestor.isInOwnSky) ancestor.sky?.let(leftOutOf::add)
    }
    true
  }
  sky?.let(around::remove)
  return around
}

/** Whether the last recording of the own sky contains this node, which a glass in between can leave out too. */
internal fun EffectNode.isContainedInOwnSky(): Boolean {
  var isContained = isInOwnSky
  traverseAncestors(SkyTreeKey) { ancestor: TraversableNode ->
    if (ancestor is EffectNode && ancestor.sky === sky && !ancestor.isInOwnSky) isContained = false
    isContained && (ancestor as? SkyRecorderNode)?.recordedSky !== sky
  }
  return isContained
}

/** Whether [canvas] records another sky around this node, for a glass that shows that one. */
internal fun EffectNode.isRecordedInBetween(canvas: Canvas): Boolean {
  var isRecorded = false
  traverseAncestors(SkyTreeKey) { ancestor: TraversableNode ->
    if (ancestor is SkyRecorderNode) {
      val around = ancestor.recordedSky
      isRecorded = around !== sky && around.isCapturing && around.captureCanvas === canvas
    }
    !isRecorded
  }
  return isRecorded
}

/** The skies that would show each other if this node drew the layer of [sky], or `null` when none would. */
internal fun EffectNode.skiesInCircle(sky: Sky): MutableSet<Sky>? {
  if (skiesAround.isEmpty()) return null
  return sky.reachedSkies().takeIf { reached -> skiesAround.any { it in reached } }
}

/**
 * Whether drawing the layer of [sky] in this node would put a layer into itself, which no renderer comes back
 * from. That is so when the layer reaches a sky around this node. Puts those skies into a [SkyCircle] then.
 */
internal fun EffectNode.wouldCloseCircle(sky: Sky): Boolean {
  val reached = skiesInCircle(sky) ?: return false
  val returns = linkedSetOf(sky)
  for (holder in skiesAround) {
    if (holder in reached) (holder.recorder as? SkyRecorderNode)?.insiders?.addReturnsTo(returns)
  }
  reached += returns
  // Circles that share a sky are one. Otherwise each would take it from the other in every frame.
  for (other in reached.mapNotNullTo(LinkedHashSet()) { it.circle }) {
    other.skies.filterTo(reached) { it.recorder != null }
    other.returns.filterTo(returns) { it.recorder != null }
  }
  val circle = sky.circle?.takeIf { it.skies == reached && it.returns == returns }
    ?: SkyCircle(reached, returns)
  if (reached.any { it.circle !== circle }) circle.close()
  return true
}
