package dh;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

class Confirm extends Screen {
    private final String question;
    private final Runnable yes;
    Confirm(String question, Runnable yes) { super(Component.literal("Confirm")); this.question = question; this.yes = yes; }

    static void box(GuiGraphicsExtractor g, int cx, int cy, String q) {
        var font = Minecraft.getInstance().font;
        int w = Math.max(220, font.width(q) + 30);
        Hud.panel(g, cx - w / 2, cy - 30, w, 66);
        g.text(font, q, cx - font.width(q) / 2, cy - 18, Hud.text());
        g.fill(cx - 90, cy + 4, cx - 10, cy + 24, 0xFF15803D);
        g.fill(cx + 10, cy + 4, cx + 90, cy + 24, 0xFFB91C1C);
        g.text(font, "Confirm", cx - 50 - font.width("Confirm") / 2, cy + 10, -1);
        g.text(font, "Cancel", cx + 50 - font.width("Cancel") / 2, cy + 10, -1);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        box(g, width / 2, height / 2, question);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        int cx = width / 2, cy = height / 2;
        if (e.y() >= cy + 4 && e.y() < cy + 24) {
            boolean ok = e.x() >= cx - 90 && e.x() < cx - 10;
            if (ok || (e.x() >= cx + 10 && e.x() < cx + 90)) {
                Minecraft.getInstance().gui.setScreen(null);
                if (ok) yes.run();
            }
        }
        return true;
    }
}
