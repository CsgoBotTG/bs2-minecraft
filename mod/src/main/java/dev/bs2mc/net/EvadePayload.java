package dev.bs2mc.net;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.combat.PlayerCombat;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * "I dodge" - sent by a client when its player presses the evade key (a payload is a small custom network message).
 * The client moves its own player (it is in charge of its movement); the server only grants the invincibility
 * frames, so a blow landing during them misses ({@link PlayerCombat#evade}).
 */
public record EvadePayload() implements CustomPacketPayload {
    public static final Type<EvadePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "evade"));
    /** Nothing to write: the message itself is the news. */
    public static final StreamCodec<RegistryFriendlyByteBuf, EvadePayload> CODEC = StreamCodec.unit(new EvadePayload());

    @Override
    public Type<EvadePayload> type() {
        return TYPE;
    }

    /** Registers the mod's network messages (version "4": client and server must have the same). */
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("4").optional().playToClient(HeroProfilePayload.TYPE, HeroProfilePayload.CODEC, HeroProfilePayload::handle);
        event.registrar("4").optional().playToServer(SkillOrderPayload.TYPE, SkillOrderPayload.CODEC, SkillOrderPayload::handle);
        event.registrar("4").optional().playToServer(WorldReadyPayload.TYPE, WorldReadyPayload.CODEC, WorldReadyPayload::handle);
        event.registrar("4")
                .playToServer(FlyoverReadyPayload.TYPE, FlyoverReadyPayload.CODEC, FlyoverReadyPayload::handle)
                .playToServer(TYPE, CODEC, EvadePayload::handle)
                .playToClient(StatesPayload.TYPE, StatesPayload.CODEC, StatesPayload::handle)
                .playToClient(HeroPayload.TYPE, HeroPayload.CODEC, HeroPayload::handle)
                .playToClient(StaminaPayload.TYPE, StaminaPayload.CODEC, StaminaPayload::handle)
                .playToClient(MapLayoutPayload.TYPE, MapLayoutPayload.CODEC, MapLayoutPayload::handle)
                .playToClient(StoryPayload.TYPE, StoryPayload.CODEC, StoryPayload::handle)
                .playToClient(StoryHintPayload.TYPE, StoryHintPayload.CODEC, StoryHintPayload::handle)
                .playToClient(AudioPayload.TYPE, AudioPayload.CODEC, AudioPayload::handle)
                .playToClient(ScreenPayload.TYPE, ScreenPayload.CODEC, ScreenPayload::handle)
                .playToClient(TravelPayload.TYPE, TravelPayload.CODEC, TravelPayload::handle)
                .playToServer(TravelPickPayload.TYPE, TravelPickPayload.CODEC, TravelPickPayload::handle)
                .playToServer(StoryInputPayload.TYPE, StoryInputPayload.CODEC, StoryInputPayload::handle)
                .playToServer(UseItemPayload.TYPE, UseItemPayload.CODEC, UseItemPayload::handle)
                .playToServer(MenuPickPayload.TYPE, MenuPickPayload.CODEC, MenuPickPayload::handle)
                .playToClient(MenuPayload.TYPE, MenuPayload.CODEC, MenuPayload::handle);
    }

    /** On the server's main thread. */
    private static void handle(EvadePayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        boolean accepted = !player.isSpectator() && !player.isPassenger() && !player.getAbilities().flying
                && player.isAlive() && dev.bs2mc.story.StoryRunner.canEvade()
                && PlayerCombat.evade(player, player.level().getGameTime());
        if (!accepted) dev.bs2mc.map.MapWorld.cancelDash(player);
        dev.bs2mc.diagnostics.PerformanceLog.record("evade", "accepted=%s", accepted);
    }
}
