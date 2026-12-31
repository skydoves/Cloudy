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
const buildVersion = parseVersion(
  readFileSync(
    join(process.cwd(), '../buildSrc/src/main/kotlin/com/skydoves/cloudy/Configuration.kt'),
    'utf8',
  ),
);

export function installation(buildVersion) {
  if (buildVersion !== '1.0.0-alpha01') return { version: buildVersion };
  return {
    version: 'VERSION',
    notice:
      'Release preview. VERSION stands for the next release, which is not on Maven Central yet. ' +
      'The examples use Dp for blur radii. Cloudy 1.0.0-alpha01 takes integer pixels and has no cloudy-shaders package.',
  };
}

const install = installation(buildVersion);
export const version = install.version;
export const notice = version === '1.0.0'
  ? 'Release preview. Cloudy 1.0.0 is not on Maven Central yet. Use the 1.0.0 dependencies only after publication.'
  : install.notice;
