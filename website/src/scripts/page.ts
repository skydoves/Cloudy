/** Copy buttons, tables, the menu and the search. */
const all = <T extends HTMLElement>(selector: string) => [...document.querySelectorAll<T>(selector)];

const labels = new Map<HTMLElement, { text: string; timer: number }>();

/** Writes in the click itself, which Safari asks for, and says "Copied" only when it is. */
function copy(button: HTMLElement, text: string | Promise<string>, instead: string) {
  const label = labels.get(button) ?? { text: button.textContent!, timer: 0 };
  labels.set(button, label);
  const written =
    typeof text === 'string'
      ? navigator.clipboard.writeText(text)
      : navigator.clipboard.write([
          new ClipboardItem({ 'text/plain': text.then((it) => new Blob([it], { type: 'text/plain' })) }),
        ]);
  const show = (result: string) => {
    button.textContent = result;
    clearTimeout(label.timer);
    label.timer = window.setTimeout(() => (button.textContent = label.text), 2000);
  };
  written.then(
    () => show('Copied'),
    () => show(instead),
  );
}

for (const block of all('pre')) {
  block.tabIndex = 0;
  const button = document.createElement('button');
  button.type = 'button';
  button.textContent = 'Copy';
  button.addEventListener('click', () => copy(button, block.textContent!.trimEnd(), 'Select the code'));
  const frame = block.closest('.code') ?? document.createElement('div');
  if (!frame.className) {
    frame.className = 'code';
    block.replaceWith(frame);
    frame.append(block);
  }
  frame.append(button);
}

for (const button of all('[data-copy-page]')) {
  button.addEventListener('click', () => {
    const page = fetch(button.dataset.copyPage!).then((it) => (it.ok ? it.text() : Promise.reject()));
    copy(button, page, 'Not copied');
  });
}

const names = new Map<string, number>();
for (const table of all('.prose table')) {
  const frame = document.createElement('div');
  frame.className = 'table';
  frame.tabIndex = 0;
  frame.setAttribute('role', 'region');
  let above = table.previousElementSibling;
  while (above && !/^H[23]$/.test(above.tagName)) above = above.previousElementSibling;
  const name = `Table: ${above?.textContent ?? document.title}`;
  const same = (names.get(name) ?? 0) + 1;
  names.set(name, same);
  frame.setAttribute('aria-label', same > 1 ? `${name}, ${same}` : name);
  table.replaceWith(frame);
  frame.append(table);

  // Where a long name may break: after a dot and before a capital letter. The styles say on which screens.
  for (const code of table.querySelectorAll('code')) {
    const parts = code.textContent!.split(/(?<=[A-Za-z)]\.|[(_])|(?<=[a-z\d])(?=[A-Z])/);
    code.replaceChildren(...parts.flatMap((part, i) => (i ? [document.createElement('wbr'), part] : [part])));
  }

  const columns = [...table.querySelectorAll('thead th')].map((it) => it.textContent!);
  if (columns.length < 4) continue;
  // On a phone, the styles show each row as a block. The roles keep it a table for screen readers.
  frame.classList.add('many');
  const roles = { table: 'table', 'thead, tbody': 'rowgroup', tr: 'row', th: 'columnheader', td: 'cell' };
  for (const [parts, role] of Object.entries(roles)) {
    for (const part of frame.querySelectorAll(parts)) part.setAttribute('role', role);
  }
  for (const row of table.querySelectorAll('tbody tr')) {
    [...row.children].forEach((cell, i) => cell.setAttribute('data-column', columns[i]));
  }
}

const menu = document.querySelector<HTMLDetailsElement>('.menu')!;
addEventListener('click', (event) => {
  if (!menu.contains(event.target as Node)) menu.open = false;
});
menu.addEventListener('keydown', (event) => {
  if (event.key !== 'Escape') return;
  menu.open = false;
  menu.querySelector('summary')!.focus();
});

const dialog = document.querySelector<HTMLDialogElement>('#search')!;
const field = dialog.querySelector('input')!;
const list = dialog.querySelector('ul')!;
const note = dialog.querySelector('p')!;
let index: Promise<any> | undefined;
let turn = 0;
let searching = Promise.resolve();

function open() {
  dialog.showModal();
  field.select();
  searching = find(); // for what was typed before, and to load the index
}

function load() {
  index ??= import(/* @vite-ignore */ `${document.documentElement.dataset.base}pagefind/pagefind.js`);
  index.catch(() => (index = undefined));
  return index;
}

async function find() {
  const mine = ++turn;
  const query = field.value.trim();
  let pages: any[] = [];
  let problem = '';
  try {
    const pagefind = await load();
    if (query && mine === turn) {
      const found = await pagefind.search(query);
      pages = await Promise.all(found.results.slice(0, 5).map((it: any) => it.data()));
      if (!pages.length) problem = `Nothing matches “${query}”.`;
    }
  } catch {
    problem = 'The search could not be loaded.';
  }
  if (mine !== turn) return;
  note.textContent = problem;
  list.replaceChildren(
    ...pages.flatMap((page: any) =>
      page.sub_results.slice(0, 3).map((part: any) => {
        const item = document.createElement('li');
        const link = document.createElement('a');
        const title = document.createElement('b');
        const text = document.createElement('span');
        title.textContent =
          part.title === page.meta.title ? part.title : `${page.meta.title}: ${part.title}`;
        text.innerHTML = part.excerpt; // Pagefind escapes it and adds <mark>.
        link.href = part.url;
        link.append(title, text);
        link.addEventListener('click', () => dialog.close());
        item.append(link);
        return item;
      }),
    ),
  );
}

field.addEventListener('input', () => (searching = find()));
dialog.querySelector('form')!.addEventListener('submit', async (event) => {
  event.preventDefault();
  await searching; // or Enter would open a result of the text before
  if (dialog.open) list.querySelector('a')?.click();
});
dialog.querySelector('button')!.addEventListener('click', () => dialog.close());
dialog.addEventListener('click', (event) => event.target === dialog && dialog.close());
dialog.addEventListener('keydown', (event) => {
  if (event.key !== 'ArrowDown' && event.key !== 'ArrowUp') return;
  const stops = [field, ...list.querySelectorAll('a')];
  const at = stops.indexOf(document.activeElement as HTMLInputElement);
  stops[(at + (event.key === 'ArrowDown' ? 1 : -1) + stops.length) % stops.length].focus();
  event.preventDefault();
});
for (const button of all('[data-search]')) button.addEventListener('click', open);
addEventListener('keydown', (event) => {
  const typing = (event.target as HTMLElement).matches?.('input, textarea, select');
  const shortcut = event.key === 'k' && (event.metaKey || event.ctrlKey);
  if (dialog.open || !(shortcut || (event.key === '/' && !typing))) return;
  event.preventDefault();
  open();
});
