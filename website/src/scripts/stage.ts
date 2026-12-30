/** Runs the examples of `docs-examples` in the page, and keeps a value the same wherever it shows. */

type Runtime = {
  mount(id: string, name: string): void;
  set(id: string, key: string, value: string): void;
};
declare global {
  var CloudyExamples: Runtime | undefined;
}

export const all = <T extends HTMLElement>(selector: string, root: ParentNode = document) => [
  ...root.querySelectorAll<T>(selector),
];
export const still = matchMedia('(prefers-reduced-motion: reduce)');

const base = document.documentElement.dataset.base!;
const stages = all('[data-stage]').map((frame) => ({
  frame,
  host: frame.querySelector<HTMLElement>('.host')!,
  notice: frame.querySelector<HTMLElement>('[data-notice]')!,
  name: frame.dataset.stage!,
}));

const values = new Map<string, Map<string, string>>();
const listeners: ((key: string, value: string) => void)[] = [];

export function set(id: string, key: string, value: string) {
  if (!values.has(id)) values.set(id, new Map());
  values.get(id)!.set(key, value);
  globalThis.CloudyExamples?.set(id, key, value);
}

/** Changes a value in every example, control and piece of code of the page. */
export function put(key: string, value: string) {
  for (const { host, name } of stages) if (name !== 'Bands') set(host.id, key, value);
  for (const control of all<HTMLInputElement>(`[data-key="${key}"]`)) {
    if (control.type === 'checkbox') control.checked = value === 'true';
    else if (control.type === 'color') control.value = `#${value.slice(4).toLowerCase()}`;
    else if (control.value !== value) control.value = value;
  }
  for (const out of all(`[data-show="${key}"]`)) out.textContent = shown(value, out.dataset.unit);
  for (const listener of listeners) listener(key, value);
}

export const onPut = (listener: (key: string, value: string) => void) => listeners.push(listener);

const shown = (value: string, unit?: string) =>
  unit === undefined ? value : unit === 'color' ? `Color(${value})` : value + (unit === 'dp' ? '.dp' : 'f');

const missing = () => {
  const garbageCollection = new Uint8Array([0, 97, 115, 109, 1, 0, 0, 0, 1, 5, 1, 95, 1, 120, 0]);
  if (typeof WebAssembly !== 'object' || !WebAssembly.validate(garbageCollection)) {
    return 'The live examples need Chrome 119, Firefox 120, Safari 18.2 or newer.';
  }
  if (!document.createElement('canvas').getContext('webgl2')) {
    return 'The live examples need WebGL 2, which is off in this browser.';
  }
};

function tell(text: string, retry = true, about = stages) {
  for (const { frame, notice } of about) {
    if (frame.classList.contains('live')) continue;
    notice.querySelector('span')!.textContent = text;
    notice.querySelector('button')!.hidden = !retry;
    notice.hidden = false;
  }
}

// Until the first example has drawn, an error on the page most likely stopped the runtime. After that it
// can only be about an example that has started and not drawn. Loading the runtime again would stop the
// ones that work, so those get no button.
let drawn = false;
const started = new Set<(typeof stages)[number]>();
const failed = (event: Event) => {
  // The browser rejects a page transition that it skips with a DOMException.
  if (event instanceof PromiseRejectionEvent && event.reason instanceof DOMException) return;
  if (!drawn) tell('The live examples did not start.');
  else tellStarted();
};
// An error does not name its example, so the others get a moment to draw first.
const tellStarted = () => {
  const about = [...started];
  setTimeout(() => tell('This example did not start. Reload the page to try again.', false, about), 3000);
};

let script: HTMLScriptElement | undefined;
function load() {
  const reason = missing();
  if (reason) return tell(reason, false);
  for (const { notice } of stages) notice.hidden = true;
  script?.remove();
  script = document.createElement('script');
  script.src = `${base}examples/examples.js`;
  script.onerror = () => tell('The live examples could not be loaded.');
  document.head.append(script);
}

