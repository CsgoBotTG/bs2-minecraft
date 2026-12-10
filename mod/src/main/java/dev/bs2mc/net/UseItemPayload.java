package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client to server: the player uses item {@code item} of the game (1: the herbal flask - the flask key). */
public record UseItemPayload(int item) implements CustomPacketPayload {
    public static final Type<UseItemPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "use_item"));
    public static final StreamCodec<ByteBuf, UseItemPayload> CODEC = ByteBufCodecs.VAR_INT.map(UseItemPayload::new, UseItemPayload::item);

    @Override
    public Type<UseItemPayload> type() {
        return TYPE;
    }

    static void handle(UseItemPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer sp) dev.bs2mc.rpg.Hero.use(sp, payload.item);
    }
}
