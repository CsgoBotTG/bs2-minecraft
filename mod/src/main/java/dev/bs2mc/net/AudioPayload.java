package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.function.Consumer;

/**
 * Server to client: the game's sound, as its events play it - {@code kind} "bgm" (music, looping), "bgs" (a looping
 * background sound), "me" (a short tune), "se" (a sound effect); {@code name} the file in Audio/&lt;kind&gt; of the
 * game ("" stops it), volume 0-100 and pitch 50-150 as RPG Maker's; {@code fade}: seconds to fade the music out
 * (Fadeout BGM/BGS, with no name). "ward_exit" ends only the ward's one-shot hallucinations.
 */
public record AudioPayload(String kind, String name, int volume, int pitch, int fade) implements CustomPacketPayload {
    public static final Type<AudioPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "audio"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AudioPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, AudioPayload::kind,
            ByteBufCodecs.STRING_UTF8, AudioPayload::name,
            ByteBufCodecs.VAR_INT, AudioPayload::volume,
            ByteBufCodecs.VAR_INT, AudioPayload::pitch,
            ByteBufCodecs.VAR_INT, AudioPayload::fade,
            AudioPayload::new);

    /** Client side: who plays it (client.GameAudio). */
    public static volatile Consumer<AudioPayload> receiver = p -> {};

    @Override
    public Type<AudioPayload> type() {
        return TYPE;
    }

    static void handle(AudioPayload payload, IPayloadContext context) {
        receiver.accept(payload);
    }
}
