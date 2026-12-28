import { kotlin, shown } from './examples.mjs';

const escape = (text) =>
  String(text).replace(/[&<>"]/g, (it) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[it]);

/** `fadeDistance` or `FadeDistance` as "Fade distance". */
const label = (key) => {
  const words = key.replace(/([A-Z])/g, ' $1').trim().toLowerCase();
  return words[0].toUpperCase() + words.slice(1);
};

function controlHtml(control) {
  const { key, kind } = control;
  const name = `<span>${label(key)}</span>`;
  if (kind === 'flag') {
    const checked = control.default === 'true' ? ' checked' : '';
    return `<label>${name}<input type="checkbox" data-key="${key}"${checked}></label>`;
  }
  if (kind === 'choice') {
    const options = control.options.map((it) => `<option>${escape(it)}</option>`).join('');
    return `<label>${name}<select data-key="${key}">${options}</select></label>`;
  }
  if (kind === 'color') {
    const value = control.default.slice(4).toLowerCase();
    return `<label>${name}<input type="color" value="#${value}" data-key="${key}"></label>`;
  }
  const { min, max, step, unit } = control;
  return (
    `<label>${name}<input type="range" min="${min}" max="${max}" step="${step}" value="${control.default}" data-key="${key}">` +
    `<output data-show="${key}" data-unit="${unit}">${escape(shown(control, control.default))}</output></label>`
  );
}

/** The place where the example runs. */
export function exampleView({ name, controls }) {
  const values = Object.fromEntries(controls.map((it) => [it.key, it.default]));
  return (
    `<div class="view" data-stage="${name}">` +
    `<div class="host" id="example-${name}" data-values="${escape(JSON.stringify(values))}" inert></div>` +
    '<p class="notice" data-notice role="status" hidden><span></span> <button type="button">Try again</button></p>' +
    '<noscript><p class="notice">The live example needs JavaScript.</p></noscript>' +
    '</div>'
  );
}

/** An example in a page: running, with its controls, next to the code that runs. */
export function exampleHtml(example) {
  const { name, code, imports, controls, places } = example;
  const units = Object.fromEntries(controls.map((it) => [it.key, it.unit ?? '']));
  const kinds = Object.fromEntries(controls.map((it) => [it.key, it.kind]));
  const data = escape(JSON.stringify(places.map((it) => ({ ...it, kind: kinds[it.key], unit: units[it.key] }))));
  return [
    `<section class="example" aria-label="Live example: ${label(name)}" data-places="${data}">`,
    exampleView(example),
    '<div class="source">',
    `<div class="controls">${controls.map(controlHtml).join('')}</div>`,
    '',
    kotlin(code),
    '',
    ...(imports ? ['<details class="imports" data-pagefind-ignore><summary>Imports</summary>', '', kotlin(imports), '', '</details>'] : []),
    '</div>',
    '</section>',
  ].join('\n');
}
