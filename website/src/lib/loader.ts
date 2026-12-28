import { readdir, readFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import type { Loader } from 'astro/loaders';
import { exampleHtml } from './exampleHtml.mjs';
import { exampleFolder } from './exampleList.mjs';
import { exampleCode, readExamples, replaceExamples } from './examples.mjs';
import { linkPages, outsideCode } from './markdown.mjs';
import { version } from './version.mjs';

/**
 * Loads the Markdown files of `content/`. The body of an entry is plain Markdown, where a line such as
 * `::example[BackdropBlur]` is the code of that example. In the HTML it is also the running example.
 */
export function pages(): Loader {
  return {
    name: 'pages',
    async load({ config, store, watcher, parseData, renderMarkdown }) {
      const folder = new URL('./content/', config.root);
      const root = config.base.replace(/\/$/, '');

      let latest = 0;
      async function loadAll() {
        const examples = readExamples(exampleFolder);
        const run = ++latest;
        const files = (await readdir(folder, { recursive: true })).filter((it) => it.endsWith('.md'));
        const entries = await Promise.all(
          files.map(async (file) => {
            const id = file.replaceAll('\\', '/').slice(0, -'.md'.length);
            const [, matter, text] = (await readFile(new URL(file, folder), 'utf8'))
              .replaceAll('\r\n', '\n')
              .replaceAll('{{version}}', version)
              .match(/^(---\n.*?\n---\n)(.*)$/s) ?? [];
            if (!matter) throw new Error(`${file} must start with front matter`);
            const withExamples = (show: typeof exampleCode) =>
              outsideCode(text.trim(), (part) => replaceExamples(part, examples, show));
            const body = withExamples(exampleCode);
            const html = linkPages(
              withExamples(exampleHtml),
              id,
              (page, hash) => `${root}/${page}/${hash}`,
              (file) => `${root}/${file}`,
            );
            const rendered = await renderMarkdown(matter + html, { fileURL: new URL(file, folder) });
            const data = await parseData({ id, data: rendered.metadata!.frontmatter! });
            return { id, data, body, rendered };
          }),
        );
        if (run !== latest) return; // A newer change is already being read.
        store.clear();
        for (const entry of entries) store.set(entry);
      }

      await loadAll();
      const watched = [fileURLToPath(folder), exampleFolder];
      watcher?.add(watched);
      watcher?.on('all', (_, changed) => {
        if (watched.some((it) => changed.startsWith(it))) void loadAll();
      });
    },
  };
}
