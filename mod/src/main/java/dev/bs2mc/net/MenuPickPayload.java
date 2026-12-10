package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client to server: entry {@code index} of menu {@code kind} picked; -1 closed it; kind "hero" index -2 opens it. */
public record MenuPickPayload(String kind, int index) implements CustomPacketPayload {
    public static final Type<MenuPickPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "menu_pick"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MenuPickPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, MenuPickPayload::kind, ByteBufCodecs.VAR_INT, MenuPickPayload::index, MenuPickPayload::new);

    @Override
    public Type<MenuPickPayload> type() {
        return TYPE;
    }

    static void handle(MenuPickPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer sp) dev.bs2mc.rpg.Menus.pick(sp, payload.kind, payload.index);
    }
}
