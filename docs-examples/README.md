# Live examples of the documentation

To add an example:

1. Add `src/wasmJsMain/kotlin/examples/Name.kt` in `package examples`, with `@Composable fun Name(props: Props)`.
2. Write `::example[Name]` on a line of its own in a page.

There is no list to update. A wrong name fails the build of the site.

- The page shows the code between `// docs:start` and `// docs:end`. A file can have more than one such part.
- Each value from `props` becomes a control. The code on the page shows its current value in the place of the call:

  ```kotlin
  radius = props.number("radius", 14f, 0f..40f).dp, // the page shows: radius = 14.dp,
  ```

  Write the arguments as literals, because the site reads them from the source. A key has only letters, digits and `_`.
- A color is `props.color("shadow", 0xFF1B1B3A)`, opaque and in capitals. The page shows `Color(0xFF1B1B3A)`.
- The page also lists the imports of the file, without those from `stage`.
- Examples of one page share the values that have the same key.
- `Covers`, `PlayerBar` and `LocalMoving` in `stage/` are for all examples. Stop your own motion when `LocalMoving` is false.

`./gradlew :docs-examples:wasmJsBrowserDistribution` builds all of them into `build/dist/wasmJs/productionExecutable`.

## The other code in the pages

Kotlin code that is written in a page is compiled too, by `./gradlew :docs-examples:compileTestKotlinWasmJs`, which is part of `build`. An error names the page and the line.

- `src/wasmJsTest/kotlin/snippets` has what the code takes from the app around it, such as `sky` or `posters`.
- `src/desktopTest/kotlin/pictures` draws the pictures in `website/public/pictures` with the code of the page, and fails when a picture shows other code. `./gradlew :docs-examples:desktopTest -PrecordPictures` draws them again.
- Write a word after `kotlin` for code that is something else: `signature` for declarations of the library, which must match its source, `gradle` for a build script, and `old` for code of an earlier version.
