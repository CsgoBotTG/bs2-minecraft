package dev.bs2mc.entity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

/** Durable state of a living troop member. A pending swing and its targets belong to the old arena. */
public record EnemyStatus(int base, float health, int party, int phase, int turn, List<Integer> states, List<Buff> buffs) {
    public static final EnemyStatus NONE = new EnemyStatus(0, 1, 1, 0, 1, List.of(), List.of());

    public record Buff(int id, long until) {
        static final Codec<Buff> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("id").forGetter(Buff::id),
                Codec.LONG.fieldOf("until").forGetter(Buff::until)
        ).apply(i, Buff::new));
    }

    public static final Codec<EnemyStatus> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("base").forGetter(EnemyStatus::base),
            Codec.FLOAT.fieldOf("health").forGetter(EnemyStatus::health),
            Codec.INT.fieldOf("party").forGetter(EnemyStatus::party),
            Codec.INT.fieldOf("phase").forGetter(EnemyStatus::phase),
            Codec.INT.fieldOf("turn").forGetter(EnemyStatus::turn),
            Codec.INT.listOf().optionalFieldOf("states", List.of()).forGetter(EnemyStatus::states),
            Buff.CODEC.listOf().optionalFieldOf("buffs", List.of()).forGetter(EnemyStatus::buffs)
    ).apply(i, EnemyStatus::new));

    public boolean matches(int original) {
        return base == original && base > 0 && health > 0 && health <= 1 && party > 0 && phase >= 0 && turn > 0;
    }
}
