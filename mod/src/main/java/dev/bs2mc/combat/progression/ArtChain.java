package dev.bs2mc.combat.progression;

import dev.bs2mc.combat.PlayerStates;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.SkillData;
import dev.bs2mc.rpg.Skills;
import java.util.function.IntFunction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** One paid weapon-art activation. The original skill owns its MP cost, cooldown and slot checks. */
public final class ArtChain {
    private ArtChain() {}

    public static RObject resolve(ServerPlayer p, RObject paid) {
        int id = paid.i("id");
        if (id != 350 && id != 357 && id != 596 && id != 597) return paid;
        var base = Bs2Game.skill(id);
        if (base == null || !(p.level() instanceof ServerLevel level)) return paid;
        var next = WeaponEffects.select(p, base);
        RObject raw = Skills.raw(next.id());
        if (!compatible(paid, raw)) return paid;
        int marker = stage(next, Bs2Game::skill);
        if (marker != 0) {
            var state = Bs2Game.state(marker);
            if (state == null) return paid;
            int first = marker < 100 ? 66 : 123;
            for (int i = first; i < first + 3; i++)
                if (i != marker && PlayerStates.has(p, i)) PlayerStates.remove(p, i, level.getGameTime());
            PlayerStates.add(level, p, state, p.getRandom());
        }
        return raw;
    }

    static boolean compatible(RObject paid, RObject actual) {
        if (actual == null || actual.i("scope") != 1 || paid.i("scope") != 1
                || actual.i("mp_cost") != paid.i("mp_cost") || actual.i("tp_cost") != paid.i("tp_cost")
                || actual.i("stype_id") != paid.i("stype_id") || actual.i("occasion") != paid.i("occasion")) return false;
        int id = actual.i("id");
        return switch (paid.i("id")) {
            case 350 -> id >= 350 && id <= 352;
            case 357 -> id >= 357 && id <= 359;
            case 596, 597 -> id == paid.i("id") || id == paid.i("id") + 2;
            default -> false;
        };
    }

    static int stage(SkillData art, IntFunction<SkillData> lookup) {
        int id = art.id();
        int marker = id >= 350 && id <= 352 ? id - 350 + 66 : id >= 357 && id <= 359 ? id - 357 + 123 : 0;
        if (marker == 0 || art.note() == null || !art.note().contains("<使用者効果 " + (id + 3) + ">")) return 0;
        var effect = lookup.apply(id + 3);
        if (effect == null || effect.scope() != 11) return 0;
        for (var e : effect.effects())
            if (e.code() == 21 && e.dataId() == marker && e.value1() >= 1) return marker;
        return 0;
    }
}
