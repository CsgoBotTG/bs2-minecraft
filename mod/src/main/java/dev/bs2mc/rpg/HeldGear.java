package dev.bs2mc.rpg;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.map.MapWorld;
import dev.bs2mc.net.MenuPayload;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import java.util.function.Supplier;

/** Only the visible icons are shared with players tracking this avatar. Never an inventory or usable stack. */
public record HeldGear(int weapon, int offhand, int consumable) {
    private static final class Attachments {
        private static final DeferredRegister<AttachmentType<?>> TYPES =
                DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Bs2Mc.MODID);
        private static final Supplier<AttachmentType<Integer>> SLOT = TYPES.register("selected_slot",
                () -> AttachmentType.builder(() -> -1).build());
        public static final Supplier<AttachmentType<HeldGear>> VIEW = TYPES.register("held_gear",
                () -> AttachmentType.builder(() -> new HeldGear(-1,-1,-1))
                        .sync(StreamCodec.composite(ByteBufCodecs.VAR_INT, HeldGear::weapon,
                                ByteBufCodecs.VAR_INT, HeldGear::offhand,
                                ByteBufCodecs.VAR_INT, HeldGear::consumable,HeldGear::new)).build());
    }

    public static HeldGear visible(net.minecraft.world.entity.player.Player player) {
        return player.getExistingDataOrNull(Attachments.VIEW);
    }

    public static void register(IEventBus bus) { Attachments.TYPES.register(bus); }

    static void update(ServerPlayer player, int weapon, int offhand, MenuPayload.Entry entry) {
        int selected = player.getInventory().getSelectedSlot();
        player.setData(Attachments.SLOT, selected);
        var visible = new HeldGear(weapon, offhand, consumable(entry));
        if (!visible.equals(visible(player))) player.setData(Attachments.VIEW, visible);
    }

    public static int consumable(MenuPayload.Entry entry) {
        return entry != null && entry.enabled() && entry.binding()>=4 && entry.binding()%4==0
                && entry.about().equals("consumable") && entry.icon()>0 ? entry.icon() : -1;
    }

    public static void tick(ServerPlayer player) {
        if (player.connection == null || !player.connection.hasChannel(MenuPayload.TYPE)) return;
        var old = visible(player);
        if (player.level().dimension()!=MapWorld.WONDERLAND) {
            if (old!=null) {
                player.removeData(Attachments.VIEW);
                player.removeData(Attachments.SLOT);
            }
            return;
        }
        if (old == null) {
            Shortcuts.sync(player);
            return;
        }
        int selected = player.getInventory().getSelectedSlot();
        if (player.getData(Attachments.SLOT) != selected)
            update(player, old.weapon, old.offhand, Shortcuts.entry(player,Hero.of(player).shortcuts[selected]));
    }
}
