"""Run Adventure via shot.sh. Keep each leg's closed save and evidence outside mod/run."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import time

import campaign_paths

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
RUN = ROOT / 'mod/run'
STATE = 'cmd bs2 story;cmd bs2 hero;cmd bs2 var 11;cmd bs2 var 38;cmd bs2 var 39;wait 15;shot'
# Opening timings follow check-opening.sh. The first choice at 110 is the in-game skip.
ORIGIN = (
    'map 7;reply 0;name Алиса;wait 10;shot;reply 0;name Эдгар;reply 1;name Генри;'
    'reply 0;reply 0;reply 0;reply 0;wait 25;shot;reply 0;wait 35;look 135 6;walk 11;'
    'wait 12;shot;talk;reply 0;reply 0;reply 0;reply 1;reply 0;reply 0;reply 0;reply 0;reply 0;'
    'map 110;wait 45;shot;reply 0;reply 0;reply 0;map 1;wait 100;shot'
)
ROOM = (
    'look 180 5;walk 58;wait 6;shot;confirm;wait 12;talk;confirm;wait 12;talk;confirm;'
    'look -71 -12;wait 100;shot;look -65 8;wait 10;shot;walk 16;wait 12;look -65 60;'
    'wait 6;shot;talk;reply 1;wait 10;talk;reply 0;reply 0;wait 25;shot;talk;reply 0;'
    'reply 0;wait 30;count 68;wait 20;look 109 5;walk 15;wait 14;look 180 5;wait 5;'
    'shot;talk;wait 105;count 68;cmd bs2 switch 515;wait 20;shot'
)
STAIRS = (
    'look -90 6;walk 58;wait 12;shot;look 180 0;walk 52;wait 12;shot;look 90 6;walk 58;'
    'wait 12;shot;look 180 0;walk 64;wait 12;shot;look -90 6;walk 58;wait 12;shot;'
    'look 180 5;wait 5;talk;map 51;wait 65;shot'
)
CHESHIRE_INTRO = (
    'look 180 6;walk 12;wait 12;look 90 6;walk 145;wait 12;shot;look 180 -22;walk 5;'
    'wait 20;shot;talk;reply 0;reply 0;reply 0;reply 0;reply 0;wait 45;shot;left 12;wait 25;'
    'shot;right 12;wait 16;shot;talk;reply 0;'
)
CHESHIRE = CHESHIRE_INTRO + 'reply 5;wait 25;shot;count 49;cmd bs2 switch 109'
KEY_GIFT = CHESHIRE_INTRO + 'reply 1;wait 25;shot;count 47;cmd bs2 switch 109'
PATROLS = (
    'look 180 4;left 64;wait 14;shot;walk 50;wait 14;shot;look 180 0;wait 15;shot;'
    'look 180 4;walk 27;wait 15;shot;duel 1;wait 50;cmd bs2 hero;shot;'
    'look 180 4;wait 10;shot;walk 79;wait 22;shot;duel 1;wait 30;cmd bs2 hero;look 180 3;wait 28;shot;'
    'walk 26;wait 24;shot;duel 5;wait 30;cmd bs2 hero;look 180 3;wait 25;shot'
)
GATES = (
    'look 180 5;right 2;wait 12;shot;walk 64;wait 14;shot;talk;wait 65;shot;'
    'look 180 5;wait 5;talk;wait 65;shot;look 180 5;wait 5;talk;wait 65;shot;'
    'look 180 5;wait 5;talk;map 52;wait 88;cmd bs2 switch 29;cmd bs2 switch 56'
)
# After the first defeat the library can be revisited by bonfire. The shortcut at
# 51/e8 becomes usable as soon as the four doors have been opened (S29).
LIBRARY = (
    'map 101;walkto 101 21 33;wait 10;look 0 31;wait 10;shot;talk;wait 20;shot;'
    'count 1;count 2;cmd bs2 var 1;cmd bs2 var 2;cmd bs2 var 19;cmd bs2 var 21;'
    'cmd bs2 var 22;cmd bs2 var 23;cmd bs2 switch 69;wait 16;shot'
)
MERCHANT = (
    'walkto 101 17 33;wait 10;walkto 101 17 25;wait 10;shot;walkto 101 13 25;wait 10;shot;'
    'look 180 10;wait 15;shot;talk;wait 12;shot;reply 0;reply 0;reply 0;reply 0;'
    'wait 25;talk;wait 20;shot;reply 0;menu shop;wait 16;shot;close;wait 22;shot'
)
# CE14 #304: after the first purchase screen at V11>=1 the bear speaks
# twice, Node objects and the bear answers. Only then does 101/e5 offer
# its two zero-balance lines. A first defeat at V11=0 skips the exchange.
BEAR_AND_NODE = (
    'reply 0;reply 0;wait 44;shot;reply 0;wait 12;shot;reply 0;wait 14;cmd bs2 switch 172;shot'
)
PAYOUT = (
    'reply 0;reply 0;wait 44;shot;cmd bs2 switch 51;cmd bs2 switch 236'
)
FIRE = (
    'walkto 101 20 25;wait 10;walkto 101 20 21;wait 10;walkto 101 21 21;wait 10;look 180 10;wait 10;shot;'
    'talk;wait 28;shot;reply 0;wait 34;shot;talk;wait 30;shot;reply 1;wait 45;shot;'
    'cmd bs2 switch 127;cmd bs2 switch 128;cmd bs2 var 29;cmd bs2 var 30;cmd bs2 var 31'
)
RETURN = (
    'map 101;look 180 10;wait 18;shot;talk;reply 0;wait 24;shot;travel down;'
    'wait 15;shot;travel go;wait 140;shot;map 1;wait 38;shot'
)
# Take the street just below the row of bodies, searching three for soul items.
NORTH = (
    'map 52;walkto 52 18 18;wait 10;shot;walkto 52 18 7;wait 8;look 180 4;walk 8;'
    'wait 40;shot;map 2;wait 96;shot'
)
STREET = (
    'map 2;walkto 2 70 24;wait 10;shot;walkto 2 56 24;wait 8;walkto 2 56 25;wait 8;'
    'walkto 2 54 25;wait 8;walkto 2 54 24;wait 8;walkto 2 50 24;wait 8;walkto 2 50 23;'
    'wait 10;look 180 41;wait 8;shot;talk;reply 0;reply 0;wait 20;count 35;'
    'walkto 2 50 24;wait 8;walkto 2 47 24;wait 10;look 0 41;'
    'wait 8;shot;talk;reply 0;reply 0;wait 20;count 36;walkto 2 44 24;wait 10;'
    'look 180 41;wait 8;shot;talk;reply 0;reply 0;wait 20;count 36;shot'
)
MIRROR = (
    'walkto 2 37 24;wait 8;walkto 2 37 25;wait 8;walkto 2 34 25;wait 8;walkto 2 34 24;'
    'wait 8;walkto 2 31 24;wait 10;shot;look 0 4;walk 6;wait 70;shot;reply 0;'
    'wait 30;shot;look 0 4;dash 115;wait 28;shot;cmd bs2 switch 178;'
    'cmd bs2 switch 179;cmd bs2 switch 180;cmd bs2 var 9'
)
SHORTCUT = (
    'map 1;look 180 5;walk 34;wait 65;shot;cell 1 15 43;'
    + STAIRS + ';walkto 51 54 61;wait 10;walkto 51 38 61;wait 10;walkto 51 38 59;'
    'wait 10;look 180 5;shot;talk;wait 75;shot;cell 51 17 7;look 180 5;wait 10;talk;'
    'map 52;wait 88;cmd bs2 switch 29;cmd bs2 switch 56'
)

HOLMES = (
    'map 2;walkto 2 31 45;wait 10;walkto 2 34 45;wait 10;walkto 2 34 44;wait 10;'
    'look 180 8;count 3;wait 8;shot;talk;reply 0;reply 0;reply 0;wait 20;shot;'
    'talk;reply 0;wait 20;count 3;shot;walkto 2 34 45;wait 8;walkto 2 31 45;wait 8'
)
# 2/e26 projects from the wall into the only passable row. Pick it up
# diagonally before walking east, then examine 2/e27 for the upgrade.
CITY_SHARD = (
    'map 2;walkto 2 24 56;wait 10;walkto 2 35 56;wait 8;walkto 2 35 54;wait 8;'
    'walkto 2 37 54;wait 10;look -115 18;wait 10;shot;talk;wait 26;count 20;shot;'
    'walkto 2 40 54;wait 10;look -90 31;wait 10;shot;talk;wait 26;count 26;shot;'
    'walkto 2 35 54;wait 8;walkto 2 35 56;wait 8;walkto 2 24 56;wait 10;walkto 2 24 57;wait 12'
)
CITY_FIRE = (
    'walkto 2 31 56;wait 10;shot;walkto 2 24 56;wait 10;walkto 2 24 57;wait 12;'
    'look 0 12;wait 8;shot;talk;reply 0;wait 30;shot;talk;reply 1;wait 40;shot;'
    'cmd bs2 switch 130;cmd bs2 switch 127;cmd bs2 var 31'
)
CITY_CACHE = (
    'map 2;walkto 2 25 57;wait 8;walkto 2 25 56;wait 10;look 180 -49;wait 8;shot;'
    'talk;reply 0;reply 0;wait 20;shot;walkto 2 25 55;wait 8;walkto 2 24 55;wait 10;look 90 31;wait 8;'
    'shot;talk;wait 24;count 18;shot;walkto 2 23 55;wait 8;walkto 2 23 60;wait 8;'
    'walkto 2 22 60;wait 10;look 90 31;wait 8;shot;count 49;talk;wait 24;count 49;shot'
)
ASHES = (
    'map 2;hero;menu hero;wait 15;shot;pick item 67;wait 10;shot;map 101;wait 130;'
    'count 67;cmd bs2 switch 28;cmd bs2 switch 127;cmd bs2 switch 128;shot'
)

# After "ashes" and "library-progress" with V11=1. At a zero balance 101/e5 supplies
# 500 souls once. Use the street items only afterwards. Keep I273 intact.
LEVEL = (
    'map 101;count 35;count 36;count 273;cmd bs2 hero;wait 15;shot;'
    'hero;menu hero;wait 12;shot;pick item 35;wait 25;count 35;'
    'hero;menu hero;wait 12;shot;pick item 36;wait 25;count 36;'
    'hero;menu hero;wait 12;shot;pick item 36;wait 25;count 36;cmd bs2 hero;wait 16;shot;'
    'walkto 101 20 21;wait 8;walkto 101 20 29;wait 8;walkto 101 23 29;wait 8;'
    'walkto 101 23 27;wait 10;look 180 10;wait 8;shot;talk;reply 0;reply 0;reply 0;'
    'wait 22;shot;talk;reply 0;reply 0;reply 0;reply 0;wait 22;shot;talk;wait 15;shot;'
    'reply 0;reply 0;wait 18;shot;reply 950;wait 30;shot;reply 0;wait 42;shot;'
    'cmd bs2 var 26;cmd bs2 var 27;cmd bs2 switch 174;count 273'
)
TRAVEL_CITY = (
    'map 101;walkto 101 23 29;wait 8;walkto 101 20 29;wait 8;walkto 101 20 21;wait 8;'
    'walkto 101 21 21;wait 10'
)
FIRE_TO_CITY = (
    'look 180 10;wait 8;shot;talk;reply 0;wait 24;shot;'
    'travel down;wait 10;travel down;wait 15;shot;travel go;map 2;wait 95;shot;'
    'cmd bs2 var 29;cmd bs2 var 30;cmd bs2 var 31'
)

# From the library bonfire, carrying I26 and only the equipped W112. Slot 1
# filters the bag. Entry 10 is Remove with no spare weapons, then W113 after
# synthesis. The merchant consumes the old weapon from the bag, not the slot.
WEAPON = (
    'hero;menu hero;wait 12;shot;pick 1;menu hero;wait 10;shot;pick 10;menu hero;'
    'wait 10;shot;close;wait 18;cmd bs2 hero;wait 10;shot'
)

def forge(index):
    return (
        'map 101;walkto 101 20 21;wait 8;walkto 101 20 25;wait 8;walkto 101 13 25;wait 10;'
        'look 180 10;count 26;wait 8;shot;' + WEAPON + ';talk;reply 1;menu synth;wait 12;shot;'
        f'pick {index};menu synth;wait 14;shot;close;wait 35;count 26;' + WEAPON + ';'
        'walkto 101 20 25;wait 8;walkto 101 20 21;wait 8;walkto 101 21 21;wait 12;shot'
    )


FRESH_ROUTES = {'start', 'rabbit-hole'}
ROUTES = {
    'rabbit-hole': (4450, ORIGIN, STATE, ROOM, STAIRS, STATE, KEY_GIFT, STATE, *campaign_paths.HOLE, STATE),
    'forge': (1100, forge(0), STATE),
    'level': (1200, LEVEL, STATE),
    'travel-city': (950, TRAVEL_CITY, FIRE_TO_CITY, STATE),
    'city': (1200, HOLMES, CITY_FIRE, STATE),
    'shard': (1050, CITY_SHARD, STATE),
    'cache': (950, CITY_CACHE, STATE),
    'ashes': (850, STATE, ASHES, STATE),
    'library': (1650, LIBRARY, STATE, MERCHANT, PAYOUT, STATE, FIRE, STATE),
    'library-progress': (1800, LIBRARY, STATE, MERCHANT, BEAR_AND_NODE, PAYOUT, STATE, FIRE, STATE),
    'return': (1750, RETURN, SHORTCUT, STATE),
    'street': (1900, NORTH, STATE, STREET, STATE, MIRROR, STATE),
    'start': (4800, ORIGIN, STATE, ROOM, STAIRS, STATE, CHESHIRE, STATE, PATROLS, GATES, STATE),
    'rabbit': (8650, 'map 52;look 180 6;walkprompt 70;shot;reply 0;wait 50;shot;walk 16;'
               'wait 90;shot;wait 36;shot;duel 185;prompt;wait 5;shot;reply 0;wait 145;'
               'count 273;cmd bs2 switch 56', STATE),
}


# "stop" alone is insufficient. A reply can have closed a different message,
# and both a victory and a defeat end a duel.
MILESTONES = {
    'forge': ('map 101 event 5 ', 'Кинжал вора +1'),
    'level': ('map 101 event 9 ', 'map 101 event 9 ', 'map 101 event 9 '),
    'travel-city': ('map 101 event 2 ', 'party to map 2 cell 24,57'),
    'start': ('map 7 event 4 ', 'map 110 event 8 ', 'party to map 1 cell 20,60',
              'party to map 1 cell 15,43', 'party to map 51 cell 54,63', 'map 51 event 95 ',
              'map 51 event 95 ', 'map 51 event 13 ', 'map 51 event 14 ', 'map 51 event 16 ',
              'party to map 52 cell 18,39'),
    'rabbit': ('map 52 event 22 ', 'map 52 event 23 ', 'battle with troop 174 ',
               'duel enemy 185 hp ', 'duel enemy 184 hp ', 'duel ended after '),
    'library': ('map 101 event 8 ', 'map 101 event 5 ', 'map 101 event 2 '),
    'library-progress': ('map 101 event 8 ', 'map 101 event 5 ', 'map 101 event 5 ', 'map 101 event 2 '),
    'return': ('party to map 1 cell 20,59', 'map 1 event 6 ', 'map 51 event 8 ',
               'party to map 51 cell 17,7', 'party to map 52 cell 18,39'),
    'street': ('party to map 2 cell 70,26', 'map 2 event 35 ', 'map 2 event 34 ', 'map 2 event 33 ',
               'map 2 event 58 ', 'map 2 event 60 '),
    'city': ('map 2 event 59 ', 'map 2 event 59 ', 'map 2 event 2 ', 'map 2 event 2 '),
    'shard': ('map 2 event 26 ', 'map 2 event 27 '),
    'cache': ('map 2 event 47 ', 'map 2 event 28 ', 'map 2 event 61 '),
    'ashes': ('party to map 101 cell 21,32',),
}


MILESTONES['rabbit-hole'] = (
    *MILESTONES['start'][:7], 'map 51 event 3 ', 'party to map 53 cell 23,78',
    'map 53 event 13 ', 'map 53 event 13 ', 'map 53 event 11 ', 'map 53 event 11 ',
)


# Longer runs preserve all intermediate evidence and finish with one save.
def combine(route, deadline, *legs):
    ROUTES[route] = (deadline, *(part for leg in legs for part in ROUTES[leg][1:]))
    MILESTONES[route] = tuple(marker for leg in legs for marker in MILESTONES[leg])


combine('town', 2300, 'street', 'city')
combine('pockets', 1650, 'shard', 'cache')
combine('refuge', 2250, 'ashes', 'library-progress', 'forge')
combine('shelter', 2000, 'ashes', 'library-progress')
combine('hub', 2700, 'cache', 'ashes', 'library-progress', 'forge')
combine('departure', 1700, 'level', 'travel-city')
campaign_paths.install(ROUTES, MILESTONES, STATE, WEAPON)
# Already returned from Nod? Go back by the bonfire, never by another
# consumption of ashes or a second XP payment.
ROUTES['market'] = (
    1550, 'map 2;look 0 10;wait 10;shot;talk;reply 0;wait 28;shot;travel go;map 101;wait 100;shot',
    *ROUTES['master'][1:], FIRE_TO_CITY, STATE,
)
MILESTONES['market'] = (
    'map 2 event 2 ', 'party to map 101 cell 21,21', *MILESTONES['master'], *MILESTONES['travel-city'],
)
# Second visit to Node after "alarm". Spend only I42's value (5000),
# retaining patrol rewards and the boss soul. The city is the third
# unlocked destination if the rabbit hole bonfire was skipped.
ROUTES['scholar'] = (
    1900,
    'map 66;look 180 10;wait 10;shot;talk;reply 0;wait 28;shot;travel go;map 101;wait 100;shot',
    'count 42;cmd bs2 hero;hero;menu hero;wait 12;shot;pick item 42;wait 26;count 42;cmd bs2 hero;shot',
    campaign_paths.walk(101, (20, 21), (20, 29), (23, 29), (23, 27)),
    'look 180 10;wait 12;shot;talk;reply 0;reply 0;wait 18;shot;reply 5000;wait 30;shot;reply 0;'
    'wait 42;cmd bs2 var 26;cmd bs2 hero;count 273;shot',
    TRAVEL_CITY, FIRE_TO_CITY, STATE,
)
MILESTONES['scholar'] = (
    'map 66 event 30 ', 'party to map 101 cell 21,21', '(item 42)', '(item 42)',
    'map 101 event 9 ', *MILESTONES['travel-city'],
)
combine('ward-loop', 4100, 'alarm', 'scholar')
# W112 unlocks the whole dagger line. As long as it is the only unlocked
# weapon line, W113 remains entry 0 after crafting it, W114 is entry 1.
ROUTES['second-forge'] = (1800, *campaign_paths.ORE_RETURN,
                          forge(1), STATE)
MILESTONES['second-forge'] = (
    'party to map 2 cell 24,57', 'map 2 event 2 ', 'party to map 101 cell 21,21',
    'map 101 event 5 ', 'Кинжал вора +2',
)
combine('blackwell', 5300, 'clinic', 'second-forge')
combine('blade', 2300, 'exchange', 'departure')
combine('fund-park', 2300, 'master', 'departure')
combine('upper', 3900, 'boulevard', 'park')


def opening_evidence(log):
    """Identify the first unexpected balance, key count or flag, regardless of chat locale."""
    chat = '\n'.join(re.findall(r'\[CHAT\] (.*)', log))
    balances = re.findall(r'^(?:Hero: actor 3, Lv 1 \(EXP 0\), souls |'
                          r'Герой: актёр 3, ур. 1 \(опыт 0\), души )(\d+);', chat, re.M)
    if balances != ['1000', '1000', '1000', '1048', '1096', '1434', '1434']:
        return f'unexpected thief balances {balances}'
    for item, expected in ((68, ['1', '0']), (49, ['1'])):
        amounts = re.findall(rf'\(item {item}\) · (?:shared bag|в общей сумке) \d+ → (\d+) ', chat)
        if amounts != expected:
            return f'item {item} expected {expected}, got {amounts}'
    for key, value in [('S515', 'on'), ('S109', 'on'), ('S29', 'on'), ('S56', 'off'),
                       ('V11', '0'), ('V38', '101'), ('V39', '0')]:
        values = re.findall(rf'^{key}  .* = (\S+)$', chat, re.M)
        if not values or values[-1] != value:
            return f'{key} = {value}'
    return None


def verify(route, output):
    """Recheck an archive, including the actual finish instead of Gradle success alone."""
    data = (output / 'shot.log').read_text(errors='replace')
    marker = missing(route, data)
    if marker:
        print(f'Incomplete route. Missing {marker!r} in {output}')
        return 1
    if not closed(data) or not (output / 'world/level.dat').is_file():
        print('Missing closed save in', output)
        return 1
    print(route, output)
    return subprocess.run(['python3', HERE / 'shot_check.py', '--logs', output / 'shot.log']).returncode


def missing(route, log):
    """Return the first missing milestone without conflating a timeout and a win."""
    if route in FRESH_ROUTES and not re.search(
            r'\[CHAT\] BS2: (?:story started on map|сюжет начат на карте) 185\.', log):
        return 'new story on map 185'
    start = 0
    for marker in MILESTONES[route]:
        found = log.find(marker, start)
        if found < 0:
            return marker
        start = found + len(marker)
    if not re.search(r'devShot: action (\d+)/\1 stop at tick', log[start:]):
        return 'final stop'
    if route == 'start':
        return opening_evidence(log)
    if route == 'rabbit-hole':
        counts = re.findall(r'\(item 47\) · (?:shared bag|в общей сумке) \d+ → (\d+) ', log)
        if counts != ['1', '0']:
            return 'one gifted and spent master key'
        if re.findall(r'\[CHAT\] V97  .* = (\d+)$', log, re.M) != ['1', '1']:
            return 'V97 remains at 1 after the second conversation'
    # Event 60 can also be the already locked door. Require the chase to
    # actually end, and distinguish the ordinary route from low SEN (V9+1).
    if route in ('street', 'town'):
        for key, value in [('S178', 'on'), ('S179', 'on'), ('S180', 'on'), ('V9', '0')]:
            if not re.search(rf'\[CHAT\] {key}  .* = {value}$', log, re.M):
                return f'{key} = {value}'
    if route in ('level', 'departure', 'fund-park', 'blade') and not re.search(
            r'\[CHAT\] (?:Hero: actor 3, Lv 6 \(EXP 950\), souls 0|Герой: актёр 3, ур. 6 \(опыт 950\), души 0);',
            log[start:]):
        return 'Lv 6, EXP 950, souls 0'
    if route in ('scholar', 'ward-loop') and not re.search(
            r'\[CHAT\] (?:Hero: actor 3, Lv 11 \(EXP 5950\)|Герой: актёр 3, ур. 11 \(опыт 5950\))',
            log[start:]):
        return 'Lv 11, EXP 5950'
    if route in ('library-progress', 'refuge', 'shelter', 'hub'):
        for key in ('S172', 'S236', 'S127', 'S128'):
            if not re.search(rf'\[CHAT\] {key}  .* = on$', log, re.M):
                return f'{key} = on'
    for key, expected in {
        'rabbit-hole': [('S129', 'on'), ('S178', 'off'), ('V31', '53')],
        'hole-lift': [('S9', 'on'), ('S10', 'off')],
        'exchange': [('V15', '273')], 'blade': [('V15', '273')],
        'clinic': [('S176', 'on'), ('S38', 'on')], 'blackwell': [('S176', 'on'), ('S38', 'on')],
        'town': [('S130', 'on')],
        'alarm': [('S84', 'on'), ('S42', 'on'), ('V31', '66')],
        'ward-loop': [('S84', 'on'), ('S42', 'on'), ('V31', '66')],
        'hospital': [('V34', '22'), ('S131', 'on')], 'rounds': [('V34', '22'), ('S131', 'on')],
        'bridge': [('S59', 'on'), ('S137', 'on')],
        'duckling': [('S60', 'on'), ('S59', 'on'), ('S137', 'on')],
        'boulevard': [('S132', 'on')], 'park': [('S182', 'on')],
        'upper': [('S132', 'on'), ('S182', 'on')],
    }.get(route, ()):
        if not re.search(rf'\[CHAT\] {key}  .* = {expected}$', log, re.M):
            return f'{key} = {expected}'
    if route == 'rabbit':
        if 'party to map 101 cell' in log:
            return 'boss victory (defeat led to the library)'
        if not re.search(r'\[CHAT\] (?:S56  .*|switch 56) = on$', log[start:], re.M):
            return 'S56 on'
    return None


def options(route):
    deadline, *sections = ROUTES[route]
    play = ';'.join([*sections, 'stop'])
    for step in play.split(';'):
        if step.strip().split()[0] == 'cmd' and not re.fullmatch(r'cmd bs2 (story|hero|(?:var|switch) [0-9]+)', step):
            raise ValueError(step)
    args = ['-PshotHud=1', '-PshotPlay=' + play, f'-PshotSideTick={deadline}']
    if route in FRESH_ROUTES:
        # Only shot.sh new clears the template's mock heroes. GameTests can leave
        # S14..S16 in story.dat, so start the new story on this disposable copy.
        args.extend(['-PshotCmdTick=50', '-PshotCmd=gamemode adventure;bs2 newgame confirm'])
    if route == 'rabbit':
        args.append('-PshotDodgeBoss=true')
    return args


def launch_mode(route, resume):
    if route in FRESH_ROUTES:
        if resume is not None:
            raise ValueError('never start a new game on an existing save')
        return ['new']
    if resume is None:
        raise ValueError('continuations require --resume PREVIOUS_OUTPUT')
    return ['-1', '--from-save', str(resume.resolve() / 'world')]


def closed(log):
    # A client timeout raises "incomplete play" before "done, closing". Keep
    # the save if the integrated server still completed its final shutdown.
    # Ignore the unrelated initial validation save before the player joins.
    _, joined, session = log.rpartition(' joined the game')
    return bool(joined and re.search(r'Stopping server.*?Saving worlds.*?All dimensions are saved',
                                     session, re.S))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('route', choices=ROUTES)
    parser.add_argument('output', type=Path)
    parser.add_argument('--resume', type=Path, help='previous output directory')
    parser.add_argument('--max-workers', default=3, type=int)
    checks = parser.add_mutually_exclusive_group()
    checks.add_argument('--check', action='store_true', help='preflight without launching')
    checks.add_argument('--verify', action='store_true', help='check a completed output offline')
    args = parser.parse_args()
    if args.verify:
        if args.resume:
            parser.error('--verify accepts an output only')
        return verify(args.route, args.output)
    try:
        launch = launch_mode(args.route, args.resume)
    except ValueError as error:
        if args.check and args.resume is None:
            launch = ['-1']
        else:
            parser.error(str(error))
    flags = options(args.route) + [f'--max-workers={args.max_workers}']
    subprocess.run(['python3', HERE / 'shot_check.py', launch[0], *flags], check=True)
    if args.check:
        return 0
    output = args.output.resolve()
    if output.is_relative_to(RUN):
        parser.error('choose an output directory outside mod/run')
    output.mkdir(parents=True, exist_ok=False)
    files = [Path(__file__), Path(campaign_paths.__file__), *sorted((ROOT / 'out/maps').glob('Map*.vox'))]
    metadata = {
        'route': args.route, 'launch': launch, 'options': flags,
        'head': subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip(),
        'sha256': {p.name: hashlib.sha256(p.read_bytes()).hexdigest() for p in files},
    }
    (output / 'run.json').write_text(json.dumps(metadata, ensure_ascii=False, indent=2))
    log = output / 'shot.log'
    started = time.time_ns()
    rc = subprocess.run([HERE / 'shot.sh', *launch, *flags],
                        env=dict(os.environ, SHOT_LOG=str(log))).returncode
    if not log.is_file():
        return rc or 1
    for png in (RUN / 'screenshots').glob('bs2mc_*.png'):
        if png.stat().st_mtime_ns >= started:
            shutil.copy2(png, output)
    data = log.read_text(errors='replace')
    if not closed(data):
        print('No proof of a clean world save in', log)
        return 1
    # Preserve a continuation even on timeout or a failed story assertion.
    shutil.copytree(RUN / 'saves/bs2shot', output / 'world')
    marker = missing(args.route, data)
    if marker:
        print(f'Incomplete route. Missing {marker!r} in {log}')
        return 1
    return rc


if __name__ == '__main__':
    raise SystemExit(main())
