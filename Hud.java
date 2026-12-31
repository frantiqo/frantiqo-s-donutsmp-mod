
package dh;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import java.util.*;
import static dh.Core.*;

class Hud {
    record Line(String s, int color) {}
    record Bounds(int x, int y, int width, int height) {}

    static int color(String hex, int alpha) {
        try {
            return (alpha << 24)
                    | (Integer.parseInt(hex.replace("#", ""), 16) & 0xFFFFFF);
        } catch (Exception e) {
            return (alpha << 24) | 0x22D3EE;
        }
    }

    static int accent() {
        return color(cfg.accent, 255);
    }

    static int text() {
        return color(cfg.text, 255);
    }

    static String signed(double v) {
        return (v < 0 ? "-" : "+") + fmt(Math.abs(v));
    }

    static int sign(double v) {
        return color(v < 0 ? cfg.minus : cfg.plus, 255);
    }

    static float scale() {
        return Math.max(50, Math.min(200, cfg.hudScale)) / 100f;
    }

    static void panel(GuiGraphicsExtractor g,
                      int x, int y, int w, int h) {
        int alpha = Math.max(20, Math.min(100, cfg.opacity)) * 255 / 100;

        g.fill(x - 3, y + 2, x + w + 3, y + h - 2, 0xD9000000);
        g.fill(x, y, x + w, y + h, color(cfg.bg, Math.max(150, alpha)));
        g.fill(x, y, x + w, y + 1, accent());
        g.fill(x, y + 1, x + 2, y + h - 1, accent());
        g.fill(x + w - 2, y + 1, x + w, y + h - 1, accent());
    }

    static int contentWidth(List<Line> lines) {
        var font = Minecraft.getInstance().font;
        int w = 120;

        for (Line line : lines) {
            w = Math.max(w, font.width(line.s()) + 16);
        }

        return w;
    }

    static int contentHeight(List<Line> lines) {
        return lines.isEmpty() ? 0 : lines.size() * 11 + 9;
    }

    static Bounds bounds(int x, int y, List<Line> lines) {
        if (lines.isEmpty()) return new Bounds(x, y, 0, 0);

        float scale = scale();

        return new Bounds(
                x,
                y,
                (int) Math.ceil(contentWidth(lines) * scale),
                (int) Math.ceil(contentHeight(lines) * scale)
        );
    }

    static boolean contains(Bounds b, double x, double y) {
        return b.width() > 0
                && x >= b.x()
                && x <= b.x() + b.width()
                && y >= b.y()
                && y <= b.y() + b.height();
    }

    static void block(GuiGraphicsExtractor g,
                      int x, int y, List<Line> lines) {
        if (lines.isEmpty()) return;

        var font = Minecraft.getInstance().font;
        float scale = scale();

        int w = contentWidth(lines);
        int h = contentHeight(lines);

        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);

        panel(g, 0, 0, w, h);

        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            g.text(font, line.s(), 8, 6 + i * 11, line.color());
        }

        g.pose().popMatrix();
    }

    static List<Line> mainLines() {
        List<Line> lines = new ArrayList<>();

        double daily = cfg.nowMoney - cfg.startMoney;

        if (cfg.showBalance) {
            lines.add(cfg.balanceKnown
                    ? new Line("Balance: " + fmt(cfg.nowMoney), text())
                    : new Line("Balance: type /bal", text()));

            if (cfg.balanceKnown) {
                lines.add(new Line(
                        "Today: " + signed(daily),
                        sign(daily)
                ));
            }
        }

        if (cfg.showCraft && market != null) {
            lines.add(new Line("Craft: " + market.topCraft, text()));
        }

        return lines;
    }

    static List<Line> profitLines() {
        return List.of(
                new Line("PROFIT", accent()),
                new Line("Total: " + signed(cfg.profit), sign(cfg.profit)),
                new Line(cfg.profitRunning ? "Tracking: ON" : "Tracking: PAUSED",
                        text())
        );
    }

    static List<Line> eventLines(long now) {
        List<Line> lines = new ArrayList<>();

        if (raffleOpen) {
            lines.add(new Line("FREE GIVEAWAY", accent()));
            lines.add(new Line("Type " + cfg.keyword + " to join", text()));

            lines.add(new Line(
                    "Joined: " + entrants.size()
                            + (raffleEnd > 0
                            ? " | " + Math.max(0,
                            (raffleEnd - now + 999) / 1000) + "s"
                            : ""),
                    text()
            ));

            entrants.stream().limit(5)
                    .forEach(n -> lines.add(new Line("  " + n, text())));
        }

        if (now < auctionEnd + 15_000 && auctionEnd > 0) {
            boolean live = now < auctionEnd;

            lines.add(new Line(
                    (live
                            ? "AUCTION " + (auctionEnd - now + 999) / 1000 + "s: "
                            : "SOLD: ") + auctionItem,
                    accent()
            ));

            lines.add(new Line(
                    "Value: " + (auctionValue > 0
                            ? fmt(auctionValue) : "unknown"),
                    text()
            ));

            lines.add(new Line(
                    topBidder.isEmpty()
                            ? "No bids yet"
                            : topBidder + ": " + fmt(topBid),
                    color(cfg.plus, 255)
            ));

            if (live) {
                lines.add(new Line("Payments to you count as bids", text()));
            }
        }

        return lines;
    }

    static Bounds mainBounds() {
        return bounds(cfg.hudX, cfg.hudY, mainLines());
    }

    static Bounds profitBounds() {
        return bounds(cfg.profitX, cfg.profitY, profitLines());
    }

    static Bounds eventBounds() {
        return bounds(cfg.eventX, cfg.eventY, eventLines(System.currentTimeMillis()));
    }

    static void draw(GuiGraphicsExtractor g) {
        long now = System.currentTimeMillis();

        if (cfg.hud) {
            block(g, cfg.hudX, cfg.hudY, mainLines());
            block(g, cfg.profitX, cfg.profitY, profitLines());
        }

        if (cfg.showEvents) {
            block(g, cfg.eventX, cfg.eventY, eventLines(now));
        }

        if (now < popupUntil) {
            var font = Minecraft.getInstance().font;

            int w = font.width(popupText) + 24;
            int x = (g.guiWidth() - w) / 2;

            panel(g, x, 30, w, 24);
            g.text(font, popupText, x + 12, 38, text());
        }
    }
}
