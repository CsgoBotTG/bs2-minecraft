package dev.bs2mc.story;

import dev.bs2mc.data.RObject;
import dev.bs2mc.map.MapWorld;
import dev.bs2mc.net.AudioPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The game's sound on the server, as RPG Maker keeps it: the music and the background sound playing now (each player
 * in Wonderland hears them, one who comes later too), the music saved by Save BGM, that of the fights (Change Battle
 * BGM), the music of a map the party comes to (its autoplay), the fight's music and the one before it after.
 */
public final class StoryAudio {
    private static AudioPayload bgm, bgs, saved, beforeBattle;
    private static RObject battleBgm;                       // (Change Battle BGM; null: the system's)
    private static int lastMap;
    // A reconnect can have the same UUID as the old listener but an empty sound engine.
    private static final Map<ServerPlayer, Listener> heard = new WeakHashMap<>();

    /** Parallel pages in the ward request both loops on every tick. A new play after
     * a stop, a different fade or even just a pitch change must still reach that viewer. */
    static final class Listener {
        private AudioPayload music, ambient;

        boolean accepts(AudioPayload next) {
            switch (next.kind()) {
                case "bgm" -> {
                    if (next.equals(music)) return false;
                    music = next;
                }
                case "bgs" -> {
                    if (next.equals(ambient)) return false;
                    ambient = next;
                }
            }
            return true;
        }
    }

    private StoryAudio() {}

    public static void reset() {
        bgm = bgs = saved = beforeBattle = null;
        battleBgm = null;
        lastMap = 0;
        heard.clear();
    }

    private static AudioPayload of(String kind, RObject f) {
        return new AudioPayload(kind, f == null ? "" : f.s("name"), f == null ? 100 : f.i("volume"), f == null ? 100 : f.i("pitch"), 0);
    }

    /** A move route's "Play SE" (command 44): to everyone, as the interpreter's 250. */
    static void routeSe(java.util.List<Object> params) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null && !params.isEmpty() && params.get(0) instanceof RObject f) play(server, "se", f, 0);
    }

    static void senChanged(MinecraftServer server, int value, int delta) {
        ServerLevel level = server.getLevel(MapWorld.WONDERLAND);
        if (level == null) return;
        var note = net.minecraft.network.chat.Component.translatable("message.bs2mc.sen", value,
                delta > 0 ? "+" + delta : String.valueOf(delta));
        for (ServerPlayer player : level.players()) player.sendSystemMessage(note, true);
        send(server, new AudioPayload("se", delta > 0 ? "Heal7" : "Down2", 80, 100, 0));
    }

    /** What an event plays (Interpreter.Host#audio). */
    static void play(MinecraftServer server, String kind, RObject file, int fade) {
        switch (kind) {
            case "bgm" -> { bgm = file == null ? null : of("bgm", file); send(server, file == null ? new AudioPayload("bgm", "", 0, 0, fade) : bgm); }
            case "bgs" -> { bgs = file == null ? null : of("bgs", file); send(server, file == null ? new AudioPayload("bgs", "", 0, 0, fade) : bgs); }
            case "save" -> saved = bgm;
            case "resume" -> { bgm = saved; send(server, bgm != null ? bgm : new AudioPayload("bgm", "", 0, 0, 0)); }
            case "battle" -> battleBgm = file;
            case "se" -> {
                // 251 stops SE. A blank recording in 250 is just silent.
                if (file == null || !file.s("name").isEmpty()) send(server, of(kind, file));
            }
            default -> { if (file != null) send(server, of(kind, file)); }      // me
        }
    }

    private static boolean ward(int map) {
        return map >= 66 && map <= 69 || map == 85;
    }

    /** A fight begins: its music (the troop's own - a boss's -, else the one chosen for fights, else the system's). */
    static void battleStarts(MinecraftServer server, StoryData.Troop troop) {
        beforeBattle = bgm;
        RObject music = troop != null && troop.music() != null ? troop.music() : battleBgm != null ? battleBgm : StoryData.systemAudio("battle_bgm");
        if (music == null || music.s("name").isEmpty()) return;
        bgm = of("bgm", music);
        send(server, bgm);
    }

    /** It is over: won, the victory tune; the music from before. */
    static void battleOver(MinecraftServer server, int result) {
        if (result == 0) {
            RObject me = StoryData.systemAudio("battle_end_me");
            if (me != null && !me.s("name").isEmpty()) send(server, of("me", me));
        }
        bgm = beforeBattle;
        beforeBattle = null;
        send(server, bgm != null ? bgm : new AudioPayload("bgm", "", 0, 0, 1));
    }

    /** Every tick: the party came to another map (its music, if it has its own); players who came since hear what plays. */
    static void tick(MinecraftServer server, int partyMap) {
        if (partyMap != lastMap && partyMap > 0) {
            boolean leavingWard = ward(lastMap) && !ward(partyMap);
            // 66–69 also play separate hallucinations (250) over the loop. 251 would cut
            // the door and the destination's effects too, so end just the ward sounds.
            if (leavingWard) send(server, new AudioPayload("ward_exit", "", 0, 0, 0));
            RObject[] a = StoryData.mapAudio(partyMap);
            if (a[0] != null && !a[0].s("name").isEmpty()) play(server, "bgm", a[0], 0);
            // An empty autoplay track means silence. A missing track inherits the previous map.
            if (a[1] != null) play(server, "bgs", a[1].s("name").isEmpty() ? null : a[1], 0);
            // The server already cleared bgs when 246 began, but a client may still be fading out.
            else if (leavingWard) play(server, "bgs", null, 0);
        }
        if (partyMap > 0) lastMap = partyMap;
        ServerLevel w = server.getLevel(MapWorld.WONDERLAND);
        if (w == null) return;
        for (ServerPlayer p : w.players()) {
            if (bgm != null) sendTo(p, bgm);
            if (bgs != null) sendTo(p, bgs);
        }
        heard.keySet().removeIf(p -> w.getPlayerByUUID(p.getUUID()) != p);
    }

    private static void sendTo(ServerPlayer player, AudioPayload packet) {
        if (heard.computeIfAbsent(player, ignored -> new Listener()).accepts(packet))
            PacketDistributor.sendToPlayer(player, packet);
    }

    private static void send(MinecraftServer server, AudioPayload p) {
        ServerLevel w = server.getLevel(MapWorld.WONDERLAND);
        if (w == null) return;
        for (ServerPlayer pl : w.players()) sendTo(pl, p);
    }
}
