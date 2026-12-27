package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.guide.world.GuideWorld;
import dev.bs2mc.story.StoryRunner;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * A player to the story (client to server): {@code talk} - the examine key, the event in front of them (or under
 * them) starts, as the game's action button; otherwise the answer to the message on their screen: the choice
 * (0-based), -1 cancel, or 0 for "read" when there was no choice; {@code text}: a typed answer (the hero's
 * name, 303), empty otherwise.
 */
public record StoryInputPayload(boolean talk, int choice, String text, long prompt) implements CustomPacketPayload {
    /** A fresh cancel key press for the indicated view, independent of examine and dialogue replies. */
    public static StoryInputPayload cancelTelescope(int token) {
        return new StoryInputPayload(true, 0, "", token);
    }

    public static StoryInputPayload examine() {
        return new StoryInputPayload(true, 0, "", 0);
    }

    public static final Type<StoryInputPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "story_input"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StoryInputPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, StoryInputPayload::talk, ByteBufCodecs.VAR_INT, StoryInputPayload::choice,
            ByteBufCodecs.stringUtf8(64), StoryInputPayload::text, ByteBufCodecs.VAR_LONG, StoryInputPayload::prompt, StoryInputPayload::new);

    @Override
    public Type<StoryInputPayload> type() {
        return TYPE;
    }

    static void handle(StoryInputPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer sp) || GuideWorld.active(sp)) return;
        if (payload.talk && payload.prompt != 0) StoryRunner.cancelTelescope(sp, (int) payload.prompt);
        else if (payload.talk) StoryRunner.talk(sp);
        else StoryRunner.answer(sp, payload);
    }
}
