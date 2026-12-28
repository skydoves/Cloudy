import { join } from 'node:path';
import { readExamples } from './examples.mjs';

export const exampleFolder = join(process.cwd(), '../docs-examples/src/wasmJsMain/kotlin/examples/');

export const examples = readExamples(exampleFolder);
