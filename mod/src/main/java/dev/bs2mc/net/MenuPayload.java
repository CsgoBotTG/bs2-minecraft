package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server to client: a list menu (dev.bs2mc.rpg.Menus) - the game's shop (302), the hero's menu (equipment, items).
 * {@code kind} comes back with the pick; an empty list closes it. Each entry: its name, a line about it (shown for the
 * one chosen), what stands on its right (a price, a count), whether it can be picked, a header (not an entry).
 */
public record MenuPayload(String kind, String title, String footer, List<Entry> entries) implements CustomPacketPayload {
    /** Some server menus append a revision to kind. Always echo the full kind when answering. */
    public String window() {
        int hash = kind.indexOf('#');
        return hash < 0 ? kind : kind.substring(0, hash);
    }

    public record Entry(String name, String about, String right, boolean enabled, boolean header, int icon, int binding) {
        public Entry(String name, String about, String right, boolean enabled, boolean header, int icon) {
            this(name, about, right, enabled, header, icon, 0);
        }
        public Entry(String name, String about, String right, boolean enabled, boolean header) {
            this(name, about, right, enabled, header, 0);
        }
        static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Entry::name, ByteBufCodecs.STRING_UTF8, Entry::about, ByteBufCodecs.STRING_UTF8, Entry::right,
                ByteBufCodecs.BOOL, Entry::enabled, ByteBufCodecs.BOOL, Entry::header,
                ByteBufCodecs.VAR_INT, Entry::icon, ByteBufCodecs.VAR_INT, Entry::binding, Entry::new);
    }

    public static final Type<MenuPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "menu"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MenuPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, MenuPayload::kind, ByteBufCodecs.STRING_UTF8, MenuPayload::title,
            ByteBufCodecs.STRING_UTF8, MenuPayload::footer, Entry.CODEC.apply(ByteBufCodecs.list(512)), MenuPayload::entries, MenuPayload::new);

    /** Client side: set by the client's screen code (no client classes here). */
    public static volatile Consumer<MenuPayload> receiver = p -> {};

    // The hotbar has no visible title or footer. Older clients only use its nine entries.
    // An empty string denotes an older server, whereas "0" explicitly means unequipped.
    public static MenuPayload hotbar(int weapon, int offhand, List<Entry> slots) {
        return new MenuPayload("hotbar", Integer.toString(weapon), Integer.toString(offhand), slots);
    }

    private static int handIcon(String field) {
        if (field.isEmpty()) return -1;
        try {
            return Math.max(-1, Integer.parseInt(field));
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    public static volatile List<Entry> hotbar = List.of();
    public static volatile int weaponIcon = -1, offhandIcon = -1;

    public static void clearHotbar() {
        hotbar = List.of();
        weaponIcon = offhandIcon = -1;
    }

    @Override
    public Type<MenuPayload> type() {
        return TYPE;
    }

    static void handle(MenuPayload payload, IPayloadContext context) {
        if (payload.kind.equals("hotbar")) {
            weaponIcon = handIcon(payload.title);
            offhandIcon = handIcon(payload.footer);
            hotbar = payload.entries;
        } else receiver.accept(payload);
    }
}
