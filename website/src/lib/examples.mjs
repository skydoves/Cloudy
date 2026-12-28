import { readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';

/**
 * @typedef {{ key: string, kind: 'number', default: string, min: number, max: number, step: number, unit: string }
 *   | { key: string, kind: 'flag', default: string }
 *   | { key: string, kind: 'color', default: string }
 *   | { key: string, kind: 'choice', default: string, options: string[] }} Control
 * @typedef {{ name: string, code: string, imports: string, controls: Control[], places: { key: string, start: number, end: number }[] }} Example
 *   `imports` are the imports of the file, without those of the stage.
 *   `places` are the parts of `code` that show the value of a control.
 */

const number = String.raw`-?\d+(?:\.\d+)?`;
const calls = new RegExp(
  String.raw`props\.number\(\s*"(?<number>\w+)",\s*(?<value>${number})f,\s*(?<min>${number})f\.\.(?<max>${number})f,?\s*\)(?<dp>\.dp)?` +
    String.raw`|props\.flag\(\s*"(?<flag>\w+)",\s*(?<on>true|false),?\s*\)` +
    String.raw`|props\.color\(\s*"(?<color>\w+)",\s*(?<argb>0xFF[0-9A-F]{6}),?\s*\)` +
    String.raw`|props\.choice\(\s*"(?<choice>\w+)",(?<options>(?:\s*"[^"]*" to [^\n]*,\s*?\n)+)\s*\)`,
  'g',
);

/** How the code shows a value of a control. */
export const shown = (control, value) => {
  if (control.kind === 'color') return `Color(${value})`;
  return control.kind === 'number' ? value + (control.unit === 'dp' ? '.dp' : 'f') : value;
};

function controlOf({ number, value, min, max, dp, flag, on, color, argb, choice, options }) {
  if (flag) return { key: flag, kind: 'flag', default: on };
  if (color) return { key: color, kind: 'color', default: argb };
  if (choice) {
    const all = [...options.matchAll(/^\s*"([^"]*)" to /gm)].map((it) => it[1]);
    return { key: choice, kind: 'choice', default: all[0], options: all };
  }
  return {
    key: number,
    kind: 'number',
    default: String(Number(value)),
    min: Number(min),
    max: Number(max),
    step: max - min > 5 ? 1 : 0.01,
    unit: dp ? 'dp' : '',
  };
}

/** Reads the code to show, and the values that a reader can change, from the source of an example. */
export function parseExample(name, source) {
  const parts = [...source.matchAll(/^( *)\/\/ docs:start\n(.*?)^ *\/\/ docs:end$/gms)];
  if (!parts.length) throw new Error(`${name}.kt has no code between "// docs:start" and "// docs:end"`);
  const template = parts
    .map(([, indent, code]) => code.replaceAll(new RegExp(`^${indent}`, 'gm'), '').trimEnd())
    .join('\n\n');

  const controls = new Map();
  const places = [];
  let code = '';
  let last = 0;
  for (const match of template.matchAll(calls)) {
    const control = controlOf(match.groups);
    controls.set(control.key, control);
    code += template.slice(last, match.index);
    const start = code.length;
    code += shown(control, control.default);
    places.push({ key: control.key, start, end: code.length });
    last = match.index + match[0].length;
  }
  code += template.slice(last);
  if (/\bprops\b/.test(code)) {
    throw new Error(`${name}.kt reads props in a form that the site cannot show. Use literal arguments, and 0xFFRRGGBB in capitals for a color`);
  }
  const imports = new Set([...source.matchAll(/^import (?!stage\.).*$/gm)].map((it) => it[0]));
  // The file itself can do without it, because `props.color` already returns a color.
  if ([...controls.values()].some((it) => it.kind === 'color')) imports.add('import androidx.compose.ui.graphics.Color');
  return { name, code, imports: [...imports].sort().join('\n'), controls: [...controls.values()], places };
}

/** All examples of a folder, by name. */
export function readExamples(folder) {
  const files = readdirSync(folder).filter((it) => it.endsWith('.kt'));
  return new Map(
    files.sort().map((file) => {
      const name = file.slice(0, -'.kt'.length);
      return [name, parseExample(name, readFileSync(join(folder, file), 'utf8').replaceAll('\r\n', '\n'))];
    }),
  );
}

/**
 * Replaces each line `::example[Name]` with what `show` returns for that example. The caller passes the
 * text around code blocks, so that a page can explain the syntax itself.
 */
export function replaceExamples(text, examples, show) {
  return text.replace(/^::example\[(.*?)\][ \t]*$/gm, (_, name) => {
    const example = examples.get(name);
    if (!example) {
      throw new Error(`There is no example "${name}". There are ${[...examples.keys()].join(', ')}`);
    }
    return show(example);
  });
}

/** An example in Markdown, for readers without the running one. */
export const exampleCode = ({ code, imports }) => kotlin([imports, code].filter(Boolean).join('\n\n'));

export const kotlin = (code) => `\`\`\`kotlin\n${code}\n\`\`\``;
