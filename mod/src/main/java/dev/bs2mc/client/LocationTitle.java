package dev.bs2mc.client;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.RObject;
import dev.bs2mc.map.MapWorld;
import dev.bs2mc.net.StaminaPayload;
import dev.bs2mc.net.StatesPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** RPG::Map.display_name, never the editor's MapInfos name. Adjacent rooms often share one title. */
final class LocationTitle {
    private static final int DURATION = 60;
    private final Map<Integer, CompletableFuture<String>> names = new HashMap<>();
    private String previous = "";
    private int remaining;
    private boolean visible;

    static void register(IEventBus bus) {
        var title = new LocationTitle();
        bus.addListener((RegisterGuiLayersEvent e) ->
                e.registerAboveAll(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "location"), title::render));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> title.tick());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            title.names.clear();
            title.previous = "";
            title.remaining = 0;
            title.visible = false;
        });
    }

    static String read(int id) {
        var files = Bs2Game.files();
        if (files == null || id == 29) return ""; // debug room
        try {
            if (files.loadData(String.format(Locale.ROOT, "Map%03d", id)) instanceof RObject map) {
                String name = map.s("display_name").strip();
                return name.contains("\\") ? "" : name; // unresolved variable on 204
            }
        } catch (IOException | RuntimeException ex) {
            com.mojang.logging.LogUtils.getLogger().warn("Cannot read map {} display name: {}", id, ex.toString());
        }
        return "";
    }

    private static boolean playable(Minecraft mc) {
        return mc.screen == null && !mc.options.hideGui && !ScreenFx.obscuresLocation();
    }

    private void tick() {
        var mc = Minecraft.getInstance();
        visible = false;
        if (mc.level == null || mc.level.dimension() != MapWorld.WONDERLAND || mc.player == null) return;
        var map = ClientMaps.at(mc.player.getBlockX(), mc.player.getBlockZ());
        if (map == null) return;
        // Only poll the current room. A late read from an earlier transfer cannot replace its label.
        var future = names.computeIfAbsent(map.mapId(), id ->
                CompletableFuture.supplyAsync(() -> read(id), Util.nonCriticalIoPool()));
        String name = future.getNow(null);
        if (name != null) visible = update(name, playable(mc));
    }

    boolean update(String name, boolean playable) {
        if (name.isEmpty()) {
            remaining = 0;
            return false;
        }
        if (!previous.equals(name)) {
            previous = name;
            remaining = DURATION;
        }
        if (!playable || remaining == 0) return false;
        remaining--;
        return true;
    }

    private void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        var mc = Minecraft.getInstance();
        if (!visible || !playable(mc)) return;
        // Leave the top-left status rows readable when stamina or a timed effect is present.
        int y = (StaminaPayload.shown.show() ? 18 : 7) + StatesPayload.shown.size() * (mc.font.lineHeight + 4);
        int width = mc.font.width(previous);
        float fade = Math.min(1F, Math.min((DURATION - remaining) / 6F, (remaining + 1) / 12F));
        g.fill(4, y - 3, width + 15, y + mc.font.lineHeight + 3, (int) (189 * fade) << 24 | 0x100D14);
        g.fill(4, y - 3, 5, y + mc.font.lineHeight + 3, (int) (230 * fade) << 24 | 0xB39362);
        g.text(mc.font, previous, 10, y, (int) (255 * fade) << 24 | 0xF1E3C6, true);
    }
}
