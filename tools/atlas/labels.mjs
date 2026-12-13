// VX Ace command labels. No dialogue, pictures, script bodies or sound files are exported.
const target = id => id === -1 ? 'ГГ' : id ? 'e' + id : 'сам';
const sign = n => n ? '−' : '+';
const range = (a, b) => a === b ? a : a + '..' + b;
const wait = on => on ? ' ждать' : '';

export function condition([type, a, b, c, d]) {
  switch (type) {
    case 0: return sign(b) + 'S' + a;
    case 1: return 'V' + a + ['=', '≥', '≤', '>', '<', '≠'][d] + (b ? 'V' : '') + c;
    case 2: return sign(b) + a;
    case 4: return 'герой ' + [a, b, c].filter(x => x !== undefined).join(',');
    case 5: return 'слот ' + a + (b ? ' состояние ' + c : ' в бою');
    case 6: return target(a) + ' лицом ' + b;
    case 7: return 'души ' + [a, b];
    case 8: case 9: case 10: return 'есть ' + 'IWR'[type - 8] + a + (b ? ' включая экип.' : '');
    case 11: return 'ввод ' + a;
    case 12: return 'скрипт';
    default: return 'условие ' + type;
  }
}

export function destination([mode, map, x, y, direction, fade]) {
  const v = mode ? 'V' : '';
  return `${v}${map}(${v}${x},${v}${y}) d${direction} f${fade}`;
}

const movements = ['', '↓', '←', '→', '↑', '↙', '↘', '↖', '↗', 'случайно', 'к ГГ', 'от ГГ',
  'вперёд', 'назад', 'прыжок', 'ждать', 'лицом↓', 'лицом←', 'лицом→', 'лицом↑', 'поворот вправо',
  'поворот влево', 'оборот', 'поворот ±90', 'взгляд?', 'к ГГ лицом', 'от ГГ лицом', '+S', '−S',
  'скор', 'част', '+ход', '−ход', '+шаг', '−шаг', '+фикс', '−фикс', '+сквозь', '−сквозь',
  '+прозрачность', '−прозрачность', 'смена вида', 'α', 'смешивание', 'звук', 'скрипт'];

export function route(r) {
  const tokens = [r.repeat && '↻', r.wait && 'ждать конца', r.skippable && 'пропуск'].filter(Boolean);
  for (const {code, parameters: p} of r.list) {
    if (!code) continue;
    let t = movements[code] ?? 'шаг' + code;
    if ([14, 15, 29, 30, 42, 43].includes(code)) t += '(' + p + ')';
    if (code === 27 || code === 28) t += '(' + p[0] + ')';
    tokens.push(t);
  }
  const result = [];
  for (let i = 0; i < tokens.length;) {
    let j = i + 1;
    while (tokens[j] === tokens[i]) ++j;
    result.push(tokens[i] + (j > i + 1 ? '×' + (j - i) : ''));
    i = j;
  }
  return result.join(' ');
}

const labels = new Map([[115, 'выход'], [221, 'темнота'], [222, 'проявление'], [340, 'прервать бой'],
  [351, 'меню'], [353, 'Game Over'], [354, 'к титулу'], [355, 'скрипт'], [403, 'отмена'], [404, 'конец выбора'], [411, 'иначе'], [412, 'конец если'],
  [601, 'победа'], [602, 'побег'], [603, 'поражение'], [604, 'конец боя']]);

export function label({code, parameters: p}, battle = false) {
  const [a, b, c, d, e, f] = p;
  switch (code) {
    case 102: return `выбор ×${a.length} отмена=${b}`;
    case 103: return 'ввод числа → V' + a;
    case 104: return 'выбор предмета → V' + a;
    case 111: return 'если ' + condition(p);
    case 118: return 'метка ' + a;
    case 119: return 'переход к метке ' + a;
    case 117: return 'CE' + a;
    case 121: return sign(c) + 'S' + range(a,b);
    case 122: {
      const rhs = [e, 'V' + e, 'случ.' + e + (battle ? '..' : ',') + f, 'данные' + p.slice(4), 'скрипт'][d];
      return 'V' + range(a,b) + [':=', '+=', '−=', '×=', '/=', '%='][c] + rhs;
    }
    case 123: return sign(b) + a;
    case 126: case 127: case 128: return sign(b) + 'IWR'[code - 126] + a + '×' + (c ? 'V' : '') + d;
    case 129: return (b ? 'убрать' : 'добавить') + ' актора ' + a;
    case 201: return (a ? '→' : '→M') + destination(p);
    case 203: return target(a) + ' сдвиг ' + p.slice(1);
    case 204: return 'камера ' + p;
    case 205: return target(a) + ' ' + route(b);
    case 211: return 'прозрачность ' + a;
    case 212: case 213: return target(a) + (code === 212 ? ' аним.' : ' знак ') + b + wait(c);
    case 223: case 224: {
      const effect = code === 223 ? 'тон ' : 'вспышка ';
      return effect + (battle ? b : [a.red, a.green, a.blue, a.gray ?? a.alpha] + ' ' + b + wait(c));
    }
    case 225: return 'тряска ' + [a, b, c, d ? 'True' : 'False'];
    case 230: return 'ждать ' + a;
    case 231: return 'рисунок+' + a;
    case 235: return 'рисунок−' + a;
    case 236: return 'погода ' + [a,b,c,d ? 'True' : 'False'];
    case 241: case 245: case 249: case 250: {
      const kind = {241:'BGM', 245:'BGS', 249:'ME', 250:'SE'}[code];
      return kind + ' ' + (a.name ? [a.name,a.volume,a.pitch].join(' ') : 'стоп');
    }
    case 242: case 246: return (code === 242 ? 'BGM' : 'BGS') + ' затухание ' + a + ' с';
    case 251: return 'остановить SE';
    case 303: return 'ввод имени актора ' + a + ' до ' + b;
    case 301: return 'бой ' + (a === 2 ? 'случ.' : (a ? 'V' : 'T') + b) + (c ? ' побег' : '') + (d ? ' проигрыш' : '');
    case 333: return 'слот ' + a + ' ' + sign(b) + 'сост.' + c;
    case 334: return 'восстановить ' + a;
    case 335: return 'появление ' + a;
    case 336: return 'слот ' + a + '→E' + b;
    case 337: return 'аним.' + b + ' на ' + a;
    case 339: return (a ? 'действие актора ' : 'действие слота ') + b + ' навык ' + c;
    case 402: return 'ответ ' + (a + 1);
    default: return labels.get(code);
  }
}

export function troopCondition(c) {
  return [c.turn_ending && 'конец хода',
    c.turn_valid && ('ход ' + c.turn_a + (c.turn_b ? ' + ' + c.turn_b + 'n' : '')),
    c.enemy_valid && `слот ${c.enemy_index} HP≤${c.enemy_hp}%`,
    c.actor_valid && `актор ${c.actor_id} HP≤${c.actor_hp}%`,
    c.switch_valid && 'S' + c.switch_id].filter(Boolean).join(' & ') || 'без триггера';
}
