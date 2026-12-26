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
@file:OptIn(ExperimentalWasmJsInterop::class)

package demo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateList
import kotlinx.browser.window
import org.w3c.dom.events.Event

/**
 * Keeps one browser history entry per [backStack] entry, so the browser's back button returns to the
 * previous screen instead of leaving the page.
 */
@Composable
internal fun BrowserHistoryEffect(backStack: SnapshotStateList<Route>) {
  DisposableEffect(backStack) {
    val onPopState: (Event) -> Unit = {
      val depth = historyDepth()
      while (backStack.size > depth) backStack.removeAt(backStack.lastIndex)
      // Popped screens are gone, so undo a browser "forward" that points past the back stack.
      if (depth > backStack.size) window.history.go(backStack.size - depth)
    }
    window.addEventListener("popstate", onPopState)
    onDispose { window.removeEventListener("popstate", onPopState) }
  }

  LaunchedEffect(backStack) {
    snapshotFlow { backStack.size }.collect { size ->
      val depth = historyDepth()
      if (size < depth) window.history.go(size - depth)
      for (entry in depth + 1..size) window.history.pushState(entry.toJsNumber(), "")
    }
  }
}

/** The back stack size stored in the current history entry; the entry the page loaded with has none. */
private fun historyDepth(): Int = (window.history.state as? JsNumber)?.toInt() ?: 1
