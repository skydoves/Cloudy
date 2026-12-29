import assert from 'node:assert/strict';
import test from 'node:test';
import { landscapeSize } from '../src/lib/landscapeSize.mjs';

test('only the expanded snow scene changes its rendering size', () => {
  for (const name of ['SnowUnderALamp', 'FogAtDawn', 'FarThunderstorm', 'NightBusWindow', 'NoonAtTheShore', 'WheatAtSunset']) {
    assert.equal(landscapeSize(name, false, 384, 256), undefined);
    if (name !== 'SnowUnderALamp') assert.equal(landscapeSize(name, true, 384, 256), undefined);
  }
  assert.equal(landscapeSize('SnowUnderALamp', true, 0, 0), undefined);
});

test('resizing keeps a 3:2 buffer and restores the same display coordinates', () => {
  for (const width of [384, 496.8125, 324.8125, 736, 496.8125, 384]) {
    const height = width * 2 / 3;
    const size = landscapeSize('SnowUnderALamp', true, width, height);
    assert.equal(size.width * 2, size.height * 3);
    assert.ok(Math.abs(size.width - width * 0.7) <= 1.5);
    for (const fraction of [0, 0.25, 0.5, 0.9, 1]) {
      assert.ok(Math.abs(size.width * fraction * size.scaleX - width * fraction) < 1e-8);
      assert.ok(Math.abs(size.height * fraction * size.scaleY - height * fraction) < 1e-8);
    }
  }
});

test('every landscape has a unique link and a renderer', async () => {
  const { readFileSync } = await import('node:fs');
  const { landscapes } = await import('../src/lib/landscapes.mjs');
  const renderer = readFileSync('../docs-examples/src/wasmJsMain/kotlin/stage/Landscape.kt', 'utf8');
  assert.equal(landscapes.length, 6);
  assert.equal(new Set(landscapes.map(work => work.query)).size, landscapes.length);
  for (const { name, query } of landscapes) {
    assert.equal(new URLSearchParams(query).get('landscape'), name);
    assert.ok(renderer.includes(`"${name}" -> ${name}(scene)`));
  }
});
