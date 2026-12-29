import { readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';
import { exampleFolder } from './exampleList.mjs';

const folder = join(exampleFolder, '../landscapes');

export const landscapes = readdirSync(folder)
  .filter(file => file.endsWith('.kt'))
  .sort()
  .map(file => {
    const source = readFileSync(join(folder, file), 'utf8');
    const name = file.slice(0, -3);
    const title = source.match(/^\/\/ title: (.+)$/m)?.[1];
    const about = source.match(/^\/\/ about: (.+)$/m)?.[1];
    if (!title || !about) throw new Error(`Missing title or description in ${file}`);
    return { name, title, about, query: `?landscape=${name}` };
  });
