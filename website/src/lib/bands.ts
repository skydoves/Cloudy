/**
 * The four lines of code that are the first screen, the menu and the heading of a page. `{}` in the code
 * is the value that a reader changes by dragging along the line. It is also the value `key` of the
 * examples on the page.
 */
export interface Band {
  page: string;
  title: string;
  does: string;
  code: string;
  key: string;
  label: string;
  value: number;
  /** The value on a phone, where the letters are smaller. It must leave the name of the API readable. */
  narrow?: number;
  min: number;
  max: number;
  step: number;
}

export const bands: Band[] = [
  {
    page: 'effects/content-blur',
    title: 'Content blur',
    does: 'Blurs what a composable draws',
    code: '.cloudy({}.dp)',
    key: 'radius',
    label: 'Blur radius',
    value: 8,
    min: 0,
    max: 40,
    step: 1,
  },
  {
    page: 'effects/backdrop-blur',
    title: 'Backdrop blur',
    does: 'Blurs what is behind it',
    code: '.cloudy(sky, {}.dp)',
    key: 'radius',
    label: 'Blur radius',
    value: 14,
    narrow: 6,
    min: 0,
    max: 40,
    step: 1,
  },
  {
    page: 'effects/liquid-glass',
    title: 'Liquid glass',
    does: 'Bends it through a lens',
    code: '.liquidGlass(center)',
    key: 'x',
    label: 'Lens position',
    value: 0.4,
    narrow: 0.78,
    min: 0,
    max: 1,
    step: 0.01,
  },
  {
    page: 'shaders/getting-started',
    title: 'Shaders',
    does: 'Draws it with your own code',
    code: '.mirage{dots({}.dp)}',
    key: 'cell',
    label: 'Dot size',
    value: 11,
    narrow: 3,
    min: 2,
    max: 32,
    step: 1,
  },
];

/** The band that a page belongs to, or -1 for a page about no single effect. */
export const bandOf = (id: string): number =>
  bands.findIndex(({ page }) => page === id || (page.startsWith('shaders/') && id.startsWith('shaders/')));
