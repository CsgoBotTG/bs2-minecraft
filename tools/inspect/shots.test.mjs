import assert from 'node:assert/strict';
import { test } from 'node:test';
import { shots, format, checkFlyover } from './shots.mjs';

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

test('keeps the player ray and cell separate from a moving render camera', () => {
  const pose = ' pos=51.00,2.00,113.00 camera=49.75,-1.23,111.99 camera_yaw=-157.8 camera_pitch=3.0';
  const [row] = shots(frame + pose + '\n' + target);
  assert.match(format(row), /cell=25,56 look=180\.0,-53\.0 fps=31 pos=51\.00,2\.00,113\.00 camera=49\.75,-1\.23,111\.99 camera_look=-157\.8,3\.0 sprite=46 action=47/);
});

test('preserves legacy output and sanitizes missing or malformed camera data', () => {
  const legacy = '#1 bs2mc_step_14 map=2 cell=25,56 look=180.0,-53.0 fps=31';
  assert.equal(format(shots(frame)[0]), legacy + ' no_sample');
  assert.equal(format(shots(frame + ' camera=unknown')[0]), legacy + ' pos=? camera=? camera_look=?,? no_sample');
  const malformed = ' pos=secret,1,2 camera=3,private,4 camera_yaw=private camera_pitch=-42';
  assert.equal(format(shots(frame + malformed)[0]), legacy + ' pos=?,1,2 camera=3,?,4 camera_look=?,-42 no_sample');
});

test('flyover needs a departure, a pan across north and a return without player rotation', () => {
  const rows = [[180, 0], [180, 0], [-179, -41], [179, -40], [175, -41], [177, -20], [180, -10], [180, 0]]
    .map(([yaw, pitch], i) => ({frame: {map: i ? '2' : '52', cell: i ? '70,26' : '18,7',
      tag: 'bs2mc_step_' + i, yaw: '-180', pitch: '0', camera_yaw: String(yaw), camera_pitch: String(pitch)}}));
  assert.equal(checkFlyover(rows).length, 3);
  assert.throws(() => checkFlyover(rows.slice(1)), /departure/);
  assert.throws(() => checkFlyover(rows.slice(0, -1)), /street view/);
  for (const [key, val, reason] of [['yaw', '20', /Player turned/], ['camera_pitch', '?', /Missing camera/],
      ['camera_yaw', '-179', /pan/], ['cell', '0,0', /position/]]) {
    const changed = structuredClone(rows);
    changed[4].frame[key] = val;
    assert.throws(() => checkFlyover(changed), reason);
  }
});
