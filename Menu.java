
package dh;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Consumer;
import static dh.Core.*;
import static dh.Hud.*;

class Menu extends Screen {
    static final String[] TABS = {"Craft", "Smelt", "Crafter", "Order flips", "Flipping", "My orders", "Giveaway", "Auction", "HUD", "Settings", "Buy protect", "Pay protect"};
    static final String[] TIMES = {"1m", "30m", "1d", "30d"};
    static final long[] MS = {60_000L, 1_800_000L, 86_400_000L, 2_592_000_000L};
    static final int W = 440, H = 250;
    static int tab, time = 2;
    static String winner = "", search = "", picked = "", qty = "64", each = "";
    static Map<String, ItemStack> icons;

    private record Zone(int x, int y, int w, int h, Runnable run) {}
    private final List<Zone> zones = new ArrayList<>();
    private volatile List<String[]> rows = List.of();
    private volatile String status = "";

    private int scroll, left, top;
    private final long opened = System.currentTimeMillis();

    // 0 = nic, 1 = hlavní HUD, 2 = event panel
    private int dragTarget;
    private int dragOffsetX, dragOffsetY;

    Menu() {
        super(Component.literal("frantiqo's DonutSMP Mod"));
    }

    // Průhledné menu nerozmazává hru
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float delta) {
        if (!cfg.seeThrough) g.fill(0, 0, width, height, 0xA0050814);
    }

    static Map<String, ItemStack> icons() {
        if (icons == null) {
            icons = new TreeMap<>();
            for (var item : BuiltInRegistries.ITEM)
                if (item != Items.AIR)
                    icons.put(BuiltInRegistries.ITEM.getKey(item).getPath(), new ItemStack(item));
        }
        return icons;
    }

    static String name(String id) {
        var s = icons().get(id);
        return s == null ? id : s.getHoverName().getString();
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        dragTarget = 0;

        int x = left + 96;

        if (tab < 6)
            box(x + 180, top + 8, 150, "Search...", search, v -> {
                search = v;
                scroll = 0;
            });

        if (tab == 5) {
            box(x, top + 30, 130, "Find item...", search, v -> {
                search = v;
                scroll = 0;
            });
            box(x + 140, top + 30, 50, "Count", qty, v -> qty = v);
            box(x + 200, top + 30, 70, "Price each", each, v -> each = v);

        } else if (tab == 6) {
            row(0, "Twitch channel", cfg.twitch, v -> cfg.twitch = v);
            row(1, "Join word", cfg.keyword, v -> {
                if (!v.isBlank()) cfg.keyword = v;
            });
            box(x + 230, top + 8, 100, "Duration sec", "" + cfg.raffleSeconds,
                    v -> cfg.raffleSeconds = Math.max(10, Math.min(3600, (int) num(v, cfg.raffleSeconds))));

        } else if (tab == 7) {
            box(x, top + 30, 150, "Find item...", search, v -> {
                search = v;
                scroll = 0;
            });
            box(x + 160, top + 30, 58, "Seconds", "" + cfg.auctionSeconds,
                    v -> cfg.auctionSeconds = Math.max(5, Math.min(600, (int) num(v, cfg.auctionSeconds))));
            box(x + 225, top + 30, 105, "Manual worth", cfg.auctionWorth, v -> cfg.auctionWorth = v);

        } else if (tab == 8) {
            row(0, "Accent (hex)", cfg.accent, v -> cfg.accent = v);
            row(1, "Background", cfg.bg, v -> cfg.bg = v);
            row(2, "Text", cfg.text, v -> cfg.text = v);
            row(3, "Profit color", cfg.plus, v -> cfg.plus = v);
            row(4, "Loss color", cfg.minus, v -> cfg.minus = v);
            row(5, "Opacity %", "" + cfg.opacity, v -> cfg.opacity = (int) num(v, cfg.opacity));
            row(6, "HUD size %", "" + cfg.hudScale, v -> cfg.hudScale = (int) num(v, cfg.hudScale));

        } else if (tab == 9) {
            row(0, "Outgoing /pay limit", "" + (long) cfg.payLimit,
                    v -> cfg.payLimit = num(v, cfg.payLimit));
            row(1, "Min. sales", "" + cfg.minSales,
                    v -> cfg.minSales = Math.max(1, (int) num(v, cfg.minSales)));
            row(2, "Ignored items", cfg.ignore, v -> cfg.ignore = v);
            row(3, "API key (paste)", "", v -> {
                if (!v.isBlank()) cfg.apiKey = v.trim();
            });
            row(4, "Orders key (paste)", "", v -> {
                if (!v.isBlank()) cfg.ordersKey = v.trim();
            });

        } else if (tab == 10) {
            row(0, "Warn from price", "" + (long) cfg.buyLimit,
                    v -> cfg.buyLimit = num(v, cfg.buyLimit));

        } else if (tab == 11) {
            row(0, "Payment popup from", "" + (long) cfg.popupLimit,
                    v -> cfg.popupLimit = num(v, cfg.popupLimit));
        }

        load();
    }

    private static double num(String s, double old) {
        double v = parse(s);
        return v < 0 ? old : v;
    }

    private void box(int x, int y, int w, String hint, String value, Consumer<String> set) {
        EditBox b = new EditBox(font, x, y, w, 16, Component.literal(hint));
        b.setMaxLength(200);
        b.setHint(Component.literal(hint));
        b.setValue(value);
        b.setResponder(v -> {
            set.accept(v);
            save();
        });
        addRenderableWidget(b);
    }

    private void row(int i, String label, String value, Consumer<String> set) {
        box(left + 190, top + 30 + i * 22, 130, label, value, set);
    }

    private void load() {
        rows = List.of();
        status = "";

        int t = tab;
        long w = MS[time];

        if (t > 3) return;

        status = "Calculating...";

        pool.execute(() -> {
            try {
                rows = t == 3
                        ? market.orderFlips(w)
                        : market.rank(t == 1 ? "smelt" : "craft", w, t == 2);

                status = rows.isEmpty()
                        ? (cfg.apiKey.isBlank() ? "Add your API key in Settings" : "Not enough data yet")
                        : "";

            } catch (Exception e) {
                status = "Error: " + e.getMessage();
            }
        });
    }

    private void button(GuiGraphicsExtractor g, int x, int y, int w,
                        String label, boolean on, int mx, int my, Runnable run) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + 16;

        g.fill(x, y, x + w, y + 16,
                on ? color(cfg.accent, 185)
                        : hover ? 0xD0334A7D : 0xC0172A4D);

        if (on || hover)
            g.fill(x, y, x + 2, y + 16, accent());

        g.text(font, label, x + 7, y + 4, on ? 0xFFFFFFFF : text());
        zones.add(new Zone(x, y, w, 16, run));
    }

    private void open(int t) {
        tab = t;
        scroll = 0;
        search = "";
        rebuildWidgets();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        zones.clear();

        float k = Math.min(1f, (System.currentTimeMillis() - opened) / 180f);
        int slide = (int) ((1 - k) * (1 - k) * 24);

        panel(g, left, top + slide, W, H);
        g.fill(left + 2, top + slide, left + 88, top + slide + H, 0x50050814);
        g.text(font, "frantiqo's DonutSMP", left + 9, top + 9 + slide, accent());

        for (int i = 0; i < TABS.length; i++) {
            int n = i;
            button(g, left + 6, top + 24 + i * 18, 78, TABS[i],
                    tab == i, mx, my, () -> open(n));
        }

        int x = left + 96;

        if (tab < 4) {
            for (int i = 0; i < 4; i++) {
                int n = i;
                button(g, x + i * 34, top + 8, 30, TIMES[i], time == i,
                        mx, my, () -> {
                            time = n;
                            load();
                        });
            }

            long age = lastScan == 0 ? -1 : (System.currentTimeMillis() - lastScan) / 1000;

            button(g, x, top + 30, 80, "Refresh now", false, mx, my, () -> {
                pool.execute(market::scan);
                load();
            });

            g.text(font,
                    status.isEmpty() ? "Updated " + (age < 0 ? "never" : age + "s ago") : status,
                    x + 90, top + 34, 0xFF94A3B8);

            list(g,
                    rows.stream().filter(r -> r[0].contains(search.toLowerCase(Locale.ROOT).replace(' ', '_'))).toList(),
                    52, mx, my, null);

        } else if (tab == 4) {
            String today = LocalDate.now().toString();
            double all = cfg.flips.stream().mapToDouble(f -> f.sell - f.buy).sum();
            double day = cfg.flips.stream().filter(f -> f.day.equals(today)).mapToDouble(f -> f.sell - f.buy).sum();

            g.text(font, "Today " + signed(day), x, top + 34, sign(day));
            g.text(font, "Total " + signed(all), x + 120, top + 34, sign(all));

            list(g,
                    cfg.flips.stream()
                            .filter(f -> f.item.toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT)))
                            .map(f -> new String[]{f.n + "x " + f.item, fmt(f.buy) + " > " + fmt(f.sell), signed(f.sell - f.buy)})
                            .toList(),
                    52, mx, my, null);

        } else if (tab == 5) {
            button(g, x + 280, top + 30, 56, "Add", false, mx, my, () -> {
                double n = parse(qty), p = parse(each);

                if (picked.isEmpty() || n < 1 || p <= 0) {
                    popup("Pick an item, count and price");
                    return;
                }

                cfg.buys.add(new Buy(name(picked), (int) n, p));
                save();
            });

            g.text(font, picked.isEmpty() ? "Pick an item:" : "Selected: " + name(picked),
                    x, top + 52, text());

            pick(g, 64, 3, mx, my);

            g.text(font, "Open (click to delete)", x, top + 118, accent());

            var open = List.copyOf(cfg.buys);

            list(g,
                    open.stream()
                            .map(b -> new String[]{b.n + "x " + b.item, fmt(b.each) + " each", fmt(b.each * b.n)})
                            .toList(),
                    130, mx, my,
                    i -> {
                        cfg.buys.remove(open.get(i));
                        save();
                    });

        } else if (tab == 6) {
            g.text(font, "Twitch channel", x, top + 34, text());
            g.text(font, "Join word", x, top + 56, text());

            button(g, x, top + 80, 100, raffleOpen ? "Close" : "Open free",
                    raffleOpen, mx, my, () -> {
                        raffleOpen = !raffleOpen;

                        if (raffleOpen) {
                            entrants.clear();
                            winner = "";
                            raffleEnd = System.currentTimeMillis() + cfg.raffleSeconds * 1000L;
                            twitch();
                        } else {
                            raffleEnd = 0;
                        }

                        save();
                    });

            button(g, x + 110, top + 80, 80, "Draw winner", false,
                    mx, my, Core::finishRaffle);

            button(g, x + 200, top + 80, 50, "Clear", false, mx, my, () -> {
                entrants.clear();
                winner = "";
                raffleOpen = false;
                raffleEnd = 0;
                save();
            });

            String remaining = raffleOpen
                    ? "   " + Math.max(0, (raffleEnd - System.currentTimeMillis() + 999) / 1000) + "s left"
                    : "";

            g.text(font,
                    "Entries: " + entrants.size() + remaining + "   Winner: " + (winner.isEmpty() ? "—" : winner),
                    x, top + 104, text());

            list(g, entrants.stream().map(n -> new String[]{n, "", ""}).toList(),
                    118, mx, my, null);

        } else if (tab == 7) {
            g.text(font, picked.isEmpty() ? "Pick an item:" : name(picked),
                    x + 160, top + 34, text());

            pick(g, 52, 9, mx, my);

            button(g, x, top + 220, 150, "Start " + cfg.auctionSeconds + "s auction",
                    false, mx, my, () -> {
                        if (picked.isEmpty()) {
                            popup("Pick an item first");
                            return;
                        }

                        auctionItem = name(picked);
                        topBidder = "";
                        topBid = 0;

                        double manual = parse(cfg.auctionWorth);

                        if (!cfg.auctionWorth.isBlank() && manual >= 0) {
                            auctionValue = manual;
                        } else {
                            Double v = market.price(picked, MS[2]);
                            auctionValue = v == null ? 0 : v;
                        }

                        auctionEnd = System.currentTimeMillis() + cfg.auctionSeconds * 1000L;
                        twitch();
                    });

        } else if (tab == 8) {
            String[] labels = {
                    "Accent (hex)", "Background", "Text", "Profit color",
                    "Loss color", "Opacity %", "HUD size %"
            };

            for (int i = 0; i < labels.length; i++)
                g.text(font, labels[i], x, top + 34 + i * 22, text());

            toggle(g, 0, "Balance", cfg.showBalance, mx, my, () -> cfg.showBalance = !cfg.showBalance);
            toggle(g, 1, "Flip profit", cfg.showFlip, mx, my, () -> cfg.showFlip = !cfg.showFlip);
            toggle(g, 2, "Best craft", cfg.showCraft, mx, my, () -> cfg.showCraft = !cfg.showCraft);
            toggle(g, 3, "Order flip", cfg.showOrder, mx, my, () -> cfg.showOrder = !cfg.showOrder);
            toggle(g, 4, "Events", cfg.showEvents, mx, my, () -> cfg.showEvents = !cfg.showEvents);
            toggle(g, 5, "HUD", cfg.hud, mx, my, () -> cfg.hud = !cfg.hud);

            toggle(g, 6, "See-through", cfg.seeThrough, mx, my, () -> {
                cfg.seeThrough = !cfg.seeThrough;
                cfg.opacity = cfg.seeThrough ? 60 : 90;
                rebuildWidgets();
            });

            g.text(font, "Left-click and drag HUD; right-click and drag events",
                    x, top + 232, 0xFF94A3B8);

            draw(g);

        } else if (tab == 9) {
            String[] labels = {
                    "Outgoing /pay limit", "Min. sales", "Ignored items",
                    "API key", "Orders key"
            };

            for (int i = 0; i < labels.length; i++)
                g.text(font, labels[i], x, top + 34 + i * 22, text());

            g.text(font,
                    "API key: " + (cfg.apiKey.isBlank() ? "missing" : "saved")
                            + ", orders key: " + (cfg.ordersKey.isBlank() ? "missing" : "saved"),
                    x, top + 166, 0xFFCBD5E1);

            button(g, x, top + 190, 110, "Reset today", false, mx, my, () -> {
                cfg.startMoney = cfg.nowMoney;
                save();
            });

        } else if (tab == 10) {
            g.text(font, "Buy Protection", x, top + 12, accent());
            g.text(font, "Warn before buying items at or above this price.",
                    x, top + 68, text());
            g.text(font, "Confirmation method:", x, top + 100, text());

            button(g, x, top + 122, 145,
                    cfg.buyMode.equalsIgnoreCase("double") ? "Double click: ON" : "Double click: OFF",
                    cfg.buyMode.equalsIgnoreCase("double"), mx, my, () -> {
                        cfg.buyMode = cfg.buyMode.equalsIgnoreCase("double") ? "popup" : "double";
                        save();
                    });

            button(g, x + 155, top + 122, 145,
                    cfg.buyMode.equalsIgnoreCase("popup") ? "Popup: ON" : "Popup: OFF",
                    cfg.buyMode.equalsIgnoreCase("popup"), mx, my, () -> {
                        cfg.buyMode = "popup";
                        save();
                    });

            g.text(font, "Double click requires the same item twice.",
                    x, top + 154, 0xFFCBD5E1);
            g.text(font, "Popup mode shows a confirmation overlay.",
                    x, top + 172, 0xFFCBD5E1);

        } else if (tab == 11) {
            g.text(font, "Payment Protection", x, top + 12, accent());
            g.text(font, "Show an alert when an incoming payment reaches this limit.",
                    x, top + 68, text());
            g.text(font, "Use k, m or b for shorter amounts.",
                    x, top + 88, 0xFFCBD5E1);
        }

        super.extractRenderState(g, mx, my, delta);
    }

    private void toggle(GuiGraphicsExtractor g, int i, String label,
                        boolean on, int mx, int my, Runnable run) {
        button(g, left + 340, top + 30 + i * 22, 90, label,
                on, mx, my, () -> {
                    run.run();
                    save();
                });
    }

    private void pick(GuiGraphicsExtractor g, int from, int lines, int mx, int my) {
        String q = search.toLowerCase(Locale.ROOT).replace(' ', '_');
        var ids = icons().keySet().stream().filter(id -> id.contains(q)).toList();

        int cols = 18;
        int start = tab == 7
                ? Math.min(scroll, Math.max(0, (ids.size() - 1) / cols)) * cols
                : 0;

        for (int i = 0; i < cols * lines && start + i < ids.size(); i++) {
            String id = ids.get(start + i);

            int x = left + 96 + (i % cols) * 18;
            int y = top + from + (i / cols) * 18;

            boolean hover = mx >= x && mx < x + 18 && my >= y && my < y + 18;

            if (id.equals(picked) || hover)
                g.fill(x, y, x + 18, y + 18, color(cfg.accent, 90));

            g.item(icons().get(id), x + 1, y + 1);

            if (hover)
                g.text(font, name(id), left + 230, top + 222, accent());

            zones.add(new Zone(x, y, 18, 18, () -> picked = id));
        }
    }

    private void list(GuiGraphicsExtractor g, List<String[]> data, int from,
                      int mx, int my, Consumer<Integer> click) {
        int y = top + from;
        int x = left + 96;
        int start = Math.min(scroll, Math.max(0, data.size() - 1));

        for (int i = start; i < data.size() && y + 18 <= top + H - 4; i++, y += 19) {
            String[] r = data.get(i);

            boolean hover = mx >= x && mx < x + 338 && my >= y && my < y + 18;

            g.fill(x, y, x + 338, y + 18,
                    hover ? 0xD0334A7D : 0xB8172A4D);

            var icon = icons().get(r[0].split(" ")[0]);

            if (icon != null)
                g.item(icon, x + 2, y + 1);

            g.text(font, r[0], x + 22, y + 5, text());
            g.text(font, r[1], x + 185, y + 5, accent());
            g.text(font, r[2], x + 278, y + 5,
                    r[2].startsWith("-") ? color(cfg.minus, 255) : color(cfg.plus, 255));

            if (click != null) {
                int n = i;
                zones.add(new Zone(x, y, 338, 18, () -> click.accept(n)));
            }
        }
    }

    private boolean insideDragArea(double x, double y, int px, int py) {
        float scale = Math.max(50, Math.min(200, cfg.hudScale)) / 100f;

        // Oblast panelu; větší rozsah počítá i s delším textem.
        double w = 360 * scale;
        double h = 180 * scale;

        return x >= px && x <= px + w && y >= py && y <= py + h;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (tab == 8) {
            // Levé tlačítko přesouvá hlavní HUD.
            if (e.button() == 0 && cfg.hud
                    && insideDragArea(e.x(), e.y(), cfg.hudX, cfg.hudY)) {
                dragTarget = 1;
                dragOffsetX = (int) e.x() - cfg.hudX;
                dragOffsetY = (int) e.y() - cfg.hudY;
                return true;
            }

            // Pravé tlačítko přesouvá event panel.
            if (e.button() == 1 && cfg.showEvents
                    && insideDragArea(e.x(), e.y(), cfg.eventX, cfg.eventY)) {
                dragTarget = 2;
                dragOffsetX = (int) e.x() - cfg.eventX;
                dragOffsetY = (int) e.y() - cfg.eventY;
                return true;
            }
        }

        for (Zone z : List.copyOf(zones)) {
            if (e.x() >= z.x && e.x() < z.x + z.w
                    && e.y() >= z.y && e.y() < z.y + z.h) {
                z.run.run();
                return true;
            }
        }

        return super.mouseClicked(e, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (tab == 8 && dragTarget != 0) {
            int newX = (int) e.x() - dragOffsetX;
            int newY = (int) e.y() - dragOffsetY;

            if (dragTarget == 1) {
                cfg.hudX = newX;
                cfg.hudY = newY;
            } else if (dragTarget == 2) {
                cfg.eventX = newX;
                cfg.eventY = newY;
            }

            save();
            return true;
        }

        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        scroll = Math.max(0, scroll - (int) Math.signum(sy));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
