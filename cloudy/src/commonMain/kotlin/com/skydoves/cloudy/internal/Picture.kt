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

import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.traverseAncestors
import com.skydoves.cloudy.Sky

/**
 * What a capture of a sky or a blur of some content shows: its [source] with all changes of its own up to
 * [number], and what the overlays [inside] it showed at that moment.
 *
 * Two of them are equal when they show the same. So whoever shows a picture knows whether a newer one
 * differs in anything, however deep inside, and whether that is slow or fast to arrive there.
 */
internal class Picture(val source: Any, val number: Long, val inside: Map<Any, Shown>) {

  /** Every source in here, itself included. */
  private val sources: Set<Any> = buildSet {
    add(source)
    inside.values.forEach { shown -> shown.picture?.let { addAll(it.sources) } }
  }

  /**
   * This picture as [source] sees it, which leaves out its own pictures. Two skies that show each other
   * would never come to rest otherwise: each capture of the one shows an older capture of itself.
   */
  fun without(source: Any): Picture {
    if (source !in sources) return this
    val known = without
    if (known != null && known.first === source) return known.second
    return Picture(this.source, number, inside.without(source)).also { without = source to it }
  }

  // A list of glasses holds the same picture many times, and so does each picture in it. Remembering the last
  // answer keeps the work at one look per picture instead of one per way to it.
  private var without: Pair<Any, Picture>? = null
  private var sameAs: Picture? = null
  private val hash by lazy(LazyThreadSafetyMode.NONE) {
    31 * (31 * source.hashCode() + number.hashCode()) + inside.hashCode()
  }

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is Picture || source !== other.source || number != other.number) return false
    if (sameAs === other) return true
    if (hash != other.hash || inside != other.inside) return false
    sameAs = other
    return true
  }

  override fun hashCode(): Int = hash
}

internal fun Map<Any, Shown>.without(source: Any): Map<Any, Shown> = mapValues { (_, shown) ->
  when {
    shown.picture == null -> shown
    shown.picture.source === source -> Shown.OwnPicture
    else -> shown.copy(picture = shown.picture.without(source))
  }
}

/**
 * What an overlay, or blurred content, shows on the screen: a [picture], in a [form]. The form tells two
 * results from the same picture apart, such as the blurs of two radii. It is only needed where a result
 * arrives later than the change it is made for: everything else about an overlay is what the app draws.
 */
internal data class Shown(val picture: Picture?, val form: Any? = null) {
  companion object {
    /** No picture at all, only what the app draws there. */
    val Nothing = Shown(null)

    /** Stands for a picture in itself, see [Picture.without]. */
    val OwnPicture = Shown(null, "own picture")
  }
}

/** A sky or blurred content, whose pictures contain those of the overlays inside it. */
internal interface PictureHolder {
  val insiders: Insiders

  /** Called when an overlay inside shows another picture than before. May be called while drawing. */
  fun onPictureInside()
}

/** The overlays inside a [PictureHolder] that were drawn, with the skies whose captures leave them out. */
internal class Insiders {
  private val nodes = LinkedHashMap<EffectNode, Set<Sky>>()

  fun add(node: EffectNode, leftOutOf: Set<Sky>) {
    nodes[node] = leftOutOf
  }

  fun remove(node: EffectNode) {
    nodes.remove(node)
  }

  /** The skies whose layers the overlays draw, rather than a capture of them. */
  fun liveSkies(): List<Sky> = nodes.keys.mapNotNull { it.liveSky }

  /** What they show now, for a picture of [source]. */
  fun pictures(source: Any): Map<Any, Shown> {
    if (nodes.isEmpty()) return emptyMap()
    val shown = LinkedHashMap<Any, Shown>()
    for ((node, leftOutOf) in nodes) {
      if (source !in leftOutOf) node.shown?.let { shown[node.pictureKey] = it }
    }
    return shown.without(source)
  }
}

/** Groups the skies and the effects of a tree, so that one walk finds both in their order. */
internal object SkyTreeKey

/**
 * Finds whose pictures show what this node draws, from the inside out, with the skies that leave it out: its
 * own, and those of the overlays around it, whose content is no part of the backdrop either. Beyond blurred
 * content nobody sees more of it than the blur does.
 */
internal fun EffectNode.pictureHolders(): Map<PictureHolder, Set<Sky>> {
  val leftOutOf = LinkedHashSet<Sky>()
  sky?.let(leftOutOf::add)
  val holders = LinkedHashMap<PictureHolder, Set<Sky>>()
  traverseAncestors(SkyTreeKey) { ancestor: TraversableNode ->
    when (ancestor) {
      is EffectNode -> {
        ancestor.sky?.let(leftOutOf::add)
        if (ancestor.holdsContent) holders[ancestor] = emptySet()
        !ancestor.holdsContent
      }

      is SkyRecorderNode -> {
        holders[ancestor] = leftOutOf.toSet()
        true
      }

      else -> true
    }
  }
  return holders
}

/**
 * The skies that a layer of this one reaches, itself included, through overlays that draw the layer of another
 * sky.
 */
private fun Sky.reachedSkies(): Set<Sky> {
  val reached = linkedSetOf(this)
  val open = ArrayDeque(listOf(this))
  while (open.isNotEmpty()) {
    val inside = (open.removeFirst().recorder as? SkyRecorderNode)?.insiders ?: continue
    for (sky in inside.liveSkies()) if (reached.add(sky)) open += sky
  }
  return reached
}

/**
 * Whether drawing the layer of [sky] in this node would put a layer into itself, which no renderer comes back
 * from. That is so when the layer reaches a sky that this node is in the backdrop of. Marks the skies of the
 * circle, see [Sky.isInCircle].
 */
internal fun EffectNode.wouldCloseCircle(sky: Sky): Boolean {
  val around = LinkedHashSet<Sky>()
  for ((holder, leftOutOf) in pictureHolders()) {
    val holding = (holder as? SkyRecorderNode)?.recordedSky ?: continue
    if (holding !in leftOutOf) around += holding
  }
  if (around.isEmpty()) return false
  val reached = sky.reachedSkies()
  if (around.none { it in reached }) return false
  // Some of them may only be reached from the circle. They cost a recording more with a change.
  for (other in reached) other.isInCircle = true
  return true
}
