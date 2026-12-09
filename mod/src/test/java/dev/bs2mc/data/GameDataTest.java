package dev.bs2mc.data;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;

/**
 * Reads the repository's copy of the game (../gamedata, given by build.gradle as bs2mc.gameDir).
 * Expected values come from the VR mod's own reader (marshal.js) on the same files.
 * Skipped where the game is missing (GitHub Actions checks out code only).
 */
class GameDataTest {
    private static GameFiles game;

    @BeforeAll
    static void open() throws IOException {
        String dir = System.getProperty("bs2mc.gameDir", "");
        Assumptions.assumeTrue(!dir.isEmpty() && Files.isDirectory(Path.of(dir, "Data")), "no game data here");
        game = GameFiles.open(Path.of(dir), null);
    }

    @Test
    void map161() throws IOException {
        RObject map = assertInstanceOf(RObject.class, game.loadData("Map161"));
        assertEquals("RPG::Map", map.className);
        assertEquals(140, map.i("width"));
        assertEquals(170, map.i("height"));
        assertEquals(89, map.i("tileset_id"));
        RTable data = map.table("data");
        assertEquals(140, data.xsize());
        assertEquals(170, data.ysize());
        assertEquals(4, data.zsize());
        assertEquals(5984, data.get(5, 3, 0));
        assertEquals(138, map.map("events").size());
        assertEquals(List.of(1, 33, 34), map.map("events").keySet().stream().limit(3).toList());
    }

    @Test
    void exitsLeadSomewhere() throws IOException {
        // the Nameless Forest (44) leads south to its first part (161), and 161 back north to 44 and west to the station (45)
        var e = dev.bs2mc.map.MapExits.load(game, 44).stream().filter(x -> x.x() == 12 && x.y() == 24).findFirst().orElse(null);
        assertNotNull(e);
        assertEquals(161, e.toMap());
        System.out.println("44 (12,24) -> " + e);
        var back = dev.bs2mc.map.MapExits.load(game, 161);
        assertTrue(back.stream().anyMatch(x -> x.toMap() == 44));
        assertTrue(back.stream().anyMatch(x -> x.toMap() == 45));
    }

    @Test
    void enemies() throws IOException {
        List<EnemyData> list = EnemyData.loadAll(game);
        assertEquals(602, list.size());
        assertNull(list.get(0));
        EnemyData knight = list.get(3);
        assertEquals("Безголовый рыцарь", knight.name());
        assertEquals("4", knight.battlerName());
        assertArrayEquals(new int[] {700, 50, 90, 30, 6, 10, 40, 15}, knight.params());
        assertEquals(300, knight.gold());
        assertEquals(150, list.get(50).battlerHue());
        assertEquals("13-1", list.get(10).battlerName());
        assertEquals(523, list.stream().filter(e -> e != null && !e.battlerName().isEmpty()).count());
    }