function mount(stage: (typeof stages)[number]) {
  const { host, name } = stage;
  if (host.childElementCount || host.shadowRoot) return;
  started.add(stage);
  for (const [key, value] of values.get(host.id) ?? []) CloudyExamples!.set(host.id, key, value);
  try {
    CloudyExamples!.mount(host.id, name);
  } catch (error) {
    // Reaches `failed`, and the next example still starts.
    reportError(error);
  }
}

if (stages.length) {
  for (const { host } of stages) {
    for (const [key, value] of Object.entries(JSON.parse(host.dataset.values!))) set(host.id, key, `${value}`);
  }
  const stop = () => stages.forEach(({ host }) => set(host.id, 'still', String(still.matches)));
  stop();
  still.addEventListener('change', stop);

  const visible = new Set<Element>();
  const watch = new IntersectionObserver(
    (entries) => {
      for (const { target, isIntersecting } of entries) {
        isIntersecting ? visible.add(target) : visible.delete(target);
        const stage = stages.find(({ frame }) => frame === target)!;
        set(stage.host.id, 'paused', String(!isIntersecting));
        if (!isIntersecting) continue;
        if (globalThis.CloudyExamples) mount(stage);
        else if (!script) load();
      }
    },
    { rootMargin: '200px' },
  );
  for (const { frame, notice } of stages) {
    watch.observe(frame);
    // An element that an example has started in cannot start another one, so only a new page can try again.
    notice.querySelector('button')!.addEventListener('click', () => (started.size ? location.reload() : load()));
    frame.addEventListener('example-ready', () => {
      frame.classList.add('live');
      notice.hidden = true;
      if (drawn) return;
      drawn = true;
      // The runtime works, so the error before this was about an example, but all of them show it.
      if (stages.every((stage) => stage.notice.hidden)) return;
      for (const stage of stages) stage.notice.hidden = true;
      tellStarted();
    });
  }
  addEventListener('examples-loaded', () => {
    for (const stage of stages) if (visible.has(stage.frame)) mount(stage);
  });
  addEventListener('error', failed);
  addEventListener('unhandledrejection', failed);
}

// Marks the values in the code, which then follow the controls.
for (const example of all('.example')) {
  const code = example.querySelector('pre code')!;
  const places = JSON.parse(example.dataset.places!) as {
    key: string;
    start: number;
    end: number;
    kind: string;
    unit: string;
  }[];
  for (const { key, start, end, kind, unit } of places.reverse()) {
    const range = document.createRange();
    let at = 0;
    const texts = document.createTreeWalker(code, NodeFilter.SHOW_TEXT);
    for (let node = texts.nextNode() as Text | null; node; node = texts.nextNode() as Text | null) {
      if (start >= at && start < at + node.length) range.setStart(node, start - at);
      if (end > at && end <= at + node.length) range.setEnd(node, end - at);
      at += node.length;
    }
    const value = document.createElement('mark');
    value.textContent = range.toString();
    value.dataset.show = key;
    if (kind === 'number') value.dataset.unit = unit;
    if (kind === 'color') value.dataset.unit = kind;
    range.deleteContents();
    range.insertNode(value);
  }
}

// An address such as ?radius=20 opens the page with that value.
const shared = new URLSearchParams(location.search);
const share = (key: string, value: string) => {
  const address = new URL(location.href);
  address.searchParams.set(key, value);
  history.replaceState(history.state, '', address);
};
for (const control of all<HTMLInputElement>('[data-key]')) {
  const key = control.dataset.key!;
  if (control.closest('[data-home]')) continue;
  const read = () => {
    if (control.type === 'checkbox') return String(control.checked);
    return control.type === 'color' ? `0xFF${control.value.slice(1).toUpperCase()}` : control.value;
  };
  control.addEventListener('input', () => put(key, read()));
  control.addEventListener('change', () => share(key, read()));
  const start = shared.get(key);
  if (start === null) continue;
  // The control accepts only what it could be set to.
  if (control.type === 'checkbox') control.checked = start === 'true';
  else if (control.type === 'color') {
    if (/^0xFF[0-9A-F]{6}$/.test(start)) control.value = `#${start.slice(4).toLowerCase()}`;
  } else control.value = start;
  if (read()) put(key, read());
}
