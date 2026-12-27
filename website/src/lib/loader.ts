import { readdir, readFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import type { Loader } from 'astro/loaders';
import { linkPages } from './markdown.mjs';
import { version } from './version.mjs';

/**
 * Loads the Markdown files of `content/`. The body of an entry is Markdown for every reader, and the
 * HTML is rendered from it, so the two cannot differ.
 */
export function pages(): Loader {
  return {
    name: 'pages',
    async load({ config, store, watcher, parseData, renderMarkdown }) {
      const folder = new URL('./content/', config.root);
      const root = config.base.replace(/\/$/, '');

      let latest = 0;
      async function loadAll() {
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
            const body = text.trim();
            const html = linkPages(body, id, (page, hash) => `${root}/${page}/${hash}`);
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
      const path = fileURLToPath(folder);
      watcher?.add(path);
      watcher?.on('all', (_, changed) => {
        if (changed.startsWith(path)) void loadAll();
      });
    },
  };
}
