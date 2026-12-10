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

/** The server tells a player the maps built in their level: all of them as they arrive ({@code all}), then each one added. */
public record MapLayoutPayload(List<MapLayout> maps, boolean all) implements CustomPacketPayload {
    public static final Type<MapLayoutPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "maps"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MapLayoutPayload> CODEC =
            net.minecraft.network.codec.StreamCodec.composite(MapLayout.STREAM_CODEC.apply(ByteBufCodecs.list(4096)), MapLayoutPayload::maps,
                    ByteBufCodecs.BOOL, MapLayoutPayload::all, MapLayoutPayload::new);

    /** Client side: what to do with them (set by the client's setup; the server never calls it). */
    public static volatile java.util.function.BiConsumer<List<MapLayout>, Boolean> receiver = (m, all) -> {};

    @Override
    public Type<MapLayoutPayload> type() {
        return TYPE;
    }

    static void handle(MapLayoutPayload payload, IPayloadContext context) {
        receiver.accept(payload.maps(), payload.all());
    }
}
