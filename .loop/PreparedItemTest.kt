@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.skydoves.cloudy

import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListPrefetchScope
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.layout.NestedPrefetchScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/** Whether a glass that is attached but not placed keeps a still screen drawing. */
internal class PreparedItemTest {

  private val sky = Sky()
  private var changed by mutableStateOf(false)

  private var top = 0
  private val redraws = AtomicInteger()
  private val unplaced = AtomicInteger()
  private val unplacedGlasses = java.util.Collections.synchronizedSet(mutableSetOf<Any>())

  private fun watchRedraws() {
    val find = Class.forName("androidx.compose.ui.node.DelegatableNodeKt").methods.first { it.name == "requireLayoutNode" }
    GlassLog.onRedraw = { node ->
      redraws.incrementAndGet()
      val layoutNode = find.invoke(null, node)!!
      if (layoutNode.javaClass.getMethod("isPlaced").invoke(layoutNode) == false) {
        unplaced.incrementAndGet()
        unplacedGlasses += node
      }
    }
  }
  private var scrolled = ""

  /** A finger that drags the list up by 90 dp in 400 ms. */
  private fun swipe() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val dp = instrumentation.targetContext.resources.displayMetrics.density
    val x = (100 * dp).toInt()
    val from = top + (150 * dp).toInt()
    val to = top + (60 * dp).toInt()
    instrumentation.uiAutomation.executeShellCommand("input swipe $x $from $x $to 400").use { result ->
      android.os.ParcelFileDescriptor.AutoCloseInputStream(result).readBytes()
    }
  }

  private fun count(change: () -> Unit, finger: Boolean = false, content: @Composable () -> Unit) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val frames = AtomicInteger()
    watchRedraws()
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      scenario.onActivity {
        it.window.addOnFrameMetricsAvailableListener(
          Window.OnFrameMetricsAvailableListener { _, _: FrameMetrics, _ -> frames.incrementAndGet() },
          android.os.Handler(android.os.Looper.getMainLooper()),
        )
        it.setContentView(ComposeView(it).apply { setContent(content) })
      }
      Thread.sleep(2_000)
      scenario.onActivity {
        val at = IntArray(2)
        it.findViewById<android.view.View>(android.R.id.content).getLocationOnScreen(at)
        top = at[1]
      }
      if (finger) swipe()
      instrumentation.runOnMainSync(change)
      Thread.sleep(3_000)
      redraws.set(0)
      unplaced.set(0)
      unplacedGlasses.clear()
      val counts = List(5) {
        val before = frames.get()
        val versions = sky.contentVersion
        Thread.sleep(1_000)
        "${frames.get() - before}/${sky.contentVersion - versions}"
      }
      android.util.Log.i("StateLoop", "refreshes/reports: frames/refreshes in each second: $counts $scrolled redraws=$redraws ofUnplaced=$unplaced unplacedGlasses=${unplacedGlasses.size}")
      // A screen that never rests would not close.
      scenario.onActivity { it.setContentView(android.view.View(it)) }
    }
  }

  @Composable
  private fun GlassItem() = Box(
    Modifier.fillMaxWidth().height(40.dp).cloudy(sky = sky, radius = 10.dp, fallback = BlurFallback.CpuBlur),
  )

  private fun list(state: LazyListState, then: () -> Unit = {}) = count({
    repeat(12) { state.dispatchRawDelta(60f) }
    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(then, 1_000)
  }) {
    Box(Modifier.size(200.dp).sky(sky).background(Color.Gray)) {
      LazyColumn(Modifier.size(200.dp), state = state) { items(200) { GlassItem() } }
    }
  }

  @Test
  fun scrolledList() = list(LazyListState())

  /** A finger refreshed the captures before #256 as well. */
  @Test
  fun listScrolledByAFinger() = fingerList(LazyListState())

  @Test
  fun listThatPreparesNothingScrolledByAFinger() = fingerList(LazyListState(prefetchStrategy = NoPrefetch))

  private fun fingerList(state: LazyListState) = count(
    { scrolled = "at ${state.firstVisibleItemIndex}+${state.firstVisibleItemScrollOffset}" },
    finger = true,
  ) {
    Box(Modifier.size(200.dp).sky(sky).background(Color.Gray)) {
      LazyColumn(Modifier.size(200.dp), state = state) { items(200) { GlassItem() } }
    }
  }

  /** Before #256 a scroll from code refreshed nothing. This refresh is what the loop would start from. */
  @Test
  fun scrolledListThenInvalidate() = list(LazyListState()) { sky.invalidate() }

  @Test
  fun scrolledListThatPreparesNothingThenInvalidate() = list(LazyListState(prefetchStrategy = NoPrefetch)) { sky.invalidate() }

  @Test
  fun control_unscrolledListThenInvalidate() = count({ sky.invalidate() }) {
    Box(Modifier.size(200.dp).sky(sky).background(Color.Gray)) {
      LazyColumn(Modifier.size(200.dp)) { items(200) { GlassItem() } }
    }
  }

  /** The same without the item that the list prepares ahead. */
  @Test
  fun scrolledListThatPreparesNothing() = list(LazyListState(prefetchStrategy = NoPrefetch))

  /** No list and no scroll: two glasses under a layer. The second one is measured, and placed or not. */
  private fun twoGlasses(placed: Boolean, clips: Boolean = false, second: Modifier = Modifier.graphicsLayer(), then: () -> Unit = {}) = count({
    changed = true
    then()
  }) {
    Box(Modifier.size(200.dp).sky(sky).background(Color.Gray)) {
      Layout(
        {
          Box(Modifier.graphicsLayer()) { GlassItem() }
          Box(second) { GlassItem() }
        },
        Modifier.size(200.dp).graphicsLayer().then(if (clips) Modifier.clipToBounds() else Modifier)
          .drawBehind { drawRect(if (changed) Color.White else Color.Gray) },
      ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        layout(constraints.maxWidth, constraints.maxHeight) {
          placeables[0].place(0, 0)
          if (placed) placeables[1].place(0, 200)
        }
      }
    }
  }

  @Test
  fun glassThatIsNotPlaced() = twoGlasses(placed = false)

  @Test
  fun glassThatIsNotPlacedThenInvalidate() = twoGlasses(placed = false) { sky.invalidate() }

  /** Placed, but its parent does not draw it, and no layer lies between them. */
  /** One more layer between the sky and the glasses. */
  @Test
  fun glassThatIsNotPlacedBelowOneMoreLayer() = twoGlasses(placed = false, clips = true) { sky.invalidate() }

  @Test
  fun control_bothGlassesArePlacedThenInvalidate() = twoGlasses(placed = true) { sky.invalidate() }

  @Test
  fun glassThatItsParentDoesNotDraw() = twoGlasses(placed = true, second = Modifier.drawWithContent { }) { sky.invalidate() }

  @Test
  fun control_bothGlassesArePlaced() = twoGlasses(placed = true)

  private object NoPrefetch : LazyListPrefetchStrategy {
    override fun LazyListPrefetchScope.onScroll(delta: Float, layoutInfo: LazyListLayoutInfo) = Unit
    override fun LazyListPrefetchScope.onVisibleItemsUpdated(layoutInfo: LazyListLayoutInfo) = Unit
    override fun NestedPrefetchScope.onNestedPrefetch(firstVisibleItemIndex: Int) = Unit
  }
}
