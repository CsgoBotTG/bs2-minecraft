package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.map.MapLayout;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The server tells a player every map built in their level: all of them, each time one is added or they arrive. */
public record MapLayoutPayload(List<MapLayout> maps) implements CustomPacketPayload {
    public static final Type<MapLayoutPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "maps"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MapLayoutPayload> CODEC =
            MapLayout.STREAM_CODEC.apply(ByteBufCodecs.list(256)).map(MapLayoutPayload::new, MapLayoutPayload::maps);

    /** Client side: what to do with them (set by the client's setup; the server never calls it). */
    public static volatile Consumer<List<MapLayout>> receiver = m -> {};

    @Override
    public Type<MapLayoutPayload> type() {
        return TYPE;
    }

    static void handle(MapLayoutPayload payload, IPayloadContext context) {
        receiver.accept(payload.maps());
    }
}
