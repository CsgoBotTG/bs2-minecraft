package dev.bs2mc.entity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.bs2mc.Bs2Mc;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

/**
 * The field enemies of one level (dimension) and where each belongs - their "home" - kept with the world's save
 * (SavedData: Minecraft's way to store a mod's own data next to the world).
 *
 * BS2 / the VR mod bring beaten field enemies back; here, as the party decided (CLAUDE.md §9.11), resting at a bonfire
 * does it for everyone: the beaten ones come back at home, the living ones heal and go home. A beaten boss stays beaten
 * (the game's boss events end for good).
 */
public class EnemyRoster extends SavedData {
    /** One placed enemy: which entity it is now, which enemy of the game, a boss or not, its home and whether it is beaten. */
    public record Entry(UUID uuid, int enemyId, boolean boss, Vec3 home, float yaw, boolean dead) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("uuid").forGetter(Entry::uuid),
                Codec.INT.fieldOf("enemy").forGetter(Entry::enemyId),
                Codec.BOOL.optionalFieldOf("boss", false).forGetter(Entry::boss),
                Vec3.CODEC.fieldOf("home").forGetter(Entry::home),
                Codec.FLOAT.optionalFieldOf("yaw", 0F).forGetter(Entry::yaw),
                Codec.BOOL.optionalFieldOf("dead", false).forGetter(Entry::dead)
        ).apply(i, Entry::new));
    }

    public static final Codec<EnemyRoster> CODEC = Entry.CODEC.listOf()
            .xmap(EnemyRoster::new, r -> r.entries);
    public static final SavedDataType<EnemyRoster> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "enemies"), EnemyRoster::new, CODEC);

    private final List<Entry> entries;

    public EnemyRoster() {
        this(List.of());
    }

    private EnemyRoster(List<Entry> entries) {
        this.entries = new ArrayList<>(entries);
    }

    public static EnemyRoster get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    public List<Entry> entries() {
        return List.copyOf(entries);
    }

    /** Places {@code enemy} on the roster: where it stands now is its home. */
    public void add(Bs2Enemy enemy) {
        entries.removeIf(e -> e.uuid().equals(enemy.getUUID()));
        entries.add(new Entry(enemy.getUUID(), enemy.enemyId(), enemy.isBoss(), enemy.position(), enemy.getYRot(), false));
        setDirty();
    }

    /** Is this entity a placed field enemy? */
    /** The roster's entry for this enemy, or null when it was not placed through the roster. */
    public Entry entry(UUID uuid) {
        for (Entry e : entries()) if (e.uuid().equals(uuid)) return e;
        return null;
    }

    public boolean has(UUID uuid) {
        return entries.stream().anyMatch(e -> e.uuid().equals(uuid));
    }

    /** It fell. */
    public void died(UUID uuid) {
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            if (e.uuid().equals(uuid) && !e.dead()) {
                entries.set(i, new Entry(e.uuid(), e.enemyId(), e.boss(), e.home(), e.yaw(), true));
                setDirty();
            }
        }
    }

    /**
     * A bonfire's rest: the beaten come back at home (all but bosses), the living heal and go home. Enemies in chunks not
     * loaded now are left as they are (they are where they were). Returns how many came back.
     */
    public int rest(ServerLevel level) {
        int back = 0;
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            if (e.dead()) {
                if (e.boss()) continue;
                Bs2Enemy fresh = Bs2Mc.ENEMY.get().create(level, EntitySpawnReason.TRIGGERED);
                if (fresh == null) continue;
                fresh.snapTo(e.home(), e.yaw(), 0.0F);
                fresh.setEnemy(e.enemyId(), true);
                fresh.setPersistenceRequired();
                level.addFreshEntity(fresh);
                entries.set(i, new Entry(fresh.getUUID(), e.enemyId(), false, e.home(), e.yaw(), false));
                back++;
            } else {
                Entity live = level.getEntity(e.uuid());
                if (live instanceof Bs2Enemy enemy && enemy.isAlive()) enemy.backHome(e.home(), e.yaw());
            }
        }
        setDirty();
        return back;
    }
}
