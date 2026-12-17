package dev.bs2mc.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Keep the game GUI scale and the combat HUD independent of RPG menus. */
abstract class ScaledMenu extends Screen {
    ScaledMenu(Component title) { super(title); }

    static float factor(int percent, int width, int height) {
        return Math.min(percent / 100F, Math.min(width / 320F, height / 200F));
    }

    private float scale() {
        return factor(Bs2ClientConfig.MENU_SCALE.get(), width, height);
    }

    final int menuWidth() { return Math.round(width / scale()); }
    final int menuHeight() { return Math.round(height / scale()); }

    final MouseButtonEvent local(MouseButtonEvent e) {
        return new MouseButtonEvent(e.x() / scale(), e.y() / scale(), e.buttonInfo());
    }

    final double local(double value) { return value / scale(); }

    @Override public final void extractRenderState(GuiGraphicsExtractor g, int x, int y, float tick) {
        float s = scale();
        g.pose().pushMatrix();
        g.pose().scale(s, s);
        drawMenu(g, (int) (x / s), (int) (y / s), tick);
        g.pose().popMatrix();
    }

    abstract void drawMenu(GuiGraphicsExtractor g, int x, int y, float tick);
}
