package dev.bs2mc.combat;

import com.mojang.serialization.Codec;
import dev.bs2mc.Bs2Mc;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Balance knobs for a playtest, set in the game with {@code /bs2 dev tune <key> <value>} (operator) and kept with the world:
 * multipliers over the numbers the game's database and the combat code give. 1 = as made.
 */
public final class Tune extends SavedData {
    /** The knobs and what each one multiplies. */
    public static final Map<String, String> KEYS = new LinkedHashMap<>();
    static {
        KEYS.put("enemyHp", "enemies' HP");
        KEYS.put("enemyDamage", "damage enemies deal to players");
        KEYS.put("enemySpeed", "enemies' walking speed");
        KEYS.put("windup", "how long an enemy winds up (the telegraph) before it strikes");
        KEYS.put("playerDamage", "damage players deal to enemies");
    }

    private static final Codec<Tune> CODEC = Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).xmap(Tune::new, t -> Map.copyOf(t.values));
    static final SavedDataType<Tune> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "tune"), Tune::new, CODEC);

    /** The values in force (server side; read every hit, so kept here rather than looked up). */
    private static final Map<String, Double> NOW = new java.util.HashMap<>();
    private final Map<String, Double> values = new java.util.HashMap<>();

    public Tune() {}

    private Tune(Map<String, Double> m) {
        values.putAll(m);
    }

    /** The server started: its saved knobs in force. */
    public static void load(MinecraftServer server) {
        NOW.clear();
        NOW.putAll(server.overworld().getDataStorage().computeIfAbsent(TYPE).values);
    }

    public static double get(String key) {
        return NOW.getOrDefault(key, 1.0);
    }

    public static void set(MinecraftServer server, String key, double v) {
        Tune t = server.overworld().getDataStorage().computeIfAbsent(TYPE);
        if (v == 1.0) t.values.remove(key); else t.values.put(key, v);
        t.setDirty();
        NOW.clear();
        NOW.putAll(t.values);
    }
}
