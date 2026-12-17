package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.story.StoryRunner;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Acknowledge only this viewer's street geometry, never a story choice. */
public record FlyoverReadyPayload(int request) implements CustomPacketPayload {
    static final Type<FlyoverReadyPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "flyover_ready"));
    static final StreamCodec<RegistryFriendlyByteBuf, FlyoverReadyPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FlyoverReadyPayload::request, FlyoverReadyPayload::new);

    @Override public Type<FlyoverReadyPayload> type() { return TYPE; }

    static void handle(FlyoverReadyPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) StoryRunner.streetReady(player, payload.request);
    }
}
