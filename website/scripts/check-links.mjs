// Checks every link in the built site: pages, headings, files, and the links in the Markdown output.
// With --external it also requests the links to other sites.
import { existsSync, readdirSync, readFileSync, statSync } from 'node:fs';
import { join } from 'node:path';
import { outsideCode } from '../src/lib/markdown.mjs';

const dist = 'dist';
const site = 'https://skydoves.github.io';
const base = '/Cloudy/';
const errors = [];
const external = new Set();
let count = 0;

const files = readdirSync(dist, { recursive: true }).filter((it) => statSync(join(dist, it)).isFile());
const read = (file) => readFileSync(join(dist, file), 'utf8');
const anchors = new Map();

function anchorsOf(file) {
  if (!anchors.has(file)) {
    const html = read(file.endsWith('.md') ? file.replace(/\.md$/, '/index.html') : file);
    anchors.set(file, new Set([...html.matchAll(/\sid="([^"]+)"/g)].map((it) => it[1])));
  }
  return anchors.get(file);
}

function check(from, link) {
  const address = new URL(link.replaceAll('&amp;', '&'), new URL(base + from.replace(/index\.html$/, ''), site));
  if (address.origin !== site || !address.pathname.startsWith(base)) {
    if (address.protocol.startsWith('http')) external.add(address.href.split('#')[0]);
    return;
  }
  count++;
  let file = decodeURI(address.pathname.slice(base.length));
  if (file === '' || file.endsWith('/')) file += 'index.html';
  if (!existsSync(join(dist, file)) || !statSync(join(dist, file)).isFile()) {
    errors.push(`${from}: no page at ${link}`);
  } else if (address.hash && !anchorsOf(file).has(decodeURIComponent(address.hash.slice(1)))) {
    errors.push(`${from}: no heading at ${link}`);
  }
}

for (const file of files) {
  if (file.endsWith('.html')) {
    for (const [, link] of read(file).matchAll(/\s(?:href|src)="([^"]*)"/g)) check(file, link);
  } else if (/\.(md|txt)$/.test(file)) {
    const from = file.replace(/\.md$/, '/index.html');
    outsideCode(read(file), (text) => {
      for (const [, link] of text.matchAll(/\]\(([^)\s]+)\)/g)) check(from, link);
      return text;
    });
  }
}

const pages = files.filter((it) => it.endsWith('/index.html'));
for (const page of pages) {
  const markdown = page.replace('/index.html', '.md');
  if (!files.includes(markdown)) errors.push(`${page}: no ${markdown}`);
  if (!read('llms.txt').includes(`${base}${markdown}`)) errors.push(`llms.txt: no ${markdown}`);
}

if (process.argv.includes('--external')) {
  await Promise.all(
    [...external].map(async (link) => {
      const response = await fetch(link, { redirect: 'follow' }).catch((error) => error);
      if (!response.ok) errors.push(`${link}: ${response.status ?? response.message}`);
    }),
  );
}

for (const error of errors) console.error(error);
console.log(`${count} links on ${pages.length + 1} pages, ${external.size} to other sites, ${errors.length} broken`);
process.exitCode = errors.length ? 1 : 0;
