import { readFileSync } from 'node:fs';
import { join } from 'node:path';

/** Reads the version that the library is built with, so that the pages cannot name another one. */
export function parseVersion(source) {
  const read = (name) => source.match(new RegExp(`const val ${name} = "?([^"\\r\\n]*)"?`))?.[1];
  const parts = ['majorVersion', 'minorVersion', 'patchVersion'].map(read);
  const preRelease = read('preRelease');
  if (parts.includes(undefined) || preRelease === undefined) {
    throw new Error('Configuration.kt no longer has the version in the form that the site reads');
  }
  return parts.join('.') + preRelease;
}

// Astro runs in website/, and moves this file into its output, so the path starts from the former.
export const version = parseVersion(
  readFileSync(
    join(process.cwd(), '../buildSrc/src/main/kotlin/com/skydoves/cloudy/Configuration.kt'),
    'utf8',
  ),
);

/** A note for every page while the pages describe names that the released version does not have. */
export const notice =
  version === '1.0.0-alpha01'
    ? 'Not released yet: these pages describe the version after 1.0.0-alpha01. That version takes lengths in pixels and has other names, which are listed in Migrate from 1.0.0-alpha01.'
    : undefined;
