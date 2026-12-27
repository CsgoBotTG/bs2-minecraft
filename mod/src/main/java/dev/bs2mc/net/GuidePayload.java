package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.guide.world.GuideWorld;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Downstream snapshot. The client can request an action but never submit marks or a plot. */
public record GuidePayload(boolean open, int lesson, int marks, boolean hints) implements CustomPacketPayload {
    public static final int COUNT = 20, EXAMINE = -1, MENU = -2, RETRY = -3, HOME = -4, HINTS = -5;
    public static volatile GuidePayload latest;
    private static final Type<GuidePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "guide"));
    private static final StreamCodec<RegistryFriendlyByteBuf, GuidePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, GuidePayload::open, ByteBufCodecs.VAR_INT, GuidePayload::lesson,
            ByteBufCodecs.VAR_INT, GuidePayload::marks, ByteBufCodecs.BOOL, GuidePayload::hints, GuidePayload::new);
    @Override public Type<GuidePayload> type() { return TYPE; }

    public record Action(int id) implements CustomPacketPayload {
        private static final Type<Action> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "guide_action"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Action::id, Action::new);
        @Override public Type<Action> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("4")
                .playToClient(TYPE, CODEC, (value, ctx) -> latest = value)
                .playToServer(Action.TYPE, Action.CODEC, (value, ctx) -> {
                    if (ctx.player() instanceof ServerPlayer player) GuideWorld.action(player, value.id);
                });
    }
}
