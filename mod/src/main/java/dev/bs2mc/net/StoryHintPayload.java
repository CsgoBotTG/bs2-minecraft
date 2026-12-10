package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server to client: whether something in front of the player can be examined (the "[R] examine" hint shows). */
public record StoryHintPayload(boolean show) implements CustomPacketPayload {
    public static final Type<StoryHintPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "story_hint"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StoryHintPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, StoryHintPayload::show, StoryHintPayload::new);

    /** Client side. */
    public static volatile boolean shown;

    @Override
    public Type<StoryHintPayload> type() {
        return TYPE;
    }

    static void handle(StoryHintPayload payload, IPayloadContext context) {
        shown = payload.show;
    }
}
