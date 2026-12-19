// An event with its own route needs a live sprite, even if it has just one unconditional page.
export function movesOnPage(page, id) {
  if (page.move_type > 0) return true;
  const g = page.graphic;
  return page.list.some(({code, parameters: args}) =>
    (code === 205 && (args[0] === 0 || args[0] === id))
    // 172/e46, 109/e8 and the gates on 408. CE40 runs 205 on its caller, fading it out.
    || (code === 117 && args[0] === 40 && g.character_name === '!Flame' && g.character_index === 7));
}
