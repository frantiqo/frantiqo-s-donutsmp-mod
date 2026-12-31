

package dh;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

class Confirm extends Screen {
    private final String question;
    private final String heading;
    private final String yesLabel;
    private final Runnable yes;

    Confirm(String question, Runnable yes) {
        this(question, "PAYMENT PROTECTION", "SEND", yes);
    }

    Confirm(String question, String heading, String yesLabel, Runnable yes) {
        super(Component.literal("Confirm"));
        this.question = question;
        this.heading = heading;
        this.yesLabel = yesLabel;
        this.yes = yes;
    }

    static void box(GuiGraphicsExtractor g, int cx, int cy, String q) {
        boxAt(g, cx, cy - 55, q, "BUY PROTECTION", "BUY");
    }

    static void boxAt(GuiGraphicsExtractor g,
                      int cx,
                      int top,
                      String q,
                      String heading,
                      String yesLabel) {
        var font = Minecraft.getInstance().font;

        int w = Math.max(
                340,
                Math.max(font.width(q), font.width(heading)) + 44
        );

        int left = cx - w / 2;
        int bottom = top + 90;

        g.fill(left - 4, top - 4, left + w + 4, bottom + 4, 0xF0000000);
        g.fill(left, top, left + w, bottom, 0xFF170609);

        g.fill(left, top, left + w, top + 3, 0xFFFF2020);
        g.fill(left, top + 3, left + 4, bottom, 0xFFFF2020);
        g.fill(left + w - 4, top + 3, left + w, bottom, 0xFFFF2020);
        g.fill(left, bottom - 4, left + w, bottom, 0xFFFF2020);

        g.text(
                font,
                heading,
                cx - font.width(heading) / 2,
                top + 10,
                0xFFFF3B3B
        );

        g.text(
                font,
                q,
                cx - font.width(q) / 2,
                top + 36,
                0xFFFFFFFF
        );

        g.fill(cx - 90, top + 62, cx - 10, top + 82, 0xFFB91C1C);
        g.fill(cx + 10, top + 62, cx + 90, top + 82, 0xFF7F1D1D);

        g.text(
                font,
                yesLabel,
                cx - 50 - font.width(yesLabel) / 2,
                top + 68,
                -1
        );

        g.text(
                font,
                "CANCEL",
                cx + 50 - font.width("CANCEL") / 2,
                top + 68,
                -1
        );
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g,
                                   int mx, int my, float delta) {
        boxAt(
                g,
                width / 2,
                height / 2 - 55,
                question,
                heading,
                yesLabel
        );
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        int cx = width / 2;
        int top = height / 2 - 55;

        if (e.y() >= top + 62 && e.y() < top + 82) {
            boolean ok = e.x() >= cx - 90 && e.x() < cx - 10;
            boolean cancel = e.x() >= cx + 10 && e.x() < cx + 90;

            if (ok || cancel) {
                Minecraft.getInstance().gui.setScreen(null);

                if (ok) {
                    yes.run();
                }
            }
        }

        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
