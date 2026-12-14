package dev.bs2mc.data;

import com.mojang.logging.LogUtils;
import dev.bs2mc.Bs2Config;
import dev.bs2mc.diagnostics.PerformanceLog;
import java.io.IOException;
import java.util.List;
import org.slf4j.Logger;

/**
 * The game copy this Minecraft instance reads (path from {@link Bs2Config}) and its database, loaded on first use.
 * On a server it supplies maps, events and enemy stats; on a client it supplies the pictures.
 */
public final class Bs2Game {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static boolean tried;
    private static GameFiles files;
    private static String problem = "";
    private static List<EnemyData> enemies;
    private static List<SkillData> skills;
    private static List<StateData> states;
    private static int[][] heroParams;

    /**
     * Until players have levels of their own (CLAUDE.md §9.7) the enemies' formulas take the hero at this level as
     * their target: BS2's hero class at level 10 has 900 HP, 27 DEF.
     */
    public static final int REFERENCE_LEVEL = 10;
    /** The hero's parameters at {@link #REFERENCE_LEVEL} when the game is not available. */
    static final int[] DEFAULT_HERO = {900, 180, 27, 27, 27, 27, 55, 55};

    private Bs2Game() {}

    /** The game's files, or null when the game folder is missing or wrong (see {@link #problem()}). */
    public static synchronized GameFiles files() {
        if (!tried) {
            tried = true;
            long started = PerformanceLog.active() ? System.nanoTime() : 0;
            PerformanceLog.record("game_data_begin", "");
            try {
                files = GameFiles.open(Bs2Config.gameDir(), Bs2Config.rtpDir());
                LOGGER.info("BLACK SOULS II found: {}", files);
            } catch (IOException e) {
                problem = e.getMessage();
                LOGGER.warn("BLACK SOULS II not available: {} (set gameDir in config/bs2mc-common.toml)", problem);
                PerformanceLog.record("resource_error", "stage=game_data type=%s", e.getClass().getSimpleName());
            } finally {
                if (started != 0) PerformanceLog.record("game_data_end", "available=%s elapsed_ms=%d",
                        files != null, (System.nanoTime() - started) / 1_000_000);
            }
        }
        return files;
    }

    /** Why {@link #files()} is null, for messages to the player. */
    public static synchronized String problem() {
        files();
        return problem;
    }

    /** Forgets everything loaded, so the next call reads the game again (after the player changes the config). */
    public static synchronized void reload() {
        tried = false;
        files = null;
        problem = "";
        enemies = null;
        skills = null;
        states = null;
        tilesets = null;
        heroParams = null;
    }

    /** All enemies, index = enemy id (index 0 and unused ids are null). Empty when the game is not available. */
    public static synchronized List<EnemyData> enemies() {
        if (enemies == null) {
            enemies = List.of();
            GameFiles f = files();
            if (f != null) {
                try {
                    enemies = EnemyData.loadAll(f);
                } catch (IOException | RuntimeException e) {
                    LOGGER.error("Could not read Enemies.rvdata2", e);
                }
            }
        }
        return enemies;
    }

    /** All skills, index = skill id. Empty when the game is not available. */
    public static synchronized List<SkillData> skills() {
        if (skills == null) {
            skills = List.of();
            GameFiles f = files();
            if (f != null) {
                try {
                    skills = SkillData.loadAll(f);
                } catch (IOException | RuntimeException e) {
                    LOGGER.error("Could not read Skills.rvdata2", e);
                }
            }
        }
        return skills;
    }

    /** All states, index = state id. Empty when the game is not available. */
    private static List<TilesetData> tilesets;

    /** Tilesets.rvdata2 (index = tileset id; empty without the game). */
    public static synchronized List<TilesetData> tilesets() {
        if (tilesets == null) {
            tilesets = List.of();
            GameFiles f = files();
            if (f != null) {
                try {
                    tilesets = TilesetData.loadAll(f);
                } catch (IOException | RuntimeException e) {
                    LOGGER.error("Could not read Tilesets.rvdata2", e);
                }
            }
        }
        return tilesets;
    }

    public static TilesetData tileset(int id) {
        List<TilesetData> all = tilesets();
        return id >= 0 && id < all.size() ? all.get(id) : null;
    }

    public static synchronized List<StateData> states() {
        if (states == null) {
            states = List.of();
            GameFiles f = files();
            if (f != null) {
                try {
                    states = StateData.loadAll(f);
                } catch (IOException | RuntimeException e) {
                    LOGGER.error("Could not read States.rvdata2", e);
                }
            }
        }
        return states;
    }

    /** One state by id, or null. */
    public static StateData state(int id) {
        List<StateData> all = states();
        return id > 0 && id < all.size() ? all.get(id) : null;
    }

    /**
     * The hero's (actor 1's class) eight parameters at {@code level} (1-99): mhp mmp atk def mat mdf agi luk,
     * from Classes.rvdata2; {@link #DEFAULT_HERO} when the game is not available.
     */
    public static synchronized int[] heroParams(int level) {
        if (heroParams == null) {
            heroParams = new int[0][];
            GameFiles f = files();
            if (f != null) {
                try {
                    heroParams = HeroData.readParams(f);
                } catch (IOException | RuntimeException e) {
                    LOGGER.error("Could not read the hero's parameters", e);
                }
            }
        }
        if (level < 1 || level >= heroParams.length || heroParams[level] == null) return DEFAULT_HERO.clone();
        return heroParams[level].clone();
    }

    /** One skill by id, or null. */
    public static SkillData skill(int id) {
        List<SkillData> all = skills();
        return id > 0 && id < all.size() ? all.get(id) : null;
    }

    /** One enemy by id, or null. */
    public static EnemyData enemy(int id) {
        List<EnemyData> all = enemies();
        return id > 0 && id < all.size() ? all.get(id) : null;
    }
}
