# Cloudy documentation site

The pages are the Markdown files in `content/`. One build turns each file into two pages, `…/page/` for people and `…/page.md` for tools. It also writes `llms.txt`, an index of the pages, and `llms-full.txt`, all pages in one file.

```shell
npm ci
(cd .. && ./gradlew :docs-examples:wasmJsBrowserDistribution)
npm run examples  # copies the live examples into the site
npm run dev    # http://localhost:4321/Cloudy/
npm run check  # tests, build, and every link in the output
```

- Link to another page with its file: `[Backdrop blur](../effects/backdrop-blur.md#shape)`. A link to a missing page or heading fails `npm run check`.
- Write `::example[BackdropBlur]` on a line of its own for a live example with its code and controls. To add one, see [docs-examples](../docs-examples/README.md).
- Add a picture with its file: `![What it shows](../../public/pictures/texture.png)`.
- Write `{{version}}` for the version of Cloudy. It comes from `Configuration.kt`. While that file names 1.0.0-alpha01, the site shows the placeholder `VERSION` because the examples require the next release.
- Keep the 1.0.0 preview notice in `src/lib/version.mjs` until both `cloudy` and `cloudy-shaders` are available on Maven Central. Then remove the notice and update its test in `test/markdown.test.mjs`.

`src/lib/bands.ts` has the four lines of code of the first screen, which are also the menu and the heading of the pages. `docs-examples` draws them in `Bands.kt`.

`.github/workflows/docs.yml` publishes the site at https://skydoves.github.io/Cloudy/ on every push to `main` that changes it or the library. `docs/` is the previous site, which is no longer published.
