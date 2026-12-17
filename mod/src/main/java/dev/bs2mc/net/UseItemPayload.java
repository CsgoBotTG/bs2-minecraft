package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Use the shown binding (-1), clear it (0) or assign a new binding at the given position. */
public record UseItemPayload(int slot, int expected, int binding) implements CustomPacketPayload {
    public static final Type<UseItemPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "use_item"));
    public static final StreamCodec<ByteBuf, UseItemPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, UseItemPayload::slot, ByteBufCodecs.VAR_INT, UseItemPayload::expected,
            ByteBufCodecs.VAR_INT, UseItemPayload::binding, UseItemPayload::new);

    @Override
    public Type<UseItemPayload> type() {
        return TYPE;
    }

    static void handle(UseItemPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer sp) dev.bs2mc.rpg.Shortcuts.handle(sp, payload.slot, payload.expected, payload.binding);
    }
}
