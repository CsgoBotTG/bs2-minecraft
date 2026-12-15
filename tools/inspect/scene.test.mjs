import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';

const cli = fileURLToPath(new URL('./scene.mjs', import.meta.url));
const data = path.resolve(process.env.BS2_GAME_DIR || path.join(path.dirname(cli), '../../gamedata'), 'Data');
const run = (...args) => spawnSync(process.execPath, [cli, ...args], {encoding: 'utf8'});

test('rejects malformed event lists before reading the game', () => {
  for (const arg of ['46,', '-1', '46,x']) {
    const result = run('focus', '2', arg);
    assert.equal(result.status, 1);
    assert.match(result.stderr, /focus 2 46,47/);
  }
});

test('Lutwidge drawing and conversation use different cells and pages', {
  skip: !fs.existsSync(path.join(data, 'Map002.rvdata2'))
}, () => {
  const full = run('focus', '2', '46,47,46');
  assert.equal(full.status, 0, full.stderr);
  const rows = full.stdout.trim().split('\n');
  assert.equal(rows.pop(), 'Total 7');
  assert.match(rows[0], /^2\/e46p0\t\(25,52\)\t[^-].*\t-\traw 2\/e46p0 0:0\tatlas\tS107\t/);
  assert.match(rows[3], /^2\/e47p0\t\(25,54\)\t-\tdir=2\t101@3\traw 2\/e47p0 0:11\tatlas\tS107\t/);
  const paged = run('focus', '2', '46,47', '--offset', '3', '--limit', '1');
  assert.equal(paged.stdout.trim(), rows[3] + '\nTotal 7, --offset 4');
  const raw = run('raw', '2/e47p0', '3:3');
  assert.equal(raw.status, 0, raw.stderr);
  assert.match(raw.stdout, /^#3 101 /m);
  assert.equal(run('focus', '2', '46,999999').status, 1);
});
