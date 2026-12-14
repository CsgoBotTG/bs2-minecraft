package dev.bs2mc.combat;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** Server-thread only. A connection-local override, never part of a hero or world save. */
public final class PlaytestMode {
    private static final Set<Player> enabled = Collections.newSetFromMap(new WeakHashMap<>());

    private PlaytestMode() {}

    public static boolean active(Player player) {
        return enabled.contains(player);
    }

    public static void set(Player player, boolean on) {
        if (on) enabled.add(player);
        else enabled.remove(player);
    }

    public static void protect(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Player p && active(p)
                && !event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
        }
    }
}
