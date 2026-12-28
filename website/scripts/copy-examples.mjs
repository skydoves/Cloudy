import { cpSync, rmSync } from 'node:fs';

const built = '../docs-examples/build/dist/wasmJs/productionExecutable';
rmSync('public/examples', { recursive: true, force: true });
cpSync(built, 'public/examples', { recursive: true, filter: (file) => !file.endsWith('.map') });
