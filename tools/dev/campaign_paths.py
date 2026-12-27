"""Adventure routes beyond the first bonfire. All coordinates refer to event cells."""


def walk(area, *points):
    return ';'.join(f'walkto {area} {x} {y};wait 8' for x, y in points)


def fire(flag, yaw=180):
    return (f'look {yaw} 10;wait 10;shot;talk;reply 0;wait 35;shot;talk;reply 1;wait 38;'
            f'cmd bs2 switch {flag};cmd bs2 var 31;wait 15;shot')


# Start by the lit Lutwidge bonfire. Get the soul item before turning west
# for the flask and the wall pickup. The corpse and the glowing items use
# different hit tests. Entering the street from the side gate skips this row.
SOUTH = (
    'map 2', walk(2, (31, 57), (31, 63)), 'look 0 6;wait 10;shot;walk 9;map 5;wait 92;shot',
    walk(5, (46, 5), (52, 5)), 'look 0 31;wait 10;shot;talk;wait 20;count 36;shot',
    walk(5, (44, 5), (44, 3), (43, 3)),
    'look 0 41;wait 10;shot;talk;reply 0;reply 0;wait 22;count 1;cmd bs2 var 1;shot',
    walk(5, (41, 3), (41, 5), (38, 5)), 'look 180 24;wait 10;shot;talk;wait 20;count 3;shot',
)
WEST = (
    walk(5, (43, 5), (43, 14)), 'wait 24;shot;duel 14;wait 35;cmd bs2 hero;shot',
    walk(5, (42, 14), (42, 18), (21, 18)), 'look 180 6;wait 10;shot',
)
HOSPITAL = (
    walk(5, (21, 12)), 'wait 24;shot;duel 14;wait 32;cmd bs2 hero;shot',
    walk(5, (21, 8), (20, 8)), 'look 180 5;wait 12;shot;talk;map 12;wait 108;shot',
    walk(12, (14, 20), (13, 20), (13, 11), (14, 11)),
    'look 180 8;wait 12;shot;talk;reply 0;menu shop;wait 18;shot;close;reply 0;wait 30;shot',
    walk(12, (21, 11), (21, 9)), 'look 180 5;cmd bs2 var 34;wait 12;shot',
    # With normal SEN and V34=0, the first 22 attempts use page 0.
    # After that the same action uses page 1. No switch or variable writes.
    'talk;wait 24;' * 22 + 'cmd bs2 var 34;wait 12;shot;talk;map 66;wait 116;shot',
    walk(66, (21, 27)), 'look 180 8;wait 10;shot;talk;wait 20;cmd bs2 switch 42;shot',
    walk(66, (22, 27), (22, 21), (21, 21)), fire(131),
)

# Leave the west street instead of visiting the hospital.
# Avoid the pack in the middle of the district. Taking the flanking streets
# exposes the approach to the Dodgson bridge and the hidden pickup on e33.
RIVER = (
    walk(5, (20, 18), (20, 23), (13, 23), (13, 29)), 'shot',
    walk(5, (18, 29), (18, 41), (19, 41), (19, 52), (18, 52)),
    'look 90 31;wait 10;shot;talk;wait 24;count 23;shot',
    walk(5, (19, 52), (19, 56), (1, 56)),
    'look 90 5;wait 10;shot;walk 9;map 58;wait 110;shot',
    walk(58, (78, 28), (60, 28), (42, 28), (37, 28)), 'look 90 6;cmd bs2 switch 4;wait 10;shot',
)

# T175 opens with two E11s in addition to E186. The party must finish all
# three. S59 removes both fog gates, including the one on the cemetery side.
BRIDGE = (
    'map 58;look 90 6;walkprompt 20;shot;reply 0;wait 50;shot;walk 14;wait 110;shot',
    'duel 11;duel 11;duel 186;prompt;shot;reply 0;wait 135;cmd bs2 switch 59;count 197;shot',
    walk(58, (22, 28), (1, 28)), 'look 90 6;walk 9;map 33;wait 110;shot',
    walk(33, (68, 92), (33, 92)), fire(137),
)


# At S4 (not Hollow) the parallel check CE8 makes two books visible.
# Read the eastern one before the fog. Winning with S60 awards tale I197.
DUCKLING = (
    'map 58', walk(58, (39, 28), (39, 27)), 'look 180 10;wait 10;shot;talk;reply 0;wait 80;shot',
    'cmd bs2 switch 60', walk(58, (39, 28), (37, 28)),
)


