import assert from 'node:assert/strict';
import { test } from 'node:test';
import { linkPages, outsideCode } from '../src/lib/markdown.mjs';
import { installation, notice, parseVersion, version } from '../src/lib/version.mjs';

const href = (id, hash) => `/${id}/${hash}`;

test('links to other pages are resolved from the file they are in', () => {
  assert.equal(linkPages('[a](../b/c.md#d) [e](f.md)', 'x/y', href), '[a](/b/c/#d) [e](/x/f/)');
});

test('links to headings of the page get its address', () => {
  assert.equal(linkPages('[a](#b)', 'x/y', href), '[a](/x/y/#b)');
});

test('pictures are files of the site', () => {
  const shown = (source) => linkPages(source, 'x/y', href, (file) => `/site/${file}`);
  assert.equal(shown('![a](../../public/pictures/b.png)'), '![a](/site/pictures/b.png)');
  assert.equal(shown('![a](../../public/b.png "c d")'), '![a](/site/b.png "c d")');
});

test('links to other sites stay', () => {
  const source = '[a](https://example.com/README.md)';
  assert.equal(linkPages(source, 'x/y', href), source);
});

test('code blocks stay, also with a shorter fence inside', () => {
  const source = '[a](b.md)\n````md\n```\n[a](b.md)\n```\n[a](b.md)\n````\n[a](b.md)';
  assert.equal(
    linkPages(source, 'x', href),
    '[a](/b/)\n````md\n```\n[a](b.md)\n```\n[a](b.md)\n````\n[a](/b/)',
  );
  assert.equal(outsideCode('a\n\nb', (text) => text), 'a\n\nb');
});

test('the version comes from the constants of the build', () => {
  const source = (pre) => `const val majorVersion = 1
  const val minorVersion = 2
  const val patchVersion = 3
  const val preRelease = "${pre}"`;
  assert.equal(parseVersion(source('-alpha01')), '1.2.3-alpha01');
  assert.equal(parseVersion(source('')), '1.2.3');
  assert.equal(parseVersion(source('-alpha01').replaceAll('\n', '\r\n')), '1.2.3-alpha01');
  assert.throws(() => parseVersion('const val versionName = "1.2.3"'));
});

test('the preview never recommends alpha01 for Dp examples or cloudy-shaders', () => {
  const preview = installation('1.0.0-alpha01');
  assert.equal(preview.version, 'VERSION');
  assert.match(preview.notice, /not on Maven Central/);
  assert.match(preview.notice, /integer pixels/);
  assert.deepEqual(installation('1.0.0'), { version: '1.0.0' });
});

test('the release branch warns before readers install the unpublished version', () => {
  assert.equal(version, '1.0.0');
  assert.match(notice, /1\.0\.0 is not on Maven Central yet/);
});
