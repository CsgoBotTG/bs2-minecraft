package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.guide.world.GuideWorld;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client to server: the bonfire picked in the travel list (its index in the game's list), or -1: none, the list closed. */
public record TravelPickPayload(int index) implements CustomPacketPayload {
    public static final Type<TravelPickPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "travel_pick"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TravelPickPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TravelPickPayload::index, TravelPickPayload::new);

    @Override
    public Type<TravelPickPayload> type() {
        return TYPE;
    }

    static void handle(TravelPickPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer sp) || GuideWorld.active(sp)) return;
        dev.bs2mc.story.StoryRunner.pickTravel(sp, payload.index);
    }
}
