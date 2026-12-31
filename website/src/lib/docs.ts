import { getCollection, type CollectionEntry } from 'astro:content';
import { landscapes } from './landscapes.mjs';
import { linkPages } from './markdown.mjs';
import { notice, version } from './version.mjs';

export type Doc = CollectionEntry<'docs'>;

export const sections = ['Start', 'Effects', 'Shaders', 'Reference'] as const;

const root = import.meta.env.BASE_URL.replace(/\/$/, '');

/** The path of a page or a file, for links in HTML. */
export const path = (to: string) => `${root}/${to}`;

/** The full address, for files that a tool can read away from the site. */
export const address = (to: string) => new URL(path(to), import.meta.env.SITE).href;

export async function allDocs(): Promise<Doc[]> {
  const docs = await getCollection('docs');
  return docs.sort(
    (a, b) =>
      sections.indexOf(a.data.section) - sections.indexOf(b.data.section) ||
      a.data.order - b.data.order,
  );
}

/** A page as one Markdown document. */
export function markdown(doc: Doc): string {
  const { title, summary, symbol, status } = doc.data;
  const facts = [
    symbol && `API: \`${symbol}\``,
    status && `Status: ${status}`,
    `Page: ${address(`${doc.id}/`)}`,
  ];
  const page = (id: string, hash: string) => {
    if (id === 'shaders/landscapes' && hash) {
      const work = landscapes.find(({ name }) => hash === `#${name}`);
      if (work) return address(`${id}/${work.query}`);
    }
    return address(`${id}.md${hash}`);
  };
  let body = linkPages(doc.body!, doc.id, page, address);
  if (doc.id === 'shaders/landscapes') {
    body += '\n\n' + landscapes.map(({ title, query, about }) =>
      `- [${title}](${address(`${doc.id}/${query}`)}) — ${about}`
    ).join('\n');
  }
  return `${[`# ${title}`, `> ${summary}`, facts.filter(Boolean).join('  \n'), notice, body]
    .filter(Boolean)
    .join('\n\n')}\n`;
}

/** The index of all pages, in the form that https://llmstxt.org describes. */
export async function index(): Promise<string> {
  const docs = await allDocs();
  const lists = sections.map((section) => {
    const links = docs
      .filter((doc) => doc.data.section === section)
      .map(({ id, data }) => `- [${data.title}](${address(`${id}.md`)}): ${data.summary}`);
    return `## ${section}\n\n${links.join('\n')}`;
  });
  return `${[
    '# Cloudy',
    '> Blur, liquid glass and shader effects for Compose Multiplatform.',
    notice,
    [
      `- Dependency: \`com.github.skydoves:cloudy:${version}\`. Package: \`com.skydoves.cloudy\`.`,
      "- `Modifier.cloudy(radius)` blurs a composable's own content. `Modifier.cloudy(sky)` blurs what is behind it.",
      '- Radii and lens sizes are in `Dp`. `lensCenter` is in pixels.',
      `- All pages in one file: ${address('llms-full.txt')}`,
    ].join('\n'),
    ...lists,
  ]
    .filter(Boolean)
    .join('\n\n')}\n`;
}