# Alternative investment at V11=1. The rare soul can be kept for the west
# route or used to buy the first of two keys for the park. One key is
# consumed by 5/e21. The corpse on the far side supplies the next one.
MASTER = (
    'map 101;count 273;count 47;cmd bs2 hero;hero;menu hero;wait 10;shot;pick item 273;wait 26;count 273',
    walk(101, (20, 21), (20, 25), (13, 25)),
    'look 180 8;wait 12;shot;talk;reply 0;menu shop;pick 0;menu shop_buy;wait 12;shot;'
    'pick 6;menu shop_buy_count;wait 12;shot;pick 0;menu shop_buy;wait 12;shot;close;menu shop;'
    'close;wait 32;shot;count 47;cmd bs2 hero',
    walk(101, (20, 25), (20, 21), (21, 21)),
)

EAST = (
    'map 2;count 47', walk(2, (31, 57), (31, 63)), 'look 0 5;walk 9;map 5;wait 100;shot',
    walk(5, (48, 1), (48, 15)), 'wait 24;shot;duel 14;wait 24;shot',
    walk(5, (48, 17)), 'wait 24;duel 14;wait 38;cmd bs2 hero;shot',
    walk(5, (64, 17), (64, 22)), 'look 0 6;wait 10;shot;walk 10;wait 30;count 47;shot',
    walk(5, (64, 26), (65, 26)), 'look -90 41;wait 10;shot;talk;reply 0;reply 0;wait 20;count 47;shot',
    walk(5, (65, 34), (72, 34), (72, 38), (77, 38), (77, 42)), 'shot',
    walk(5, (83, 42), (83, 49), (86, 49)), 'wait 28;shot;duel 16;wait 32;shot',
    walk(5, (86, 56), (84, 56), (84, 61), (79, 61), (79, 63), (71, 63), (71, 67), (69, 67), (69, 70)),
    'look 0 5;wait 10;shot;walk 9;map 4;wait 106;shot',
)

BOULEVARD = (
    'map 4', walk(4, (6, 11), (10, 11), (10, 15), (20, 15), (20, 20)), 'shot',
    walk(4, (35, 20), (35, 12), (44, 12), (44, 11), (47, 11)), 'wait 20;shot;duel 12;wait 36;shot',
    walk(4, (49, 11), (49, 1)), 'look 180 5;wait 10;shot;walk 9;map 6;wait 110;shot;count 47',
    'look 180 5;walk 8;wait 20;shot;talk;wait 35;count 47', walk(6, (37, 68), (38, 68), (38, 67), (37, 67)), fire(132),
)

# Crossing the west seam at y=48 is intentional. Normal SEN keeps the
# nightmare patrols asleep. Replace the master key before entering map 8.
PARK = (
    'map 6', walk(6, (38, 67), (38, 63), (41, 63)), 'look -90 31;wait 10;shot;talk;wait 24;count 9;shot',
    walk(6, (41, 58), (5, 58), (5, 48), (68, 48), (68, 45)),
    'look 180 31;wait 10;shot;talk;wait 24;count 47;shot',
    walk(6, (68, 48), (59, 48), (59, 39), (42, 39)), 'look 90 31;wait 10;shot;talk;wait 20;count 40;shot',
    walk(6, (42, 32), (26, 32), (26, 8), (39, 8), (39, 1)),
    'look 180 5;wait 10;shot;walk 9;map 8;wait 110;cmd bs2 switch 182;wait 12;shot',
)


# First meeting with the chest at V11=1. The key-item list for command 104
# is sorted: non-consumable ashes I67 first, boss soul I273 second. The
# equipped dagger is not a bag entry, so W288 becomes the first candidate.
EXCHANGE = (
    'map 101;count 67;count 273;cmd bs2 switch 31',
    walk(101, (23, 21), (23, 25), (31, 25)), 'look 180 12;wait 12;shot;talk;wait 35;shot',
    'talk;reply 0;reply 0;reply 0;prompt;wait 12;shot;reply 1;wait 36;count 273;cmd bs2 var 15;shot',
)
BACK_TO_FIRE = walk(101, (23, 25), (23, 21), (21, 21))


