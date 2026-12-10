package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

/**
 * A message of the game's events on the screen (server to client): the face (sheet of Graphics/Faces and its index),
 * where the window stands (0 top, 1 middle, 2 bottom), the text, the choices under it (none: just a message), which
 * choice cancel stands for (0: none). {@code canAnswer}: this player started the event and answers it (the others
 * of the party read along). {@code close}: the event is over, the window goes. {@code adult}: a line of an adult
 * scene (the game's switch 20 branch): a player who chose not to see those reads "…" instead.
 */
public record StoryPayload(String face, int faceIndex, int position, String text, List<String> choices, int cancelType,
                           boolean canAnswer, boolean close, boolean adult) implements CustomPacketPayload {
    public static final Type<StoryPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "story"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StoryPayload> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeUtf(p.face);
        buf.writeVarInt(p.faceIndex);
        buf.writeVarInt(p.position);
        buf.writeUtf(p.text, 1 << 16);
        buf.writeVarInt(p.choices.size());
        for (String c : p.choices) buf.writeUtf(c);
        buf.writeVarInt(p.cancelType);
        buf.writeBoolean(p.canAnswer);
        buf.writeBoolean(p.close);
        buf.writeBoolean(p.adult);
    }, buf -> {
        String face = buf.readUtf();
        int index = buf.readVarInt(), position = buf.readVarInt();
        String text = buf.readUtf(1 << 16);
        int n = Math.min(buf.readVarInt(), 16);
        List<String> choices = new ArrayList<>();
        for (int k = 0; k < n; k++) choices.add(buf.readUtf());
        return new StoryPayload(face, index, position, text, List.copyOf(choices), buf.readVarInt(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean());
    });

    public static StoryPayload closed() {
        return new StoryPayload("", 0, 2, "", List.of(), 0, false, true, false);
    }

    /** Client side: the last one, and how many have come (the story screen opens on a new one). */
    public static volatile StoryPayload latest;
    public static volatile int received;

    @Override
    public Type<StoryPayload> type() {
        return TYPE;
    }

    static void handle(StoryPayload payload, IPayloadContext context) {
        latest = payload;
        received++;
    }
}
