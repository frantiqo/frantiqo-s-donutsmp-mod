
package dh;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

class Confirm extends Screen {
    private final String question;
    private final Runnable yes;

    Confirm(String question, Runnable yes) {
        super(Component.literal("Confirm"));
        this.question = question;
        this.yes = yes;
    }

    static void box(GuiGraphicsExtractor g, int cx, int cy, String q) {
        var font = Minecraft.getInstance().font;
        int w = Math.max(340, font.width(q) + 44);
        int left = cx - w / 2;
        int top = cy - 55;

        g.fill(left - 4, top - 4, left + w + 4, top + 94, 0xF0000000);
        g.fill(left, top, left + w, top + 90, 0xFF170609);
        g.fill(left, top, left + w, top + 3, 0xFFFF2020);
        g.fill(left, top + 3, left + 4, top + 90, 0xFFFF2020);
        g.fill(left + w - 4, top + 3, left + w, top + 90, 0xFFFF2020);
        g.fill(left, top + 86, left + w, top + 90, 0xFFFF2020);

        String warning = "!!! BUY PROTECTION !!!";
        g.text(font, warning, cx - font.width(warning) / 2, cy - 45, 0xFFFF3B3B);
        g.text(font, q, cx - font.width(q) / 2, cy - 19, 0xFFFFFFFF);

        g.fill(cx - 90, cy + 4, cx - 10, cy + 24, 0xFFB91C1C);
        g.fill(cx + 10, cy + 4, cx + 90, cy + 24, 0xFF7F1D1D);

        g.text(font, "BUY", cx - 50 - font.width("BUY") / 2, cy + 10, -1);
        g.text(font, "CANCEL", cx + 50 - font.width("CANCEL") / 2, cy + 10, -1);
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
            boolean cancel = e.x() >= cx + 10 && e.x() < cx + 90;

            if (ok || cancel) {
                Minecraft.getInstance().gui.setScreen(null);
                if (ok) yes.run();
            }
        }
        return true;
    }
}
