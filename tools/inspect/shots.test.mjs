import assert from 'node:assert/strict';
import { test } from 'node:test';
import { shots, format } from './shots.mjs';

const frame = 'time jvm_ms=55 shot id=1 tag=bs2mc_step_14 map=2 cell=25,56 yaw=180.0 pitch=-53.0 fps=31 host=true';
const target = 'time jvm_ms=60 shot_target id=1 status=sampled action=47 page=0 sprite=46 busy=false god=false';

test('matches delayed samples by id, preserving unavailable targets', () => {
  const log = [frame, frame.replace('id=1', 'id=2'), target, 'time jvm_ms=65 shot_target id=2 status=moved'].join('\r\n');
  const rows = shots(log).map(format);
  assert.match(rows[0], /sprite=46 action=47 page=0 busy=no .*god=no delay_ms=5$/);
  assert.match(rows[1], / moved$/);
  assert.match(format(shots(frame)[0]), / no_sample$/);
  assert.match(format(shots(frame.replace('host=true', 'host=false'))[0]), / remote$/);
  assert.throws(() => shots(frame + '\n' + frame), /Duplicate/);
});

test('does not echo unrelated messages, paths or nonnumeric values', () => {
  const log = 'time jvm_ms=22 arbitrary private\n' + frame.replace('bs2mc_step_14', '/private/file')
    + '\n' + target.replace('action=47', 'action=private');
  const [row] = shots(log);
  assert.doesNotMatch(format(row), /private/);
  assert.match(format(row), /action=\?/);
});
