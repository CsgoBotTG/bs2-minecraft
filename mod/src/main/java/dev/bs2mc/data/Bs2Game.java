package dev.bs2mc.data;

import com.mojang.logging.LogUtils;
import dev.bs2mc.Bs2Config;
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

    private Bs2Game() {}

    /** The game's files, or null when the game folder is missing or wrong (see {@link #problem()}). */
    public static synchronized GameFiles files() {
        if (!tried) {
            tried = true;
            try {
                files = GameFiles.open(Bs2Config.gameDir(), Bs2Config.rtpDir());
                LOGGER.info("BLACK SOULS II found: {}", files);
            } catch (IOException e) {
                problem = e.getMessage();
                LOGGER.warn("BLACK SOULS II not available: {} (set gameDir in config/bs2mc-common.toml)", problem);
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

    /** One enemy by id, or null. */
    public static EnemyData enemy(int id) {
        List<EnemyData> all = enemies();
        return id > 0 && id < all.size() ? all.get(id) : null;
    }
}
