# Live examples of the documentation

> The site does not show examples yet. Until #252 is merged, only the tests read them.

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
- `Covers`, `PlayerBar` and `LocalMoving` in `stage/` are for all examples. Stop your own motion when `LocalMoving` is false.

`./gradlew :docs-examples:wasmJsBrowserDistribution` builds all of them into `build/dist/wasmJs/productionExecutable`.
