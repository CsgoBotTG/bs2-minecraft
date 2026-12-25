package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.rpg.Menus;
import java.util.List;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Editor rows belonging to one open menu. The server alone resolves them to equipped weapon arts. */
public record SkillOrderPayload(String token, List<Integer> rows) implements CustomPacketPayload {
    public static final Type<SkillOrderPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "skill_order"));
    public static final StreamCodec<ByteBuf, SkillOrderPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(64), SkillOrderPayload::token,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(512)), SkillOrderPayload::rows, SkillOrderPayload::new);

    @Override public Type<SkillOrderPayload> type() { return TYPE; }

    static void handle(SkillOrderPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) Menus.saveOrder(player, payload.token, payload.rows);
    }
}
