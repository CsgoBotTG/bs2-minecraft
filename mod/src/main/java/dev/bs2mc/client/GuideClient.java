package dev.bs2mc.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bs2mc.guide.world.GuideWorld;
import dev.bs2mc.net.GuidePayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

final class GuideClient {
    private static final KeyMapping MENU = new KeyMapping("key.bs2mc.guide", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_H, EvadeKey.CATEGORY);
    private static GuidePayload seen;
    private static boolean held;

    static void register(IEventBus bus) {
        GuideHint.register(bus);
        bus.addListener((RegisterKeyMappingsEvent e) -> e.register(MENU));
        NeoForge.EVENT_BUS.addListener(GuideClient::create);
        NeoForge.EVENT_BUS.addListener(GuideClient::position);
        NeoForge.EVENT_BUS.addListener(GuideClient::caption);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, GuideClient::tick);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            GuidePayload.latest = seen = null;
            GuideHint.clear();
            held = false;
        });
    }

    private static Button footer(CreateWorldScreen screen, Component label) {
        for (var child : screen.children())
            if (child instanceof Button b && b.getMessage().equals(label)) return b;
        return null;
    }

    /** The choice belongs to this screen's GameRules, including across resizes and tab switches. */
    private static void create(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof net.minecraft.client.gui.screens.PauseScreen pause
                && pause.showsPauseMenu() && GuidePayload.latest != null) {
            event.addListener(Button.builder(Component.translatable("key.bs2mc.guide"), b -> {
                Minecraft.getInstance().setScreen(null);
                send(GuidePayload.MENU);
            }).bounds(pause.width / 2 - 102, 9, 204, 20).build());
            return;
        }
        if (!(event.getScreen() instanceof CreateWorldScreen screen)) return;
        Button create = footer(screen, Component.translatable("selectWorld.create"));
        Button cancel = footer(screen, CommonComponents.GUI_CANCEL);
        if (create == null || cancel == null) return;
        var state = screen.getUiState();
        Button guide = Button.builder(Component.empty(), b -> {
            var rules = state.getGameRules();
            rules.set(GuideWorld.CREATE.get(), !rules.get(GuideWorld.CREATE.get()), null);
            state.onChanged();
        }).width(94).build();
        guide.setTooltip(Tooltip.create(Component.translatable("guide.bs2mc.description")));
        Runnable refresh = () -> {
            guide.active = !state.isDebug();
            guide.setMessage(Component.translatable("guide.bs2mc.toggle",
                    guide.active && state.getGameRules().get(GuideWorld.CREATE.get())
                            ? CommonComponents.GUI_YES : CommonComponents.GUI_NO));
        };
        state.addListener(s -> refresh.run());
        refresh.run();
        event.addListener(guide);
        guide.setTabOrderGroup(1);
    }

    // Vanilla repositions its footer on resize without firing a second Init event.
    private static void position(ScreenEvent.Render.Pre event) {
        if (!(event.getScreen() instanceof CreateWorldScreen screen)) return;
        for (var child : screen.children()) {
            if (!(child instanceof Button guide)
                    || !(guide.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t)
                    || !t.getKey().equals("guide.bs2mc.toggle")) continue;
            Button create = footer(screen, Component.translatable("selectWorld.create"));
            Button cancel = footer(screen, CommonComponents.GUI_CANCEL);
            if (create == null || cancel == null) return;
            create.setWidth(118);
            cancel.setWidth(82);
            create.setX(screen.width / 2 - 153);
            cancel.setX(screen.width / 2 + 71);
            guide.setPosition(screen.width / 2 - 29, create.getY());
            return;
        }
    }

    private static void caption(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof CreateWorldScreen screen) || screen.getUiState().isDebug()) return;
        var create = footer(screen, Component.translatable("selectWorld.create"));
        // Cycle buttons include their value. Use the name edit field to identify the Game tab.
        if (create == null || screen.children().stream().noneMatch(c -> c instanceof net.minecraft.client.gui.components.EditBox e
                && e.getMessage().equals(Component.translatable("selectWorld.enterName")))) return;
        int y = create.getY() - 25;
        for (var c : screen.children())
            if (c instanceof Button b && b.getY() < create.getY() && b.getBottom() > y - 2) return;
        event.getGuiGraphics().centeredText(Minecraft.getInstance().font,
                Component.translatable("guide.bs2mc.caption"), screen.width / 2, y, 0xFFE8DCC0);
    }

    static void send(int action) {
        if (action != GuidePayload.MENU && action != GuidePayload.EXAMINE) GuideHint.clear();
        ClientPacketDistributor.sendToServer(new GuidePayload.Action(action));
    }

    /** Consume the shared mapping before TalkKey, only after a server training snapshot. */
    private static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        var state = GuidePayload.latest;
        if (state == null || mc.player == null) {
            while (MENU.consumeClick()) {}
            return;
        }
        if (seen != state && mc.screen == null) {
            seen = state;
            if (state.open()) mc.setScreen(new GuideScreen(state));
        }
        while (MENU.consumeClick()) if (mc.screen == null) send(GuidePayload.MENU);
        while (TalkKey.KEY.consumeClick()) {
            if (mc.screen == null && !held) send(GuidePayload.EXAMINE);
            held = true;
        }
        if (!TalkKey.KEY.isDown()) held = false;
    }
}
