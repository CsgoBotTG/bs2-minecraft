"""python3 tools/dev/campaign_test.py. No game data or running client needed."""
import unittest
from pathlib import Path
from unittest.mock import patch

import campaign_run
import shot_check


class CampaignTest(unittest.TestCase):
    def test_missing_milestones(self):
        self.assertEqual(set(campaign_run.ROUTES), set(campaign_run.MILESTONES))
        markers = list(campaign_run.MILESTONES['rabbit'])
        stop = 'devShot: action 9/9 stop at tick 560'
        self.assertEqual(campaign_run.missing('rabbit', '\n'.join(markers)), 'final stop')
        defeat = '\n'.join(markers + ['BS2: party to map 101 cell 21,32', stop])
        self.assertIn('defeat', campaign_run.missing('rabbit', defeat))
        for flag in ('S56  Победа', 'switch 56'):
            log = '\n'.join(markers + ['[CHAT] ' + flag + ' = on', stop])
            self.assertIsNone(campaign_run.missing('rabbit', log))
            self.assertEqual(campaign_run.missing('rabbit', log.replace('= on', '= off')), 'S56 on')

    def test_a_locked_door_or_low_sen_is_not_a_completed_chase(self):
        rows = [*campaign_run.MILESTONES['street']]
        for key in ('S178', 'S179', 'S180'):
            rows.append(f'[CHAT] {key}  flag = on')
        rows.extend(('[CHAT] V9  progress = 0', 'devShot: action 69/69 stop at tick 900'))
        log = '\n'.join(rows)
        self.assertIsNone(campaign_run.missing('street', log))
        for bad in (log.replace('S179  flag = on', 'S179  flag = off'),
                    log.replace('progress = 0', 'progress = 1')):
            self.assertIsNotNone(campaign_run.missing('street', bad))

    def test_confirmation_is_only_on_fresh_copy(self):
        previous = Path('/closed/leg')
        for route in campaign_run.FRESH_ROUTES:
            self.assertEqual(campaign_run.launch_mode(route, None), ['new'])
            with self.assertRaises(ValueError):
                campaign_run.launch_mode(route, previous)
        for route in campaign_run.ROUTES.keys() - campaign_run.FRESH_ROUTES:
            with self.subTest(route=route):
                self.assertEqual(campaign_run.launch_mode(route, previous),
                                 ['-1', '--from-save', str(previous.resolve() / 'world')])
                with self.assertRaises(ValueError):
                    campaign_run.launch_mode(route, None)
                self.assertNotIn('newgame', ' '.join(campaign_run.options(route)))

    def test_closed_incomplete_leg_is_preserved(self):
        saved = 'Stopping server\nSaving worlds\nAll dimensions are saved\n'
        timeout = 'Dev joined the game\ndevShot: incomplete play at action 1\n'
        self.assertFalse(campaign_run.closed(saved + timeout + 'BUILD FAILED'))
        self.assertTrue(campaign_run.closed(timeout + saved + 'BUILD FAILED'))
        self.assertFalse(campaign_run.closed(timeout + 'Stopping server\nSaving worlds'))
        self.assertEqual(campaign_run.missing('start', timeout + saved),
                         'new story on map 185')

    def test_normal_inputs(self):
        for route in campaign_run.ROUTES:
            with self.subTest(route=route):
                flags = campaign_run.options(route)
                props = shot_check.properties(flags)
                allowed = {'shotPlay', 'shotSideTick', 'shotHud', 'shotDodgeBoss'}
                if route in campaign_run.FRESH_ROUTES:
                    allowed.update(('shotCmd', 'shotCmdTick'))
                    self.assertEqual('gamemode adventure;bs2 newgame confirm', props['shotCmd'])
                self.assertFalse(props.keys() - allowed)
                maps = set()
                steps = props['shotPlay'].split(';')
                self.assertEqual(steps[-1], 'stop')
                self.assertEqual(steps.count('stop'), 1)
                minimum = 170
                for step in steps:
                    minimum += max(1, shot_check.check_step(step, maps))
                self.assertLess(minimum, int(props['shotSideTick']))
                self.assertTrue(maps)

    def test_reject_cheats(self):
        for command in ('bs2 god on', 'bs2 switch 56 on', 'bs2 var 38 0', 'bs2 item 3 1',
                        'bs2 enter 2', 'bs2 souls 500', 'tp @s 0 100 0', 'damage @s 100'):
            with self.subTest(command=command), patch.dict(campaign_run.ROUTES, {
                'bad': (900, 'map 2;cmd ' + command),
            }):
                with self.assertRaises(ValueError):
                    campaign_run.options('bad')

    def test_bear_and_node_exchange_precedes_the_zero_balance_gift(self):
        for route in ('library', 'library-progress', 'refuge', 'shelter', 'hub'):
            actions = shot_check.properties(campaign_run.options(route))['shotPlay'].split(';')
            after_shop = actions[actions.index('menu shop'):actions.index('cmd bs2 switch 236')]
            self.assertEqual(after_shop.count('reply 0'), 2 if route == 'library' else 6)
            self.assertEqual('cmd bs2 switch 172' in after_shop, route != 'library')

    def test_level_preserves_the_boss_soul(self):
        play = shot_check.properties(campaign_run.options('level'))['shotPlay']
        self.assertEqual([s for s in play.split(';') if s.startswith('pick item')],
                         ['pick item 35', 'pick item 36', 'pick item 36'])
        log = '\n'.join(campaign_run.MILESTONES['level']) + (
            '\n[CHAT] Hero: actor 3, Lv 6 (EXP 950), souls 0; HP 850/850'
            '\ndevShot: action 82/82 stop at tick 890')
        self.assertIsNone(campaign_run.missing('level', log))
        self.assertIsNotNone(campaign_run.missing('level', log.replace('950', '900')))

    def test_boss_soul_has_mutually_exclusive_uses(self):
        for route in ('departure', 'blade', 'fund-park', 'market'):
            with self.subTest(route=route):
                actions = shot_check.properties(campaign_run.options(route))['shotPlay'].split(';')
                self.assertEqual(actions.count('pick item 273'), int(route in ('fund-park', 'market')))
                self.assertEqual(actions.count('pick 6'), int(route in ('fund-park', 'market')))
                self.assertEqual(actions.count('cmd bs2 var 15'), int(route == 'blade'))
                self.assertEqual(actions.count('reply 950'), int(route != 'market'))
                self.assertNotIn('pick item 67', actions)

    def test_ward_retreat_and_second_level_use_no_boss_soul(self):
        retreat = shot_check.properties(campaign_run.options('alarm'))['shotPlay'].split(';')
        self.assertEqual([s for s in retreat if s.startswith('pick item')], ['pick item 18'])
        self.assertLess(retreat.index('map 67'), retreat.index('pick item 18'))
        train = shot_check.properties(campaign_run.options('scholar'))['shotPlay'].split(';')
        self.assertEqual([s for s in train if s.startswith('pick item')], ['pick item 42'])
        self.assertEqual(train.count('reply 5000'), 1)
        log = '\n'.join(campaign_run.MILESTONES['scholar']) + (
            '\n[CHAT] Hero: actor 3, Lv 11 (EXP 5950), souls 340;'
            '\ndevShot: action 75/75 stop at tick 1000')
        self.assertIsNone(campaign_run.missing('scholar', log))
        self.assertIsNotNone(campaign_run.missing('scholar', log.replace('5950', '950')))

    def test_opening_rewards_require_the_key_to_be_spent_and_a_single_payout(self):
        for hero, bag in [('Hero: actor 3, Lv 1 (EXP 0), souls ', 'shared bag'),
                          ('Герой: актёр 3, ур. 1 (опыт 0), души ', 'в общей сумке')]:
            rows = [hero + str(n) + '; HP 538/538' for n in (1000, 1000, 1000, 1048, 1096, 1434, 1434)]
            for item, amount in [(68, 1), (68, 0), (49, 1)]:
                rows.append(f'item (item {item}) · {bag} {amount} → {amount} (max 99)')
            for flag, value in [('S515', 'on'), ('S109', 'on'), ('S29', 'on'), ('S56', 'off'),
                                ('V11', 0), ('V38', 101), ('V39', 0)]:
                rows.append(f'{flag}  label = {value}')
            log = '\n'.join('[CHAT] ' + line for line in rows)
            self.assertIsNone(campaign_run.opening_evidence(log))
            for bad in (log.replace('→ 0', '→ 1'), log.replace('1048', '1096'),
                        log.replace('V39  label = 0', 'V39  label = 1')):
                self.assertIsNotNone(campaign_run.opening_evidence(bad))

    def test_new_hero_through_gates(self):
        play = shot_check.properties(campaign_run.options('start'))['shotPlay']
        progress = [step for step in play.split(';') if step.startswith(('map ', 'duel ', 'count '))]
        self.assertEqual(progress, [
            'map 7', 'map 110', 'map 1', 'count 68', 'count 68', 'map 51', 'count 49',
            'duel 1', 'duel 1', 'duel 5', 'map 52',
        ])


if __name__ == '__main__':
    unittest.main()