# The second gift unlocks the red door before the mirror removes the
# knight's introductory page. Keep a separate save from the candy route.
HOLE = (
    walk(51, (29, 61), (23, 61), (23, 59)),
    'look 180 5;wait 12;shot;talk;map 53;wait 108;shot;count 47;cmd bs2 switch 178',
    walk(53, (23, 64), (26, 64), (26, 60), (31, 60), (31, 58), (40, 58)), 'shot',
    walk(53, (40, 59), (48, 59), (48, 52), (50, 52)), fire(129),
    walk(53, (53, 52)), 'look 180 8;wait 12;shot;talk;reply 0;reply 0;reply 0;reply 0;'
    'wait 32;cmd bs2 var 97;shot;talk;reply 0;reply 0;reply 0;reply 0;wait 34;cmd bs2 var 97;shot',
)


# Leave the knight over the lower western passage, then go around the
# plaque to step onto the lift. Do not issue movement inputs during ascent.
LIFT = (
    'map 53', walk(53, (48, 52), (48, 59), (40, 59), (40, 58), (31, 58), (31, 54)), 'shot',
    walk(53, (26, 54), (26, 55), (22, 55), (22, 51), (11, 51), (11, 39)),
    'wait 25;shot;duel 9;wait 35;cmd bs2 hero;shot',
    walk(53, (7, 39), (7, 25), (8, 25)), 'look 180 5;walk 8;map 55;wait 110;cmd bs2 switch 10;shot',
    walk(55, (13, 84)), 'look 180 10;wait 10;shot;talk;reply 0;wait 25;shot',
    walk(55, (12, 84), (12, 81), (13, 81), (13, 78)), 'look 180 5;wait 8;shot;walk 7;'
    'wait 72;shot;cell 55 13 8;wait 65;cmd bs2 switch 9;cmd bs2 switch 10;shot',
)


# Only after resting at 66/e30. The lever brings three patrols into the
# entrance of this room. Save one return bone for a way around all three.
ALARM = (
    'map 66;cmd bs2 var 31;count 18', walk(66, (5, 21)),
    'look 90 31;wait 12;shot;talk;wait 24;count 18;shot',
    walk(66, (30, 21), (52, 21), (52, 35), (40, 35)),
    'look 180 9;wait 12;shot;talk;map 67;wait 104;shot;cmd bs2 switch 84',
    walk(67, (53, 18), (51, 18)),
    'look 90 41;wait 12;shot;talk;reply 0;reply 0;wait 25;count 42;shot',
    walk(67, (55, 18), (55, 10), (52, 10)),
    'look 90 41;wait 12;shot;talk;reply 0;reply 0;wait 25;count 27;shot',
    walk(67, (53, 10), (53, 9)),
    'look 180 14;wait 12;shot;talk;reply 0;wait 95;cmd bs2 switch 84;cmd bs2 switch 42;shot',
    'hero;menu hero;wait 15;shot;pick item 18;map 66;wait 118;count 18;cmd bs2 var 31;shot',
)


# From the city before S59, while Blackwell is still here and sane.
# Enter through the west side after the first district loot was taken.
CLINIC = (
    'map 2;count 18;count 26;cmd bs2 switch 176', walk(2, (31, 57), (31, 63)),
    'look 0 6;wait 10;shot;walk 9;map 5;wait 100;shot',
    walk(5, (46, 3), (42, 3), (42, 5)), *WEST,
    walk(5, (20, 18), (20, 23), (11, 23), (11, 16)),
    'look 180 10;wait 10;shot;talk;reply 0;reply 0;reply 0;reply 0;reply 0;reply 0;wait 25;'
    'cmd bs2 switch 176;shot;talk;reply 0;reply 0;reply 0;menu shop;wait 15;shot;'
    'pick 0;menu shop_buy;wait 12;shot;pick 1;menu shop_buy_count;wait 10;shot;'
    'pick 0;menu shop_buy;wait 12;shot;close;menu shop;close;wait 28;count 6;cmd bs2 hero;shot',
    walk(5, (11, 29), (18, 29), (19, 29)), 'wait 24;shot;duel 14;wait 40;cmd bs2 hero;shot',
    walk(5, (18, 29), (18, 32), (23, 32), (23, 28), (26, 28)),
    'wait 45;shot;duel 11;wait 32;cmd bs2 switch 38;cmd bs2 hero;shot',
    walk(5, (28, 28)), 'look 180 31;wait 12;shot;talk;wait 25;count 26;shot',
)

