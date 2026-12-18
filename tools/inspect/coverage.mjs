// Static inventory only. A branch can depend on a script, a battle, or a partially implemented host.
const STRUCTURAL = new Set([0, 108, 112, 118, 401, 405, 408, 412, 505, 604, 605, 655]);
// Known limitations: conditional expressions, variables, actor selection, route commands, scrolling,
// battle resolution, animation, weather, scripts and troop-only operations. This list is not exhaustive.
const PARTIAL = new Set([105, 111, 122, 129, 134, 136, 203, 204, 205, 212, 213, 236, 301, 311, 312,
  313, 314, 315, 316, 318, 319, 322, 331, 332, 333, 334, 335, 336, 337, 339, 340, 355]);

/** Read the top-level command switch, excluding e.g. parameters of a nested switch. Fail if its shape changed. */
export function handlers(source) {
  const step = source.split('private void step()')[1];
  const body = step?.match(/^([ \t]*)switch \(c\.code\(\)\) \{\r?\n([\s\S]*?)^\1\}/m)?.[2];
  if (!body) throw new Error('Cannot find Interpreter.step command switch');
  const indent = body.match(/^([ \t]*)case /m)?.[1];
  const kinds = new Map();
  for (const line of body.split(/\r?\n/)) {
    if (!line.startsWith(indent + 'case ')) continue;
    const match = line.trim().match(/^case ([0-9, ]+) -> (.*)$/);
    if (!match) throw new Error('Cannot parse command branch: ' + line.trim());
    const empty = /^\{\s*\}/.test(match[2]);
    for (const code of match[1].split(',').map(Number)) {
      kinds.set(code, STRUCTURAL.has(code) ? 'structural' : empty ? 'empty' : PARTIAL.has(code) ? 'partial' : 'branch');
    }
  }
  if (!kinds.has(101) || !kinds.has(301) || !kinds.has(355)) throw new Error('Incomplete Interpreter.step inventory');
  return kinds;
}

export function counts(codes, kinds) {
  const groups = { missing: {}, empty: {}, partial: {}, branch: {}, structural: {} };
  for (const code of codes) {
    const group = groups[kinds.get(code) ?? 'missing'];
    group[code] = (group[code] ?? 0) + 1;
  }
  return groups;
}

// Direct map-page transfers only. Variable destinations and common events need separate checks.
export function outsideTransfers(ids, transfers) {
  const selected = new Set(ids);
  return [...new Set(transfers.filter(([from, to]) => selected.has(from) && !selected.has(to))
    .map(([from, to]) => `${from}->${to}`))];
}
