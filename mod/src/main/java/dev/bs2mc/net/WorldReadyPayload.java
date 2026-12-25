package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.combat.PlayerCombat;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The joining client can see the world. The sender can only end their own loading grace. */
public record WorldReadyPayload() implements CustomPacketPayload {
    public static final Type<WorldReadyPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "world_ready"));
    static final StreamCodec<RegistryFriendlyByteBuf, WorldReadyPayload> CODEC = StreamCodec.unit(new WorldReadyPayload());

    @Override public Type<WorldReadyPayload> type() { return TYPE; }

    static void handle(WorldReadyPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) PlayerCombat.arrived(player);
    }
}