    @Test
    void skillsActionsAndHero() throws IOException {
        List<SkillData> skills = SkillData.loadAll(game);
        assertEquals(1000, skills.size());
        SkillData attack = skills.get(1);
        assertEquals("a.atk * 4 - b.def * 2", attack.formula());
        assertEquals(20, attack.variance());
        assertEquals(1, attack.hitType());
        assertEquals("500", skills.get(54).formula());
        assertEquals("a.atk * 8 - b.def * 2", skills.get(55).formula());

        List<EnemyData> enemies = EnemyData.loadAll(game);
        EnemyData knight = enemies.get(3);
        assertEquals(List.of(2, 54, 55), knight.actions().stream().map(EnemyData.Action::skillId).toList());
        assertEquals(List.of(5, 5, 9), knight.actions().stream().map(EnemyData.Action::rating).toList());
        assertEquals(0.01, knight.breakRate(), 1e-9);              // Break only while it charges (VR: x10000 then)
        assertEquals(0, enemies.get(10).breakRate());              // a boss no Break staggers
        assertEquals(322, enemies.stream().filter(e -> e != null && e.breakRate() == 0).count());
        assertEquals(2.0, knight.stunRate(), 1e-9);                // the groggy gauge (state 13)
        assertEquals(561, dev.bs2mc.combat.Groggy.max(knight.params(), knight.stunRate()));
        assertEquals(2087, dev.bs2mc.combat.Groggy.max(enemies.get(10).params(), enemies.get(10).stunRate()));
        // no gauge: 42 immune to the stun (feature 14), 69 more with a rate of 0 (feature 13)
        assertEquals(111, enemies.stream().filter(e -> e != null && e.stunRate() == 0).count());

        List<StateData> states = StateData.loadAll(game);
        StateData poison = states.get(2);
        assertEquals("Яд", poison.name());
        assertEquals(-0.02, poison.hpRegen(), 1e-9);              // 2% of max HP a turn
        assertEquals(10, poison.minTurns());
        assertEquals(" был отравлен!", poison.message1());
        assertEquals(0.8, states.get(162).paramRate(5), 1e-9);    // frostbite: MDF x0.8
        assertTrue(states.get(6).removeByDamage());               // a blow wakes from sleep
        // enemies' skills bring states: 13 (stun) the most, then bleeding (26)
        long poisoners = skills.stream().filter(k -> k != null && k.addsStates().stream().anyMatch(e -> e.dataId() == 2)).count();
        assertTrue(poisoners > 0, "some skills poison");

        int[][] hero = HeroData.readParams(game);
        assertArrayEquals(new int[] {900, 180, 27, 27, 27, 27, 55, 55}, hero[Bs2Game.REFERENCE_LEVEL]);
        assertArrayEquals(new int[] {5350, 1070, 138, 138, 138, 138, 277, 277}, hero[99]);
        // the player's plain blow (design doc): a hero of 10 with the reference weapon (ATK 27 + 25) on Frederick (DEF 30)
        int[] a = hero[Bs2Game.REFERENCE_LEVEL].clone();
        a[2] += dev.bs2mc.combat.Groggy.REFERENCE_WEAPON_ATK;
        assertEquals(148, dev.bs2mc.combat.Formula.parse(skills.get(1).formula()).eval(a, enemies.get(10).params()), 1e-9);
    }

    @Test
    void databaseFiles() throws IOException {
        List<?> tilesets = assertInstanceOf(List.class, game.loadData("Tilesets"));
        assertEquals(181, tilesets.size());
        RObject field = (RObject) tilesets.get(1);
        assertEquals("フィールド", field.s("name"));
        assertEquals(8192, field.table("flags").xsize());
        assertEquals(16, field.table("flags").get(0));
        assertEquals("World_A1", field.list("tileset_names").get(0));

        Map<?, ?> infos = assertInstanceOf(Map.class, game.loadData("MapInfos"));
        assertEquals(410, infos.size());
        assertEquals(44, ((RObject) infos.get(161)).i("parent_id"));

        List<?> scripts = assertInstanceOf(List.class, game.loadData("Scripts"));
        assertEquals(223, scripts.size());
        List<?> sound = (List<?>) scripts.get(1);
        assertEquals("Sound", sound.get(1));
        assertEquals(722, ((byte[]) sound.get(2)).length);           // zlib-compressed Ruby code stays bytes

        RObject system = (RObject) game.loadData("System");
        assertEquals("BLACK SOULS II", system.s("game_title"));
        assertEquals(185, system.i("start_map_id"));
    }

    @Test
    void everyMapParses() throws IOException {
        List<String> maps;
        try (Stream<Path> s = Files.list(game.dir.resolve("Data"))) {
            maps = s.map(p -> p.getFileName().toString()).filter(n -> n.matches("Map\\d+\\.rvdata2")).sorted().toList();
        }
        assertEquals(410, maps.size());
        for (String name : maps) {
            RObject map = assertInstanceOf(RObject.class, game.loadData(name.replace(".rvdata2", "")), name);
            RTable data = map.table("data");
            assertEquals(map.i("width") * map.i("height") * 4, data.data().length, name);
        }
    }

    @Test
    void findsPicturesIgnoringCase() {
        assertEquals("Graphics/Battlers/4.png", game.find("Graphics/Battlers", "4", ".png", ".jpg"));
        assertTrue(game.exists("graphics/battlers/4.PNG"));
        assertNull(game.find("Graphics/Battlers", "no such picture", ".png"));
        assertNotNull(game.find("Graphics/Battlers", "13-1", ".png"));
    }
}
