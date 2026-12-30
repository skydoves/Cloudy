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
package docs.screen

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import docs.component.CodeBlock
import docs.component.VersionNotice
import docs.theme.DocsTheme

@Composable
fun GettingStartedScreen() {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(32.dp),
  ) {
    Text(
      text = "Getting Started",
      style = DocsTheme.typography.h1,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(16.dp))

    Text(
      text = "Cloudy is a Compose Multiplatform surface effects library. It ships four " +
        "modifiers you can mix and match: Modifier.cloudy() for blur (your own content, " +
        "or the content behind you), Modifier.liquidGlass() for a refractive glass lens, " +
        "and Modifier.mirage { } for an open shader-effect pipeline.",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(32.dp))

    VersionNotice()

    Spacer(modifier = Modifier.height(32.dp))

    // Basic Usage
    Text(
      text = "Basic Usage",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(16.dp))

    Text(
      text = "Apply a blur effect to any composable using the cloudy() modifier:",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        Box(
          modifier = Modifier
            .size(200.dp)
            .cloudy(radius = 6.dp)
        ) {
          Image(
            painter = painterResource(Res.drawable.image),
            contentDescription = null,
          )
        }
      """,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // Background Blur
    Text(
      text = "Background Blur",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(16.dp))

    Text(
      text = "Create backdrop blur effects by blurring the background content behind a composable:",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        val sky = rememberSky()

        Box(modifier = Modifier.sky(sky)) {
          // Background content
          Image(
            painter = painterResource(Res.drawable.background),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
          )

          // Card with blurred background
          Card(
            modifier = Modifier
              .align(Alignment.Center)
              .cloudy(sky = sky, radius = 10.dp),
            // An opaque card would hide the blur, which is behind its content
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
          ) {
            Text("Blurred Background Card")
          }
        }
      """,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // State Handling
    Text(
      text = "State Handling",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(16.dp))

    Text(
      text = "Track the blur processing state using the onStateChanged callback:",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        Modifier.cloudy(
          radius = 6.dp,
          onStateChanged = { state ->
            when (state) {
              is CloudyState.Success.Applied -> {
                // GPU blur applied (Android 31+, iOS, etc.)
              }
              is CloudyState.Success.Captured -> {
                // CPU blur with bitmap (Android 30-)
                val bitmap = state.bitmap
              }
              is CloudyState.Success.ColorOverlay -> {
                // Only Modifier.cloudy(sky = ...) reports this (Android 30-)
              }
              is CloudyState.Loading -> {
                // Blur processing in progress
              }
              is CloudyState.Error -> {
                // Handle error: state.throwable
              }
              CloudyState.Idle -> {
                // Initial state
              }
              else -> {
                // A state added in a later version
              }
            }
          }
        )
      """,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // Liquid Glass
    Text(
      text = "Liquid Glass",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(16.dp))

    Text(
      text = "Add a realistic glass lens with refraction and chromatic dispersion. " +
        "It is independent of Modifier.cloudy() — combine both for blurred content " +
        "seen through a glass lens:",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        var lensCenter by remember { mutableStateOf(Offset(100f, 100f)) }

        Box(
          modifier = Modifier
            .cloudy(radius = 6.dp) // Optional: combine with Cloudy blur
            .liquidGlass(lensCenter = lensCenter)
        ) {
          Image(painter = painterResource(Res.drawable.photo), contentDescription = null)
        }
      """,
    )

    Spacer(modifier = Modifier.height(12.dp))

    Text(
      text = "See the Modifier.liquidGlass() reference for the full parameter set and " +
        "motion-driven light sources.",
      style = DocsTheme.typography.bodySmall,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // Mirage
    Text(
      text = "Mirage",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(16.dp))

    Text(
      text =
      "Apply an open shader-effect pipeline through Modifier.mirage { }. The " +
        "cloudy-shaders package has ready-made shaders, and you can write your own with no " +
        "library change. Mirage is experimental — opt in with @OptIn(ExperimentalMirage::class):",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        @OptIn(ExperimentalMirage::class)
        @Composable
        fun Poster() {
          Box(
            modifier = Modifier.mirage {
              filter(CloudyTextures.Duotone) // From the cloudy-shaders package
            },
          ) {
            Image(painter = painterResource(Res.drawable.photo), contentDescription = null)
          }
        }
      """,
    )

    Spacer(modifier = Modifier.height(12.dp))

    Text(
      text = "See the Mirage reference for the ready-made shaders and how to author " +
        "your own shader.",
      style = DocsTheme.typography.bodySmall,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(48.dp))
  }
}
