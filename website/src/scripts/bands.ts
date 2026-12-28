/** Opens the lines of code on the first screen, and lets a drag along a line change its value. */
import { frame as box } from '../lib/line';
import { all, onPut, put, set, still } from './stage';

const host = document.getElementById('bands');
const bands = all('.band').filter((band) => band.querySelector('.drag'));
const home = bands.length > 1;

const input = (band: HTMLElement) => band.querySelector<HTMLInputElement>('.drag')!;
/** Selected text under the pointer would be dragged instead. */
const unselect = () => getSelection()?.removeAllRanges();
const index = (band: HTMLElement) => band.dataset.band!;

let slid = false;

/** Puts the value at a place along the line, from 0 to 1. */
function slide(band: HTMLElement, at: number) {
  const control = input(band);
  const [min, max] = [Number(control.min), Number(control.max)];
  control.value = String(min + (max - min) * Math.min(1, Math.max(0, at)));
  show(band);
  slid = true;
}

/** Ends a drag. The control then tells that it changed, as after a key, and the address gets the value. */
function finish(band: HTMLElement) {
  if (slid && !home) input(band).dispatchEvent(new Event('change'));
  slid = false;
}

/** Makes the still line as wide as the band again after its value got more or fewer digits. */
function fit(band: HTMLElement) {
  const line = band.querySelector('.line')!;
  line.setAttribute('viewBox', box(line.textContent!.trim().length));
}

function show(band: HTMLElement) {
  const { value, dataset } = input(band);
  if (!home) return put(dataset.key!, value);
  set(host!.id, `v${index(band)}`, value);
  const number = band.querySelector('[data-show]');
  if (number) number.textContent = value;
  fit(band);
}

if (host && bands.length) {
  if (!home) {
    onPut((key, value) => {
      if (key !== input(bands[0]).dataset.key) return;
      set(host.id, `v${index(bands[0])}`, value);
      fit(bands[0]);
    });
  }

  // The bands of the first screen share its height. The canvas behind them gets the same shares.
  const share = [0.62, 0.62, 1.9, 0.86];
  const aim = [...share];
  let frame = 0;
  const lay = () =>
    share.forEach((it, i) => {
      bands[i].style.flexGrow = it.toFixed(3);
      set(host.id, `grow${i}`, it.toFixed(3));
    });
  const step = () => {
    let moving = false;
    share.forEach((it, i) => {
      const left = aim[i] - it;
      moving ||= Math.abs(left) > 0.002;
      share[i] = still.matches || Math.abs(left) <= 0.002 ? aim[i] : it + left * 0.16;
    });
    lay();
    frame = moving && !still.matches ? requestAnimationFrame(step) : 0;
  };
  const open = (band: HTMLElement) => {
    if (!home) return;
    bands.forEach((it, i) => {
      aim[i] = it === band ? 1.9 : 0.7;
      it.classList.toggle('open', it === band);
    });
    if (!frame) frame = requestAnimationFrame(step);
  };
  if (home) lay();
  for (const band of bands) {
    const { narrow, key } = input(band).dataset;
    if (!narrow || innerWidth > 600 || (!home && new URLSearchParams(location.search).has(key!))) continue;
    input(band).value = narrow;
    show(band);
  }

  // Values from the address are put before this script listens.
  if (!home) show(bands[0]);

  for (const band of bands) {
    let from: { x: number; y: number } | undefined;
    const at = (event: PointerEvent) => {
      const { left, width } = band.getBoundingClientRect();
      return (event.clientX - left) / width;
    };
    band.addEventListener('focusin', () => open(band));
    input(band).addEventListener('input', () => show(band));
    band.addEventListener('pointerenter', (event) => event.pointerType === 'mouse' && open(band));
    band.addEventListener('pointerdown', (event) => {
      if (event.button !== 0 || (event.target as Element).closest('a, button')) return;
      from = { x: event.clientX, y: event.clientY };
      unselect();
      band.setPointerCapture(event.pointerId);
      if (event.pointerType !== 'mouse') open(band);
    });
    band.addEventListener('pointermove', (event) => {
      // A mouse on the first screen changes the value without a button, like the light on a table.
      if (home && event.pointerType === 'mouse') slide(band, at(event));
      else if (from && Math.abs(event.clientX - from.x) > 4) slide(band, at(event));
    });
    band.addEventListener('pointerup', (event) => {
      const moved = from && Math.hypot(event.clientX - from.x, event.clientY - from.y) > 4;
      if (from && !moved && event.pointerType === 'mouse') {
        if (home) band.querySelector('a')!.click();
        else slide(band, at(event));
      }
      from = undefined;
      finish(band);
    });
    band.addEventListener('pointercancel', () => {
      from = undefined;
      finish(band);
    });
  }

  // Dragging across an example is the same as dragging along the heading.
  if (!home) {
    const { key } = input(bands[0]).dataset;
    for (const view of all('.example .view')) {
      const values = JSON.parse(view.querySelector<HTMLElement>('.host')!.dataset.values!);
      if (!(key! in values)) continue;
      view.classList.add('drags');
      let dragging = false;
      view.addEventListener('pointerdown', (event) => {
        dragging = event.button === 0 && !(event.target as Element).closest('button');
        if (dragging) unselect();
      });
      for (const end of ['pointerup', 'pointercancel']) {
        view.addEventListener(end, () => {
          dragging = false;
          finish(bands[0]);
        });
      }
      view.addEventListener('pointermove', (event) => {
        if (!dragging || !event.buttons) return;
        view.setPointerCapture(event.pointerId);
        const { left, width } = view.getBoundingClientRect();
        slide(bands[0], (event.clientX - left) / width);
      });
    }
  }
}
