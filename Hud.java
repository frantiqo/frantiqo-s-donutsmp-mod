package dh;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import java.util.*;
import static dh.Core.*;

class Hud {
    static int color(String hex, int alpha) {
        try { return (alpha << 24) | (Integer.parseInt(hex.replace("#", ""), 16) & 0xFFFFFF); }
        catch (Exception e) { return (alpha << 24) | 0x22D3EE; }
    }
    static int accent() { return color(cfg.accent, 255); }
    static int text() { return color(cfg.text, 255); }
    static String signed(double v) { return (v < 0 ? "-" : "+") + fmt(Math.abs(v)); }
    static int sign(double v) { return color(v < 0 ? cfg.minus : cfg.plus, 255); }

    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        int alpha = Math.max(20, Math.min(100, cfg.opacity)) * 255 / 100;
        g.fill(x - 3, y + 2, x + w + 3, y + h - 2, 0xD9000000);
        g.fill(x, y, x + w, y + h, color(cfg.bg, Math.max(150, alpha)));
        g.fill(x, y, x + w, y + 1, accent());
        g.fill(x, y + 1, x + 2, y + h - 1, accent());
        g.fill(x + w - 2, y + 1, x + w, y + h - 1, accent());
    }

    record Line(String s, int color) {}

    static void block(GuiGraphicsExtractor g, int x, int y, List<Line> lines) {
        if (lines.isEmpty()) return;
        var font = Minecraft.getInstance().font;
        float scale = Math.max(50, Math.min(200, cfg.hudScale)) / 100f;
        int w = 120;
        for (Line l : lines) w = Math.max(w, font.width(l.s) + 16);
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        panel(g, 0, 0, w, lines.size() * 11 + 9);
        for (int i = 0; i < lines.size(); i++) g.text(font, lines.get(i).s, 8, 6 + i * 11, lines.get(i).color);
        g.pose().popMatrix();
    }

    static void draw(GuiGraphicsExtractor g) {
        long now = System.currentTimeMillis();
        if (cfg.hud) {
            List<Line> l = new ArrayList<>();
            double bal = cfg.nowMoney - cfg.startMoney;
            String today = java.time.LocalDate.now().toString();
            double flip = cfg.flips.stream().filter(f -> f.day.equals(today)).mapToDouble(f -> f.sell - f.buy).sum();
            if (cfg.showBalance) l.add(cfg.day.isEmpty() ? new Line("Balance: type /bal", text())
                    : new Line("Balance change: " + signed(bal), sign(bal)));
            if (cfg.showFlip) l.add(new Line("Flip profit: " + signed(flip), sign(flip)));
            if (cfg.showCraft) l.add(new Line("Craft: " + market.topCraft, text()));
            if (cfg.showOrder) l.add(new Line("Order flip: " + market.topFlip, text()));
            block(g, cfg.hudX, cfg.hudY, l);
        }
        if (cfg.showEvents) {
            List<Line> l = new ArrayList<>();
            if (raffleOpen) {
                l.add(new Line("FREE GIVEAWAY", accent()));
                l.add(new Line("Type " + cfg.keyword + " to join", text()));
                l.add(new Line("Joined: " + entrants.size() + (raffleEnd > 0 ? " | " + Math.max(0, (raffleEnd - now + 999) / 1000) + "s" : ""), text()));
                entrants.stream().limit(5).forEach(n -> l.add(new Line("  " + n, text())));
            }
            if (now < auctionEnd + 15_000) {
                boolean live = now < auctionEnd;
                l.add(new Line((live ? "AUCTION " + (auctionEnd - now + 999) / 1000 + "s: " : "SOLD: ") + auctionItem, accent()));
                l.add(new Line("Value: " + (auctionValue > 0 ? fmt(auctionValue) : "unknown"), text()));
                l.add(new Line(topBidder.isEmpty() ? "No bids yet" : topBidder + ": " + fmt(topBid), color(cfg.plus, 255)));
                if (live) l.add(new Line("Payments to you count as bids", text()));
            }
            block(g, cfg.eventX, cfg.eventY, l);
        }
        if (now < popupUntil) {
            var font = Minecraft.getInstance().font;
            int w = font.width(popupText) + 24, x = (g.guiWidth() - w) / 2;
            panel(g, x, 30, w, 24);
            g.text(font, popupText, x + 12, 38, text());
        }
    }
}
