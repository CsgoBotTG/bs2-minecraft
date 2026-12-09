package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The server tells a player their stamina (0-1) for the bar in the corner: when it shows a change, and every 2 s.
 * {@code show}: in a fight or not full (a full bar out of a fight is hidden); {@code winded}: run out while running.
 */
public record StaminaPayload(float stamina, boolean show, boolean winded) implements CustomPacketPayload {
    public static final Type<StaminaPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "stamina"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StaminaPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, StaminaPayload::stamina, ByteBufCodecs.BOOL, StaminaPayload::show, ByteBufCodecs.BOOL, StaminaPayload::winded,
            StaminaPayload::new);

    /** Client side: what the server last sent. */
    public static volatile StaminaPayload shown = new StaminaPayload(1, false, false);

    @Override
    public Type<StaminaPayload> type() {
        return TYPE;
    }

    static void handle(StaminaPayload payload, IPayloadContext context) {
        shown = payload;
    }
}
