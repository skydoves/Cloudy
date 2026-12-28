# Render an effect to a picture

Compose for desktop draws every Cloudy effect without a window or a device. It runs the same shader source as iOS and
web, and a DSL shader is the same on Android 13 and later.

In a module with a `jvm` target, add this to that target's tests, with `implementation(compose.desktop.currentOs)` as a
test dependency. In an Android-only project, make a throwaway Gradle project outside of the repository with
`kotlin("multiplatform")`, the two Compose plugins and a `jvm()` target, add the same Cloudy version, and copy the shader
file into it.

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import java.io.File

/** Draws [content] at density 2 and writes the last frame to [file]. */
fun renderPng(file: File, width: Int = 600, height: Int = 600, content: @Composable () -> Unit) {
  ImageComposeScene(width, height, Density(2f), content = content).use { scene ->
    // A backdrop is captured on the first frames.
    repeat(4) { frame -> scene.render(frame * 16_000_000L).close() }
    scene.render(64_000_000L).use { image -> file.writeBytes(checkNotNull(image.encodeToData()).bytes) }
  }
}
```

1. Draw a background with detail, such as stripes or a checkerboard. A flat color hides blur and refraction.
2. Write one picture with the effect and one without it, then open both. If they are equal, the effect did not run.
3. Change a uniform and render again. If the picture stays the same, the shader does not read it.
4. For a shader that uses `mirageTime`, pass `clock = MirageClock.Fixed(1f)` to `mirage`.

This does not show what Android 12L and earlier draw. Check those on an emulator with API 30, or say that you did not.