# A remaining return bone takes us to the last city landing. The free
# upgrade needs the three shards together. Reserve I27 for W116.
ORE_RETURN = (
    'map 5;count 18;cmd bs2 var 31;hero;menu hero;wait 15;shot;pick item 18;map 2;wait 125;count 18;shot',
    'look 0 10;wait 12;shot;talk;reply 0;wait 28;shot;travel go;map 101;wait 110;shot',
)


def install(routes, milestones, state, weapon):
    def add(name, deadline, path, markers):
        routes[name] = (deadline, *path, state)
        milestones[name] = tuple(markers)

    south = ('party to map 5 cell 46,1', 'map 5 event 155 ', 'map 5 event 136 ', 'map 5 event 157 ')
    west = ('duel enemy 14 hp ', 'duel ended after ')
    ward = (*west, 'map 5 event 23 ', 'party to map 12 cell 14,23', 'map 12 event 7 ',
            *('map 12 event 3 ',) * 23, 'party to map 66 cell 21,43', 'map 66 event 4 ',
            'map 66 event 30 ', 'map 66 event 30 ')
    river = ('map 5 event 33 ', 'party to map 58 cell 78,27')
    add('district', 2000, (*SOUTH, state, *WEST), (*south, *west))
    add('hospital', 3000, HOSPITAL, ward)
    add('rounds', 4100, (*SOUTH, state, *WEST, state, *HOSPITAL), (*south, *west, *ward))
    add('river', 1700, ('map 5', *RIVER), river)
    add('west', 3100, (*SOUTH, state, *WEST, state, *RIVER), (*south, *west, *river))
    pack = ('battle with troop 175 ', 'duel enemy 11 hp ', 'duel ended after ',
            'duel enemy 11 hp ', 'duel ended after ', 'duel enemy 186 hp ', 'duel ended after ')
    graveyard = ('party to map 33 cell 68,93', 'map 33 event 14 ', 'map 33 event 14 ')
    add('bridge', 18000, BRIDGE, (*pack, *graveyard))
    add('duckling', 18400, (*DUCKLING, *BRIDGE), ('map 58 event 16 ', *pack, '(item 197)', *graveyard))
    add('exchange', 1050, (*EXCHANGE, weapon, BACK_TO_FIRE),
        ('map 101 event 12 ', 'map 101 event 12 ', 'Вострый клинок'))
    add('master', 980, MASTER, ('(item 273)', 'map 101 event 5 ', '(item 47)'))
    add('east', 3400, EAST, ('party to map 5 cell 46,1', *west, *west, 'map 5 event 21 ',
                            'map 5 event 13 ', 'duel enemy 16 hp ', 'duel ended after ', 'party to map 4 cell 6,1'))
    add('boulevard', 2300, BOULEVARD, ('duel enemy 12 hp ', 'duel ended after ', 'party to map 6 cell 37,73',
                                      'map 6 event 3 ', 'map 6 event 6 ', 'map 6 event 6 '))
    add('park', 1900, PARK, ('map 6 event 35 ', 'map 6 event 40 ', 'map 6 event 42 ', 'party to map 8 cell 36,71'))
    add('hole-lift', 3000, LIFT,
        ('duel enemy 9 hp ', 'duel ended after ', 'map 53 event 33 ', 'party to map 55 cell 13,96',
         'map 55 event 5 ', 'map 55 event 3 '))
    add('alarm', 2200, ALARM,
        ('map 66 event 40 ', '(item 18)', 'map 66 event 24 ', 'party to map 67 cell 53,23',
         'map 67 event 16 ', '(item 42)', 'map 67 event 17 ', '(item 27)', 'map 67 event 21 ',
         'party to map 66 cell 21,21', '(item 18)'))
    add('clinic', 3500, CLINIC, ('party to map 5 cell 46,1', *west, 'map 5 event 56 ', 'map 5 event 56 ',
                               '(item 6)', *west, 'map 5 event 57 ', 'duel enemy 11 hp ', 'duel ended after ',
                               'map 5 event 158 ', '(item 26)'))
