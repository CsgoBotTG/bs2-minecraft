package dev.bs2mc.client;

import dev.bs2mc.net.GuidePayload;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;

final class GuideScreen extends Screen {
    private final GuidePayload state;
    private int page;

    GuideScreen(GuidePayload state) {
        super(Component.translatable("key.bs2mc.guide"));
        this.state = state;
        page = state.lesson() / 10;
    }

    @Override protected void init() {
        int x = width / 2 - 150, y = height / 2 - 67;
        for (int i = 0; i < 10; i++) {
            int id = page * 10 + i;
            var label = Component.literal((state.marks() & (1 << id)) != 0 ? "✓ " : "")
                    .append(Component.translatable("guide.bs2mc.lesson." + id));
            if (id == state.lesson()) label.withStyle(net.minecraft.ChatFormatting.GOLD);
            action(label, x + (i % 2) * 152, y + i / 2 * 22, 148, id)
                    .setTooltip(Tooltip.create(Component.translatable("guide.bs2mc.tip." + id)));
        }
        action(Component.translatable("guide.bs2mc.retry"), x, y + 116, 96, GuidePayload.RETRY);
        action(Component.translatable("guide.bs2mc.home"), x + 102, y + 116, 96, GuidePayload.HOME);
        addRenderableWidget(Button.builder(Component.translatable("guide.bs2mc.page", 2 - page), b -> {
            page = 1 - page;
            rebuildWidgets();
        }).bounds(x + 204, y + 116, 96, 20).build());
        action(Component.translatable("guide.bs2mc.hints", state.hints() ? CommonComponents.GUI_YES : CommonComponents.GUI_NO),
                x + 178, y - 25, 122, GuidePayload.HINTS);
        addRenderableWidget(Button.builder(Component.translatable("guide.bs2mc.controls", TalkKey.KEY.getTranslatedKeyMessage()),
                b -> minecraft.setScreen(new KeyBindsScreen(this, minecraft.options)))
                .bounds(x, y - 25, 174, 20).build());
        var layout = addRenderableWidget(Button.builder(Component.translatable("guide.bs2mc.layout",
                        Component.keybind("key.bs2mc.layout")), b -> minecraft.setScreen(new HudLayout()))
                .bounds(x, y + 140, 148, 20).build());
        layout.setTooltip(Tooltip.create(Component.translatable("guide.bs2mc.layout_help")));
        addRenderableWidget(Button.builder(Component.translatable("guide.bs2mc.pause"),
                b -> minecraft.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true)))
                .bounds(x + 152, y + 140, 148, 20).build());
    }

    private Button action(Component text, int x, int y, int w, int action) {
        return addRenderableWidget(Button.builder(text, b -> {
            GuideClient.send(action);
            onClose();
        }).bounds(x, y, w, 20).build());
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        super.extractRenderState(g, mouseX, mouseY, partial);
        g.centeredText(font, title, width / 2, height / 2 - 107, 0xFFE8DCC0);
    }
}
