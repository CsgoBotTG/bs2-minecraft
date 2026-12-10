package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server to client: the player's hero (dev.bs2mc.rpg.Hero) for the HUD - level, MHP, MMP, souls, EXP now and at the
 * next level (-1 at the top), ATK, DEF, flasks, MP now. The hero's HP the client works out from the player's health (a share of MHP).
 */
public record HeroPayload(int level, int mhp, int mmp, int souls, int exp, int next, int atk, int def, int flasks, int mp) implements CustomPacketPayload {
    public static final Type<HeroPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "hero"));
    public static final StreamCodec<ByteBuf, HeroPayload> CODEC = new StreamCodec<>() {
        @Override
        public HeroPayload decode(ByteBuf b) {
            return new HeroPayload(ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b),
                    ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.INT.decode(b),
                    ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b));
        }

        @Override
        public void encode(ByteBuf b, HeroPayload p) {
            ByteBufCodecs.VAR_INT.encode(b, p.level);
            ByteBufCodecs.VAR_INT.encode(b, p.mhp);
            ByteBufCodecs.VAR_INT.encode(b, p.mmp);
            ByteBufCodecs.VAR_INT.encode(b, p.souls);
            ByteBufCodecs.VAR_INT.encode(b, p.exp);
            ByteBufCodecs.INT.encode(b, p.next);
            ByteBufCodecs.VAR_INT.encode(b, p.atk);
            ByteBufCodecs.VAR_INT.encode(b, p.def);
            ByteBufCodecs.VAR_INT.encode(b, p.flasks);
            ByteBufCodecs.VAR_INT.encode(b, p.mp);
        }
    };

    /** Client side: the last one (null before the first). */
    public static volatile HeroPayload shown;

    @Override
    public Type<HeroPayload> type() {
        return TYPE;
    }

    static void handle(HeroPayload payload, IPayloadContext context) {
        shown = payload;
    }
}
