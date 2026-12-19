package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.data.RObject;
import dev.bs2mc.rpg.Synthesis;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Runs the original pages. Stand in for UI selections, hero EXP, teleports and battle outcomes. */
class HubEventsTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private final ArrayDeque<Integer> answers = new ArrayDeque<>();
    private final List<Integer> menus = new ArrayList<>(), goods = new ArrayList<>();
    private List<Integer> destination;
    private int answer, exp, synthesis, battle, mirrorEffects, mirrorReveals;
    private String lastFace;

    @BeforeEach
    void start() {
        assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setVar(38, 100);
    }

    @AfterEach void reset() { EventMotion.reset(); }
    @Override public StoryState state() { return state; }
    @Override public int currentMap() { return destination == null ? 0 : destination.getFirst(); }
    @Override public void transfer(int map, int x, int y, int dir) { destination = List.of(map, x, y, dir); }
    @Override public void hero(String what, int amount, int unused) {
        assertEquals("exp", what);
        exp += amount;
    }

    @Override public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
        lastFace = face;
        answer = choices.isEmpty() ? 0 : answers.removeFirst();
        if (cancel == Interpreter.NUMBER_INPUT) {
            assertEquals(List.of("0", String.valueOf(gold()), "6"), choices);
        } else if (!choices.isEmpty()) {
            menus.add(choices.size());
            assertTrue(answer >= 0 && answer < choices.size());
        }
    }

    @Override public BooleanSupplier shop(List<int[]> entries, boolean purchaseOnly) {
        assertFalse(purchaseOnly, "A Dream Library shop must allow selling");
        for (int[] entry : entries) goods.add(entry[1]);
        return null;
    }

    @Override public BooleanSupplier script(String code, int map, int id) {
        if (code.contains("Scene_ItemSynthesis")) synthesis++;
        return Interpreter.Host.super.script(code, map, id);
    }

    @Override public BooleanSupplier route(int target, RObject route, int map, int id) {
        if (currentMap() > 0) assertEquals(currentMap(), map, "Route on departed map, target " + target);
        if (target < 0) return null;
        var event = StoryData.event(map, target == 0 ? id : target);
        return EventMotion.start(map, event, state.page(map, event), route);
    }

    @Override public void balloon(int target, int id, int map, int event) {
        if (map == 2 && event == 58 && target == 49 && id == 1) {
            var actor = EventMotion.of(2, StoryData.event(2, 49), page(2, 49));
            assertArrayEquals(new int[] {31, 23}, EventMotion.cell(2, 49));
            assertFalse(actor.through);
            assertFalse(actor.graphic.isBlank());
            mirrorReveals++;
        }
    }

    @Override public int animation(int target, int effect, int map, int id) {
        if (map == 2 && target == 7 && effect == 109) mirrorEffects++;
        return 0;
    }

    @Override public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int map, int id) {
        battle = troop;
        return () -> 0;
    }

    private StoryData.Page page(int map, int id) {
        return state.page(map, StoryData.event(map, id));
    }

    private void expectPage(int map, int id, int index) {
        assertSame(StoryData.event(map, id).pages().get(index), page(map, id));
    }

    private void play(int map, int id, int... selections) {
        for (int value : selections) answers.add(value);
        run(map, new Interpreter(this, map, id, page(map, id).list()));
    }

    private void run(int map, Interpreter in) {
        for (int tick = 0; tick < 1500 && in.running(); tick++) {
            in.tick();
            if (in.awaiting()) in.answer(answer);
            EventMotion.tick(currentMap() > 0 ? currentMap() : map, state, List.of());
        }
        assertFalse(in.running(), in::where);
        assertTrue(answers.isEmpty(), "Unused answers");
        assertEquals(0, in.skipped(), () -> in.skippedKinds().toString());
    }

    private final List<String> uses = new ArrayList<>();
    @Override public void itemUsed(int id, int count) { uses.add(id + "x" + count); }

    @Override public int gameData(int type, int who, int param, int map, int id) {
        if (type == 5 && who == -1 && param == 2 && map == 171) return 8;
        return Interpreter.Host.super.gameData(type, who, param, map, id);
    }

    @Test void libraryAscentAfterFirstReply() { ascent(0); }
    @Test void libraryAscentAfterSecondReply() { ascent(1); }

    private void ascent(int choice) {
        state.setVar(11, 9);
        run(101, new Interpreter(this, 101, 0, StoryData.common(34).list()));
        assertFalse(state.sw(501));
        expectPage(101, 6, 0);
        state.setVar(11, 10);
        run(101, new Interpreter(this, 101, 0, StoryData.common(34).list()));
        assertTrue(state.sw(501) && state.sw(172) && state.sw(577));
        expectPage(101, 6, 0);
        play(101, 15, choice);
        assertFalse(state.sw(501));
        assertTrue(state.sw(502) && state.sw(174));
        run(101, new Interpreter(this, 101, 0, StoryData.common(34).list()));
        assertFalse(state.sw(501));
        expectPage(101, 6, 1);
        play(101, 6);
        assertEquals(List.of(48, 14, 178, 0), destination);
        play(48, 2);
        assertEquals(List.of(101, 21, 12, 0), destination);
        play(101, 6);
        play(48, 3);
        assertEquals(List.of(171, 16, 16, 8), destination);
        play(171, 2);
        assertEquals(List.of(172, 12, 14, 2), destination);
        var fog = StoryData.event(172, 46);
        var page = state.page(172, fog);
        play(172, 46, 1);
        assertEquals(EventMotion.Contact.BUMP, EventMotion.contact(172, fog, page));
        assertEquals(255, EventMotion.of(172, fog, page).opacity);
        play(172, 46, 0);
        assertEquals(EventMotion.Contact.NONE, EventMotion.contact(172, fog, page));
        assertTrue(EventMotion.of(172, fog, page).transparent);
        assertEquals(0, EventMotion.of(172, fog, page).opacity);
        play(172, 45);
        assertEquals(List.of(175, 10, 23, 8), destination);
        for (int visit = 1; visit <= 3; visit++) {
            state.setVar(8, visit);
            expectPage(175, 6, visit - 1);
        }
        state.setSw(514, true);
        expectPage(101, 6, 2);
    }

    @Test void travelPinsUseChartPositionsRatherThanLandingCells() {
        var fires = Bonfires.all();
        assertEquals(36, fires.size());
        for (var fire : fires) assertNotNull(fire.pin(), fire.name());
        assertEquals(new Bonfires.Pin(435, 50), fires.getFirst().pin());
        assertEquals(new Bonfires.Pin(180, 150), fires.get(2).pin());
        assertEquals(53, fires.get(2).mapId());
        assertEquals(new Bonfires.Pin(440, 240), fires.getLast().pin());
    }

    @Test void scriptReportsActualQuantityOnceAndSkipsEmptyUses() {
        state.add('i', 9, 3);
        for (int n : List.of(0, 2, 5, 1)) {
            state.setVar(204, n);
            var cmd = new StoryData.Cmd(355, 0, List.of("$game_party.gain_item($data_items[9], -$game_variables[204])"));
            run(101, new Interpreter(this, 101, 0, List.of(cmd)));
        }
        assertEquals(List.of("9x2", "9x1"), uses);
        assertEquals(0, state.count('i', 9));
    }

    private final List<String> notices = new ArrayList<>();

    @Override public void info(char kind, int id, int count) { notices.add("" + kind + id + ":" + count); }

    @Test
    void firstBossSoulCanBeExchangedOnceWithoutSpendingAshes() {
        state.setSw(22, true);
        state.add('i', 67, 1);
        StoryBattle.grantDrops(this, List.of(185), false, () -> 0);
        assertEquals(0, state.count('i', 273));
        StoryBattle.grantDrops(this, List.of(184), false, () -> 0.999);
        assertEquals(1, state.count('i', 273));
        assertEquals(List.of("i273:1"), notices);
        assertNull(page(101, 12));
        state.setVar(11, 1);
        play(101, 12);
        assertTrue(state.sw(31));
        play(101, 12, 1);
        assertTrue(state.self(101, 12, "A"));
        assertEquals(273, state.var(15));
        assertEquals(0, state.count('i', 273));
        assertEquals(1, state.count('w', 288));
        assertEquals(1, state.count('i', 67));
    }

    @Test
    void restRefillsSilentlyThenTheBloodyKeyIsAnnounced() {
        state.setSw(22, true);
        state.setVar(1, 3);
        state.setVar(2, 2);
        state.add('i', 1, 1);
        answers.add(1);
        run(101, new Interpreter(this, 101, 2, StoryData.common(1).list()));
        assertEquals(3, state.count('i', 1));
        assertEquals(2, state.count('i', 2));
        assertTrue(state.sw(22));
        assertTrue(uses.isEmpty());
        assertEquals(List.of(), notices);
        answers.add(0);
        run(1, new Interpreter(this, 1, 9, StoryData.event(1, 9).pages().getFirst().list()));
        assertEquals(1, state.count('i', 68));
        assertEquals(List.of("i68:1"), notices);
    }

    @Test
    void ashesRespectBothRestrictionsThenSpendSoulsWithoutCountingADeath() {
        state.setVar(11, 1);
        addGold(6434);
        var ashes = StoryData.common(36).list();
        for (int blocked : List.of(675, 518)) {
            state.setSw(blocked, true);
            var attempt = new Interpreter(this, 2, 0, ashes);
            attempt.sourceItem(67);
            run(2, attempt);
            assertTrue(uses.isEmpty());
            assertNull(destination);
            assertEquals(6434, gold());
            assertFalse(state.sw(28));
            state.setSw(blocked, false);
        }
        var use = new Interpreter(this, 2, 0, ashes);
        use.sourceItem(67);
        run(2, use);
        assertEquals(List.of("67x1"), uses);
        assertEquals(List.of(101, 21, 32, 2), destination);
        assertEquals(0, gold());
        assertTrue(state.sw(28));
        assertEquals(1, state.var(11));
        assertEquals(0, state.var(39));
        expectPage(101, 9, 0);
    }

    @Test
    void archiveOpensAfterGreetingAndKeepsItsOwnNodPages() {
        assertNull(page(101, 9));
        expectPage(181, 7, 0); // direct visits still show the archive's original warning
        expectPage(152, 38, 0);
        expectPage(152, 39, 0);
        state.setVar(11, 1);
        expectPage(101, 9, 0);
        expectPage(152, 38, 0);
        expectPage(152, 39, 0);
        play(101, 9);
        assertTrue(state.sw(174));
        for (int i = 0; i < 2; i++) {
            expectPage(152, 38 + i, 1);
            assertTrue(page(152, 38 + i).characterName().isEmpty());
            play(152, 31 + i);
            assertEquals(List.of(181, 23, 20, 0), destination);
            expectPage(181, 7, 0);
            play(181, 7);
            assertEquals("ノーデ", lastFace);
            play(181, 4 + i);
            assertEquals(List.of(152, 1, 14, 0), destination);
        }
        state.setSw(491, true);
        expectPage(181, 7, 1);
        state.setVar(46, 31);
        expectPage(181, 7, 2);
        state.setSw(166, true);
        expectPage(181, 7, 3);
    }

    @Test
    void nodRequiresProgressAndTwoVisitsBeforeSpendingSouls() {
        assertNull(page(101, 9));
        state.setVar(11, 1);
        expectPage(101, 9, 0);
        play(101, 9);
        assertTrue(state.sw(174));
        expectPage(101, 9, 1);
        play(101, 9);
        assertTrue(state.self(101, 9, "A"));
        assertTrue(menus.isEmpty());
        expectPage(101, 9, 2);
        addGold(120);
        play(101, 9, 0, 0);
        assertEquals(120, gold());
        assertEquals(0, exp);
        play(101, 9, 0, 50);
        assertEquals(70, gold());
        assertEquals(50, exp);
        assertTrue(state.sw(22));
        play(101, 9, 0, 1000);           // 103 clamps the answer to the remaining souls
        assertEquals(0, gold());
        assertEquals(120, exp);
        play(101, 9, 1);
        play(101, 9, 5);                 // consecutive 102s at #346 and #372 are a single six-way menu
        assertEquals(List.of(6, 6, 6, 6, 6), menus);
        assertEquals(List.of(9, 10, 11, 12, 13, 14, 15, 16), goods);
    }

    @Test
    void libraryTorchPagesKeepTheirBasesAndLightInProgressOrder() {
        var old = new ArrayList<MapEvents.Place>();
        MapEvents.libraryTorches(old);
        MapEvents.libraryTorches(old);
        assertEquals(10, old.size());
        assertEquals(10, old.stream().map(MapEvents.Place::x).distinct().count());
        for (int progress = 0; progress <= 10; progress++) {
            state.setVar(11, progress);
            for (int id = 21; id <= 30; id++) {
                var torch = StoryData.event(101, id);
                assertEquals(id - 4, torch.x());
                assertEquals(8, torch.y());
                assertFalse(Bonfires.is(torch));
                var page = page(101, id);
                assertEquals("!_篝火", page.characterName());
                assertEquals(0, page.characterIndex());
                assertTrue(page.list().stream().allMatch(command -> command.code() == 0));
                var motion = EventMotion.of(101, torch, page);
                assertEquals(progress >= id - 20, MapEvents.emitsLight(page.characterName(), page.characterIndex(), motion.dir));
            }
        }
        EventMotion.forget(101);
        for (int id = 21; id <= 30; id++) {
            var torch = StoryData.event(101, id);
            var page = page(101, id);
            assertTrue(MapEvents.emitsLight(page.characterName(), page.characterIndex(), EventMotion.of(101, torch, page).dir));
        }
    }

    @Test
    void covenantFirstUpgradeAndSleepPagePriority() {
        state.setVar(11, 1);
        state.setSelf(101, 9, "A", true);
        play(101, 9, 2);
        assertTrue(state.sw(157));
        assertEquals(1, state.count('s', 1));
        addGold(999);
        play(101, 9, 2, 0, 0);
        assertEquals(999, gold());
        assertEquals(0, state.var(68));
        addGold(1);
        play(101, 9, 2, 0, 0);
        assertEquals(0, gold());
        assertEquals(1, state.var(68));
        assertEquals(0, state.count('s', 1));
        assertEquals(1, state.count('s', 2));

        var library = Bonfires.all().getFirst();
        assertEquals(101, library.mapId());
        assertEquals(List.of(213), library.commons());
        state.setVar(83, 1);             // CE213 checks the existing roll even with V68 below 3
        run(101, new Interpreter(this, 101, 0, StoryData.common(213).list()));
        assertTrue(state.sw(598));
        expectPage(101, 9, 3);
        expectPage(101, 32, 0);
        play(101, 9, 0);
        assertFalse(state.sw(598));
        assertEquals(0, state.var(83));
        assertNull(page(101, 32));
        expectPage(101, 9, 2);
        state.setSw(598, true);
        state.setSw(173, true);
        expectPage(101, 9, 4);
        state.setSw(501, true);
        expectPage(101, 9, 5);
        expectPage(101, 32, 1);
    }

    @Test
    void merchantEnablesWeaponRecipesBeforeOpeningSynthesis() {
        play(101, 5);
        assertTrue(state.sw(51));
        assertFalse(Synthesis.on(state, 'w', 102));
        state.add('w', 101, 1);
        play(101, 5, 1);
        assertEquals(1, synthesis);
        assertTrue(Synthesis.on(state, 'w', 102));
        assertTrue(Synthesis.on(state, 'w', 111));
        assertEquals(1, state.count('w', 101));
    }

    @Test
    void northDoorAndReturnPreserveTheRandomEncounterFlag() {
        state.setVar(11, 1);
        play(52, 18);
        assertEquals(List.of(2, 70, 26, 8), destination);
        assertTrue(state.var(4) >= 1 && state.var(4) <= 4);
        assertEquals(state.var(4) == 1, state.sw(457));
        play(2, 9);
        assertEquals(List.of(52, 18, 7, 0), destination);
        assertEquals(state.sw(457), state.sw(458));
    }

    @Test
    void clearMirrorCallAndEscapeByDoorThenKey() {
        mirror(31);
        assertEquals(StoryData.event(2, 58).pages().getFirst().list().get(28).s(0), lastFace);
        assertTrue(state.sw(7));
        assertNotNull(state.flag("noMenu"));
        expectPage(2, 49, 1);
        play(2, 60);
        assertTrue(state.sw(179) && state.sw(180));
        assertNull(state.flag("noMenu"));
        assertFalse(state.sw(7));
        expectPage(2, 49, 2);
        expectPage(2, 60, 1);
        state.add('i', 47, 1);
        expectPage(2, 60, 2);
        play(2, 60);
        assertEquals(0, state.count('i', 47));
        expectPage(2, 60, 3);
        assertEquals(0, battle);
    }

    @Test
    void distortedMirrorCallAndDefeatingPursuer() {
        mirror(30);
        assertEquals(StoryData.event(2, 58).pages().getFirst().list().get(24).s(0), lastFace);
        expectPage(2, 49, 1);
        play(2, 49);
        assertEquals(176, battle);
        assertTrue(state.sw(179) && state.sw(181));
        assertFalse(state.sw(7));
        expectPage(2, 49, 4);
    }

    @Test
    void zeroSenConversationOverridesPursuitEvenOnReturn() {
        mirror(0, 1, 0);
        assertEquals(List.of(2, 1), menus);
        assertEquals(1, state.var(9));
        assertFalse(state.sw(7));
        expectPage(2, 49, 3);
        EventMotion.forget(2);
        state.setVar(38, 100);
        expectPage(2, 49, 3);
        expectPage(2, 58, 3);
        assertEquals(0, battle);
    }

    private void mirror(int sen, int... selections) {
        state.setVar(11, 1);
        state.setVar(38, sen);
        expectPage(2, 58, sen == 0 ? 1 : 0);
        play(2, 58, selections);
        assertEquals(1, mirrorReveals);
        assertEquals(sen == 0 ? 2 : 1, mirrorEffects);
        assertTrue(state.sw(178));
        assertEquals(sen == 0 ? 1 : 0, state.var(9));
        expectPage(2, 58, sen == 0 ? 3 : 2);
        assertEquals(EventMotion.Contact.NONE, EventMotion.contact(2, StoryData.event(2, 58), page(2, 58)));
    }
}
