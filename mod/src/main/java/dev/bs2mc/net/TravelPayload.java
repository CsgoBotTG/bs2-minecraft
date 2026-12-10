package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Server to client: the bonfires one can travel to (the game's Scene_ShortMove), for the player who rested - each
 * with its index in the game's list, name, two lines about it and whether it can be picked now. No entries: the list
 * closes.
 */
public record TravelPayload(List<Entry> entries) implements CustomPacketPayload {
    public record Entry(int index, String name, String desc1, String desc2, boolean pickable) {}

    public static final Type<TravelPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "travel"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TravelPayload> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeVarInt(p.entries.size());
        for (Entry e : p.entries) {
            buf.writeVarInt(e.index);
            buf.writeUtf(e.name);
            buf.writeUtf(e.desc1);
            buf.writeUtf(e.desc2);
            buf.writeBoolean(e.pickable);
        }
    }, buf -> {
        int n = Math.min(buf.readVarInt(), 256);
        List<Entry> out = new ArrayList<>();
        for (int k = 0; k < n; k++) out.add(new Entry(buf.readVarInt(), buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readBoolean()));
        return new TravelPayload(List.copyOf(out));
    });

    /** Client side: who shows it (client.TravelScreen). */
    public static volatile Consumer<TravelPayload> receiver = p -> {};

    @Override
    public Type<TravelPayload> type() {
        return TYPE;
    }

    static void handle(TravelPayload payload, IPayloadContext context) {
        receiver.accept(payload);
    }
}
