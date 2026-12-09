package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The server tells a player the states on them (poison, bleeding...), for the list in the corner of the screen. Sent
 * when they change and once a second while there are any.
 */
public record StatesPayload(List<Entry> states) implements CustomPacketPayload {
    /** One state: its name from the game, seconds left (-1: until removed), the colour of its line. */
    public record Entry(String name, int seconds, int color) {
        static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Entry::name, ByteBufCodecs.VAR_INT, Entry::seconds, ByteBufCodecs.INT, Entry::color, Entry::new);
    }

    public static final Type<StatesPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "states"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StatesPayload> CODEC =
            Entry.CODEC.apply(ByteBufCodecs.list(64)).map(StatesPayload::new, StatesPayload::states);

    /** Client side: what the server last sent (no client classes here, so the server can load this class too). */
    public static volatile List<Entry> shown = List.of();

    @Override
    public Type<StatesPayload> type() {
        return TYPE;
    }

    static void handle(StatesPayload payload, IPayloadContext context) {
        shown = payload.states();
    }
}
