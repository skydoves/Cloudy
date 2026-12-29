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
package stage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import examples.exampleList
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.configureWebResources

/** Whether an example may move by itself. False off the screen, and with reduced motion. */
val LocalMoving = compositionLocalOf { true }

private val stages = mutableMapOf<String, Props>()

/**
 * Gives the page `CloudyExamples.mount(id, name)` and `CloudyExamples.set(id, key, value)`, where `id` is
 * the element to draw in. The keys `paused` and `still` stop the motion. The element gets a
 * `example-ready` event once the example is on the screen. The name `Bands` is the site's own [Bands].
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalResourceApi::class)
fun main() {
  configureWebResources { resourcePathMapping { path -> filesFolder() + path } }
  expose(
    mount = { id, name ->
      val example: @Composable (Props) -> Unit = when (name) {
        "Bands" -> { props -> Bands(props) }
        "Landscape" -> { props -> Landscape(props) }
        else -> requireNotNull(exampleList[name]) { "There is no example '$name'" }
      }
      val props = stages.getOrPut(id, ::Props)
      ComposeViewport(viewportContainerId = id) {
        val moving = props.text("paused") != "true" && props.text("still") != "true"
        CompositionLocalProvider(LocalMoving provides moving) { example(props) }
        Ready(id)
      }
    },
    set = { id, key, value -> stages.getOrPut(id, ::Props)[key] = value },
  )
}

@Composable
private fun Ready(id: String) {
  LaunchedEffect(id) {
    // The second frame starts after the first one is drawn.
    repeat(2) { withFrameNanos {} }
    dispatchReady(id)
  }
}

/** The folder of the script, which is not the folder of the page. */
@OptIn(ExperimentalWasmJsInterop::class)
private fun filesFolder(): String =
  js("new URL('.', document.querySelector('script[src$=\"/examples.js\"]').src).href")

@OptIn(ExperimentalWasmJsInterop::class)
private fun expose(mount: (String, String) -> Unit, set: (String, String, String) -> Unit): Unit =
  js(
    """{
      globalThis.CloudyExamples = { mount, set };
      globalThis.dispatchEvent(new Event('examples-loaded'));
    }""",
  )

@OptIn(ExperimentalWasmJsInterop::class)
private fun dispatchReady(id: String): Unit =
  js("document.getElementById(id)?.dispatchEvent(new Event('example-ready', { bubbles: true }))")
