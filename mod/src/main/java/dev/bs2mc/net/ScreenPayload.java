package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.function.Consumer;

/**
 * Server to client: what the story does to the screen, as RPG Maker's commands - {@code op} "fade" [brightness 0-255,
 * ticks, optional destination map], "scroll" [map, event, direction, cells, ticks, following animation with wait or 0],
 * "transfer" [0 black or 1 white, ticks per fade, hold ticks, optional destination map], "tone" [red, green, blue, gray (-255..255), ticks], "flash" [red, green, blue, alpha, ticks], "pic" [number,
 * origin 0 top-left / 1 centre, x, y, zoom x %, zoom y %, opacity 0-255, blend, ticks] with the picture's name
 * (empty: moves the one shown), "erase" [number], "clear" (all back to normal), "fog" [on],
 * "noise" [on], "brain" [frames] (the game's mist, film noise and flash of noise). {@code adult}: part of an adult scene
 * (the game's switch 20 branch) - a player who chose not to see those does not.
 */
public record ScreenPayload(String op, List<Integer> args, String name, boolean adult) implements CustomPacketPayload {
    public static final Type<ScreenPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "screen"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScreenPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, ScreenPayload::op,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), ScreenPayload::args,
            ByteBufCodecs.STRING_UTF8, ScreenPayload::name,
            ByteBufCodecs.BOOL, ScreenPayload::adult,
            ScreenPayload::new);

    /** Client side: client.ScreenFx. */
    public static volatile Consumer<ScreenPayload> receiver = p -> {};

    public int arg(int k) {
        return k < args.size() ? args.get(k) : 0;
    }

    @Override
    public Type<ScreenPayload> type() {
        return TYPE;
    }

    static void handle(ScreenPayload payload, IPayloadContext context) {
        receiver.accept(payload);
    }
}
