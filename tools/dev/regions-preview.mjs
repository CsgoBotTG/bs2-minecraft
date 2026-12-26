// For workers who started before the optional passes existed. Load the shared registry
// from out/ at its original module URL so every import uses the worker's own files.
import { readFileSync } from 'node:fs';
import { registerHooks } from 'node:module';
import { resolve } from 'node:path';
import { pathToFileURL } from 'node:url';

const registry = pathToFileURL(resolve('tools/lib/regions/index.mjs')).href;
const source = readFileSync(new URL('./regions.mjs', import.meta.url), 'utf8');
registerHooks({
  load(url, context, next) {
    if (url === registry) return { format: 'module', source, shortCircuit: true };
    return next(url, context);
  },
});
