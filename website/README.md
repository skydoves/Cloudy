# Cloudy documentation site

The pages are the Markdown files in `content/`. One build turns each file into two pages, `…/page/` for people and `…/page.md` for tools. It also writes `llms.txt`, an index of the pages, and `llms-full.txt`, all pages in one file.

```shell
npm ci
npm run dev    # http://localhost:4321/Cloudy/
npm run check  # tests, build, and every link in the output
```

- Link to another page with its file: `[Backdrop blur](../effects/backdrop-blur.md#shape)`. A link to a missing page or heading fails `npm run check`.
- Write `{{version}}` for the version of Cloudy. It comes from `Configuration.kt`.
- `src/lib/version.mjs` has the note that the pages describe an unreleased version. It goes away when `Configuration.kt` has that version.

The site is not published yet. `docs/` is the site that is online.
