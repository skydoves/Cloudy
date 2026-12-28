import assert from 'node:assert/strict';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';
import { exampleCode, parseExample, readExamples, replaceExamples } from '../src/lib/examples.mjs';
import { exampleHtml } from '../src/lib/exampleHtml.mjs';

const source = `
@Composable
fun Card(props: Props) {
  // docs:start
  Box(
    Modifier.cloudy(
      radius = props.number("radius", 14f, 0f..40f).dp,
      enabled = props.flag("enabled", true),
    ),
    alpha = props.number("alpha", 0.45f, 0f..1f),
    fade = props.choice(
      "fade",
      "Fade.None" to Fade.None,
      "Fade.Edges()" to Fade.Edges(),
    ),
  )
  // docs:end
}
`;

test('the code shows the defaults in the place of the calls', () => {
  const { code, places } = parseExample('Card', source);
  assert.equal(
    code,
    `Box(
  Modifier.cloudy(
    radius = 14.dp,
    enabled = true,
  ),
  alpha = 0.45f,
  fade = Fade.None,
)`,
  );
  assert.deepEqual(
    places.map(({ key, start, end }) => [key, code.slice(start, end)]),
    [['radius', '14.dp'], ['enabled', 'true'], ['alpha', '0.45f'], ['fade', 'Fade.None']],
  );
});

test('the calls become controls', () => {
  assert.deepEqual(parseExample('Card', source).controls, [
    { key: 'radius', kind: 'number', default: '14', min: 0, max: 40, step: 1, unit: 'dp' },
    { key: 'enabled', kind: 'flag', default: 'true' },
    { key: 'alpha', kind: 'number', default: '0.45', min: 0, max: 1, step: 0.01, unit: '' },
    { key: 'fade', kind: 'choice', default: 'Fade.None', options: ['Fade.None', 'Fade.Edges()'] },
  ]);
});

test('a color is opaque and shown as code', () => {
  const color = 'import a.b\nimport stage.Props\n// docs:start\nshadow(props.color("shadow", 0xFF1B1B3A))\n// docs:end';
  const { code, imports, controls, places } = parseExample('Paint', color);
  assert.equal(code, 'shadow(Color(0xFF1B1B3A))');
  assert.equal(imports, 'import a.b\nimport androidx.compose.ui.graphics.Color');
  assert.deepEqual(controls, [{ key: 'shadow', kind: 'color', default: '0xFF1B1B3A' }]);
  assert.equal(code.slice(places[0].start, places[0].end), 'Color(0xFF1B1B3A)');
  assert.equal(exampleCode({ code, imports }), '```kotlin\nimport a.b\nimport androidx.compose.ui.graphics.Color\n\nshadow(Color(0xFF1B1B3A))\n```');
  for (const wrong of ['0x801B1B3A', '0xff1b1b3a']) {
    assert.throws(() => parseExample('Paint', color.replace('0xFF1B1B3A', wrong)), /0xFFRRGGBB/);
  }
});

test('a page shows the color control and the imports', () => {
  const html = exampleHtml(parseExample('Paint', 'import a.b\n// docs:start\nshadow(props.color("shadow", 0xFF1B1B3A))\n// docs:end'));
  assert.match(html, /<input type="color" value="#1b1b3a" data-key="shadow">/);
  assert.match(html, /&quot;kind&quot;:&quot;color&quot;/);
  assert.match(html, /<details class="imports"[^>]*>[^]*import a\.b/);
  assert.doesNotMatch(exampleHtml(parseExample('Plain', '// docs:start\na()\n// docs:end')), /<details/);
});

test('parts of a file are joined', () => {
  const parts = '// docs:start\nval a = 1\n// docs:end\nval b = 2\n  // docs:start\n  a()\n  // docs:end\n';
  assert.equal(parseExample('Parts', parts).code, 'val a = 1\n\na()');
});

test('an example that the site cannot show fails', () => {
  assert.throws(() => parseExample('None', 'fun None(props: Props) {}'), /docs:start/);
  const computed = '// docs:start\nprops.number("a", DEFAULT, 0f..1f)\n// docs:end';
  assert.throws(() => parseExample('Computed', computed), /literal/);
});

test('a page calls an example by its name', () => {
  const examples = new Map([['Card', parseExample('Card', '// docs:start\ncard()\n// docs:end')]]);
  assert.equal(
    replaceExamples('a\n\n::example[Card]\n\nb', examples, exampleCode),
    'a\n\n```kotlin\ncard()\n```\n\nb',
  );
  assert.throws(() => replaceExamples('::example[Crad]', examples, exampleCode), /"Crad".*Card/);
});

test('every example of the module can be shown', () => {
  const folder = new URL('../../docs-examples/src/wasmJsMain/kotlin/examples/', import.meta.url);
  assert.ok(readExamples(fileURLToPath(folder)).size > 0);
});
