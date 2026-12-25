package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Optional pause-menu data. The existing v4 HUD packet stays wire-compatible. */
public record HeroProfilePayload(String name, String role, String oath, String face, int faceIndex,
                                 int sen, int mat, int mdf, int agi, int luk) implements CustomPacketPayload {
    public static final Type<HeroProfilePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "hero_profile"));
    public static final StreamCodec<ByteBuf, HeroProfilePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, HeroProfilePayload::name,
            ByteBufCodecs.STRING_UTF8, HeroProfilePayload::role,
            ByteBufCodecs.STRING_UTF8, HeroProfilePayload::oath,
            ByteBufCodecs.STRING_UTF8, HeroProfilePayload::face,
            ByteBufCodecs.VAR_INT, HeroProfilePayload::faceIndex,
            ByteBufCodecs.VAR_INT, HeroProfilePayload::sen,
            ByteBufCodecs.VAR_INT, HeroProfilePayload::mat,
            ByteBufCodecs.VAR_INT, HeroProfilePayload::mdf,
            ByteBufCodecs.VAR_INT, HeroProfilePayload::agi,
            ByteBufCodecs.VAR_INT, HeroProfilePayload::luk,
            HeroProfilePayload::new);

    public static volatile HeroProfilePayload shown;

    @Override public Type<HeroProfilePayload> type() { return TYPE; }

    static void handle(HeroProfilePayload payload, IPayloadContext context) { shown = payload; }
}
