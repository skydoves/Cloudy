import { defineConfig } from 'astro/config';

export default defineConfig({
  site: 'https://skydoves.github.io',
  base: '/Cloudy',
  trailingSlash: 'always',
  devToolbar: { enabled: false },
  markdown: { shikiConfig: { theme: 'github-light-high-contrast' } },
});
