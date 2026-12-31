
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
    static final String[] TABS = {
            "Craft",
            "Smelt",
            "Crafter",
            "My orders",
            "Giveaway",
            "Auction",
            "HUD",
            "Settings",
            "Buy protect",
            "Pay protect",
            "Profit",
            "Balance history",
            "Keybinds"
    };

    static final String[] TIMES = {"1h", "1d", "3d", "1w", "1m"};

    static final long[] MS = {
            3_600_000L,
            86_400_000L,
            259_200_000L,
            604_800_000L,
            2_592_000_000L
    };

    static final int W = 440;
    static final int H = 250;

    static int tab;
    static int time = 1;

    static String winner = "";
    static String search = "";
    static String picked = "";
    static String qty = "64";
    static String each = "";

    static Map<String, ItemStack> icons;

    private record Zone(int x, int y, int w, int h, Runnable run) {}

    private final List<Zone> zones = new ArrayList<>();

    private volatile List<String[]> rows = List.of();
    private volatile String status = "";

    private int scroll;
    private int left;
    private int top;

    private final long opened = System.currentTimeMillis();

    // 0 = nic, 1 = hlavní HUD, 2 = event panel, 3 = profit panel
    private int dragTarget;
    private int dragOffsetX;
    private int dragOffsetY;

    Menu() {
        super(Component.literal("frantiqo's DonutSMP Mod"));
    }

    @Override
    public void extractBackground(
            GuiGraphicsExtractor g,
            int mx,
            int my,
            float delta
    ) {
        if (!cfg.seeThrough) {
            g.fill(0, 0, width, height, 0xA0050814);
        }
    }

    static Map<String, ItemStack> icons() {
        if (icons == null) {
            icons = new TreeMap<>();

            for (var item : BuiltInRegistries.ITEM) {
                if (item != Items.AIR) {
                    icons.put(
                            BuiltInRegistries.ITEM.getKey(item).getPath(),
                            new ItemStack(item)
                    );
                }
            }
        }

        return icons;
    }

    static String name(String id) {
        var stack = icons().get(id);
        return stack == null ? id : stack.getHoverName().getString();
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;

        dragTarget = 0;

        int x = left + 96;

        if (tab < 3) {
            box(
                    x + 180,
                    top + 8,
                    150,
                    "Search...",
                    search,
                    v -> {
                        search = v;
                        scroll = 0;
                    }
            );
        }

        if (tab == 3) {
            box(x, top + 30, 130, "Find item...", search, v -> {
                search = v;
                scroll = 0;
            });

            box(x + 140, top + 30, 50, "Count", qty, v -> qty = v);
            box(x + 200, top + 30, 70, "Price each", each, v -> each = v);
        }

        if (tab == 4) {
            row(0, "Twitch channel", cfg.twitch, v -> cfg.twitch = v);

            row(1, "Join word", cfg.keyword, v -> {
                if (!v.isBlank()) cfg.keyword = v;
            });

            box(
                    x + 230,
                    top + 8,
                    100,
                    "Duration sec",
                    "" + cfg.raffleSeconds,
                    v -> cfg.raffleSeconds = Math.max(
                            10,
                            Math.min(3600, (int) num(v, cfg.raffleSeconds))
                    )
            );
        }

        if (tab == 5) {
            box(x, top + 30, 150, "Find item...", search, v -> {
                search = v;
                scroll = 0;
            });

            box(
                    x + 160,
                    top + 30,
                    58,
                    "Seconds",
                    "" + cfg.auctionSeconds,
                    v -> cfg.auctionSeconds = Math.max(
                            5,
                            Math.min(600, (int) num(v, cfg.auctionSeconds))
                    )
            );

            box(
                    x + 225,
                    top + 30,
                    105,
                    "Manual worth",
                    cfg.auctionWorth,
                    v -> cfg.auctionWorth = v
            );
        }

        if (tab == 6) {
            row(0, "Accent (hex)", cfg.accent, v -> cfg.accent = v);
            row(1, "Background", cfg.bg, v -> cfg.bg = v);
            row(2, "Text", cfg.text, v -> cfg.text = v);
            row(3, "Profit color", cfg.plus, v -> cfg.plus = v);
            row(4, "Loss color", cfg.minus, v -> cfg.minus = v);

            row(
                    5,
                    "Opacity %",
                    "" + cfg.opacity,
                    v -> cfg.opacity = (int) num(v, cfg.opacity)
            );

            row(
                    6,
                    "HUD size %",
                    "" + cfg.hudScale,
                    v -> cfg.hudScale = (int) num(v, cfg.hudScale)
            );
        }

        if (tab == 7) {
            row(
                    0,
                    "Outgoing /pay limit",
                    fmt(cfg.payLimit),
                    v -> cfg.payLimit = num(v, cfg.payLimit)
            );

            row(
                    1,
                    "Min. sales",
                    "" + cfg.minSales,
                    v -> cfg.minSales = Math.max(1, (int) num(v, cfg.minSales))
            );

            row(2, "Ignored items", cfg.ignore, v -> cfg.ignore = v);

            row(3, "API key (paste)", "", v -> {
                if (!v.isBlank()) cfg.apiKey = v.trim();
            });

            row(4, "Orders key (paste)", "", v -> {
                if (!v.isBlank()) cfg.ordersKey = v.trim();
            });
        }

        if (tab == 8) {
            row(
                    0,
                    "Warn from price",
                    fmt(cfg.buyLimit),
                    v -> cfg.buyLimit = num(v, cfg.buyLimit)
            );
        }

        if (tab == 9) {
            row(
                    0,
                    "Payment limit",
                    fmt(cfg.payLimit),
                    v -> cfg.payLimit = num(v, cfg.payLimit)
            );
        }

        if (tab == 10) {
            row(
                    0,
                    "Edit profit",
                    fmt(cfg.profit),
                    v -> {
                        double value = parse(v);
                        if (value >= 0) editProfit(value);
                        else if (v.trim().startsWith("-")) {
                            double negative = parse(v.trim().substring(1));
                            if (negative >= 0) editProfit(-negative);
                        }
                    }
            );
        }

        load();
    }

    private static double num(String s, double old) {
        double value = parse(s);
        return value < 0 ? old : value;
    }

    private void box(
            int x,
            int y,
            int w,
            String hint,
            String value,
            Consumer<String> set
    ) {
        EditBox b = new EditBox(
                font,
                x,
                y,
                w,
                16,
                Component.literal(hint)
        );

        b.setMaxLength(200);
        b.setHint(Component.literal(hint));
        b.setValue(value);

        b.setResponder(v -> {
            set.accept(v);
            save();
        });

        addRenderableWidget(b);
    }

    private void row(
            int i,
            String label,
            String value,
            Consumer<String> set
    ) {
        box(
                left + 190,
                top + 30 + i * 22,
                130,
                label,
                value,
                set
        );
    }

    private void load() {
        rows = List.of();
        status = "";

        int currentTab = tab;
        long window = MS[Math.max(0, Math.min(time, MS.length - 1))];

        if (currentTab >= 3) return;

        status = "Calculating...";

        pool.execute(() -> {
            try {
                rows = market.rank(
                        currentTab == 1 ? "smelt" : "craft",
                        window,
                        currentTab == 2
                );

                status = rows.isEmpty()
                        ? (cfg.apiKey.isBlank()
                        ? "Add your API key in Settings"
                        : "Not enough data yet")
                        : "";

            } catch (Exception e) {
                status = "Error: " + e.getMessage();
            }
        });
    }

    private void button(
            GuiGraphicsExtractor g,
            int x,
            int y,
            int w,
            String label,
            boolean on,
            int mx,
            int my,
            Runnable run
    ) {
        boolean hover = mx >= x
                && mx < x + w
                && my >= y
                && my < y + 16;

        g.fill(
                x,
                y,
                x + w,
                y + 16,
                on
                        ? color(cfg.accent, 185)
                        : hover ? 0xD0334A7D : 0xC0172A4D
        );

        if (on || hover) {
            g.fill(x, y, x + 2, y + 16, accent());
        }

        g.text(
                font,
                label,
                x + 7,
                y + 4,
                on ? 0xFFFFFFFF : text()
        );

        zones.add(new Zone(x, y, w, 16, run));
    }

    private void open(int t) {
        tab = t;
        scroll = 0;
        search = "";
        rebuildWidgets();
    }

    @Override
    public void extractRenderState(
            GuiGraphicsExtractor g,
            int mx,
            int my,
            float delta
    ) {
        zones.clear();

        float animation = Math.min(
                1f,
                (System.currentTimeMillis() - opened) / 180f
        );

        int slide = (int) (
                (1 - animation) * (1 - animation) * 24
        );

        panel(g, left, top + slide, W, H);

        g.fill(
                left + 2,
                top + slide,
                left + 88,
                top + slide + H,
                0x50050814
        );

        g.text(
                font,
                "frantiqo's DonutSMP",
                left + 9,
                top + 9 + slide,
                accent()
        );

        for (int i = 0; i < TABS.length; i++) {
            int index = i;

            button(
                    g,
                    left + 6,
                    top + 24 + i * 17,
                    78,
                    TABS[i],
                    tab == i,
                    mx,
                    my,
                    () -> open(index)
            );
        }

        int x = left + 96;

        if (tab < 3) {
            for (int i = 0; i < TIMES.length; i++) {
                int index = i;

                button(
                        g,
                        x + i * 42,
                        top + 8,
                        38,
                        TIMES[i],
                        time == i,
                        mx,
                        my,
                        () -> {
                            time = index;
                            load();
                        }
                );
            }

            long age = lastScan == 0
                    ? -1
                    : (System.currentTimeMillis() - lastScan) / 1000;

            button(
                    g,
                    x,
                    top + 30,
                    80,
                    "Refresh now",
                    false,
                    mx,
                    my,
                    () -> {
                        pool.execute(market::scan);
                        load();
                    }
            );

            g.text(
                    font,
                    status.isEmpty()
                            ? "Updated " + (age < 0 ? "never" : age + "s ago")
                            : status,
                    x + 90,
                    top + 34,
                    0xFF94A3B8
            );

            list(
                    g,
                    rows.stream()
                            .filter(r -> r[0].toLowerCase(Locale.ROOT)
                                    .contains(search.toLowerCase(Locale.ROOT)
                                            .replace(' ', '_')))
                            .toList(),
                    52,
                    mx,
                    my,
                    null
            );

        } else if (tab == 3) {
            button(
                    g,
                    x + 280,
                    top + 30,
                    56,
                    "Add",
                    false,
                    mx,
                    my,
                    () -> {
                        double count = parse(qty);
                        double price = parse(each);

                        if (picked.isEmpty() || count < 1 || price <= 0) {
                            popup("Pick an item, count and price");
                            return;
                        }

                        cfg.buys.add(
                                new Buy(name(picked), (int) count, price)
                        );

                        save();
                    }
            );

            g.text(
                    font,
                    picked.isEmpty()
                            ? "Pick an item:"
                            : "Selected: " + name(picked),
                    x,
                    top + 52,
                    text()
            );

            pick(g, 64, 3, mx, my);

            g.text(font, "Open (click to delete)", x, top + 118, accent());

            var open = List.copyOf(cfg.buys);

            list(
                    g,
                    open.stream()
                            .map(b -> new String[]{
                                    b.n + "x " + b.item,
                                    fmt(b.each) + " each",
                                    fmt(b.each * b.n)
                            })
                            .toList(),
                    130,
                    mx,
                    my,
                    i -> {
                        cfg.buys.remove(open.get(i));
                        save();
                    }
            );

        } else if (tab == 4) {
            g.text(font, "Twitch channel", x, top + 34, text());
            g.text(font, "Join word", x, top + 56, text());

            button(
                    g,
                    x,
                    top + 80,
                    100,
                    raffleOpen ? "Close" : "Open free",
                    raffleOpen,
                    mx,
                    my,
                    () -> {
                        raffleOpen = !raffleOpen;

                        if (raffleOpen) {
                            entrants.clear();
                            winner = "";

                            raffleEnd = System.currentTimeMillis()
                                    + cfg.raffleSeconds * 1000L;

                            twitch();
                        } else {
                            raffleEnd = 0;
                        }

                        save();
                    }
            );

            button(
                    g,
                    x + 110,
                    top + 80,
                    80,
                    "Draw winner",
                    false,
                    mx,
                    my,
                    Core::finishRaffle
            );

            button(
                    g,
                    x + 200,
                    top + 80,
                    50,
                    "Clear",
                    false,
                    mx,
                    my,
                    () -> {
                        entrants.clear();
                        winner = "";
                        raffleOpen = false;
                        raffleEnd = 0;
                        save();
                    }
            );

            String remaining = raffleOpen
                    ? "   " + Math.max(
                    0,
                    (raffleEnd - System.currentTimeMillis() + 999) / 1000
            ) + "s left"
                    : "";

            g.text(
                    font,
                    "Entries: " + entrants.size()
                            + remaining
                            + "   Winner: "
                            + (winner.isEmpty() ? "—" : winner),
                    x,
                    top + 104,
                    text()
            );

            list(
                    g,
                    entrants.stream()
                            .map(n -> new String[]{n, "", ""})
                            .toList(),
                    118,
                    mx,
                    my,
                    null
            );

        } else if (tab == 5) {
            g.text(
                    font,
                    picked.isEmpty()
                            ? "Pick an item:"
                            : name(picked),
                    x + 160,
                    top + 34,
                    text()
            );

            pick(g, 52, 9, mx, my);

            button(
                    g,
                    x,
                    top + 220,
                    150,
                    "Start " + cfg.auctionSeconds + "s auction",
                    false,
                    mx,
                    my,
                    () -> {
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
                            Double value = market.price(picked, MS[1]);
                            auctionValue = value == null ? 0 : value;
                        }

                        auctionEnd = System.currentTimeMillis()
                                + cfg.auctionSeconds * 1000L;

                        twitch();
                    }
            );

        } else if (tab == 6) {
            String[] labels = {
                    "Accent (hex)",
                    "Background",
                    "Text",
                    "Profit color",
                    "Loss color",
                    "Opacity %",
                    "HUD size %"
            };

            for (int i = 0; i < labels.length; i++) {
                g.text(
                        font,
                        labels[i],
                        x,
                        top + 34 + i * 22,
                        text()
                );
            }

            toggle(
                    g, 0, "Balance", cfg.showBalance,
                    mx, my, () -> cfg.showBalance = !cfg.showBalance
            );

            toggle(
                    g, 1, "Best craft", cfg.showCraft,
                    mx, my, () -> cfg.showCraft = !cfg.showCraft
            );

            toggle(
                    g, 2, "Events", cfg.showEvents,
                    mx, my, () -> cfg.showEvents = !cfg.showEvents
            );

            toggle(
                    g, 3, "HUD", cfg.hud,
                    mx, my, () -> cfg.hud = !cfg.hud
            );

            toggle(
                    g, 4, "See-through", cfg.seeThrough,
                    mx, my,
                    () -> {
                        cfg.seeThrough = !cfg.seeThrough;
                        cfg.opacity = cfg.seeThrough ? 60 : 90;
                        rebuildWidgets();
                    }
            );

            g.text(
                    font,
                    "Drag main HUD: left click",
                    x,
                    top + 190,
                    0xFF94A3B8
            );

            g.text(
                    font,
                    "Drag events: right click",
                    x,
                    top + 205,
                    0xFF94A3B8
            );

            g.text(
                    font,
                    "Drag profit: middle click",
                    x,
                    top + 220,
                    0xFF94A3B8
            );

            Hud.draw(g);

        } else if (tab == 7) {
            String[] labels = {
                    "Outgoing /pay limit",
                    "Min. sales",
                    "Ignored items",
                    "API key",
                    "Orders key"
            };

            for (int i = 0; i < labels.length; i++) {
                g.text(
                        font,
                        labels[i],
                        x,
                        top + 34 + i * 22,
                        text()
                );
            }

            g.text(
                    font,
                    "API key: " + (cfg.apiKey.isBlank() ? "missing" : "saved")
                            + ", orders key: "
                            + (cfg.ordersKey.isBlank() ? "missing" : "saved"),
                    x,
                    top + 166,
                    0xFFCBD5E1
            );

            button(
                    g,
                    x,
                    top + 190,
                    110,
                    "Reset today",
                    false,
                    mx,
                    my,
                    () -> {
                        cfg.startMoney = cfg.nowMoney;
                        save();
                    }
            );

        } else if (tab == 8) {
            g.text(font, "Buy Protection", x, top + 12, accent());

            g.text(
                    font,
                    "Warn before buying items at or above this price.",
                    x,
                    top + 68,
                    text()
            );

            g.text(font, "Confirmation method:", x, top + 100, text());

            button(
                    g,
                    x,
                    top + 122,
                    145,
                    cfg.buyMode.equalsIgnoreCase("double")
                            ? "Double click: ON"
                            : "Double click: OFF",
                    cfg.buyMode.equalsIgnoreCase("double"),
                    mx,
                    my,
                    () -> {
                        cfg.buyMode = cfg.buyMode.equalsIgnoreCase("double")
                                ? "popup" : "double";
                        save();
                    }
            );

            button(
                    g,
                    x + 155,
                    top + 122,
                    145,
                    cfg.buyMode.equalsIgnoreCase("popup")
                            ? "Popup: ON"
                            : "Popup: OFF",
                    cfg.buyMode.equalsIgnoreCase("popup"),
                    mx,
                    my,
                    () -> {
                        cfg.buyMode = "popup";
                        save();
                    }
            );

            g.text(
                    font,
                    "Double click requires the same item twice.",
                    x,
                    top + 154,
                    0xFFCBD5E1
            );

            g.text(
                    font,
                    "Popup mode shows a confirmation above AH items.",
                    x,
                    top + 172,
                    0xFFCBD5E1
            );

        } else if (tab == 9) {
            g.text(font, "Payment Protection", x, top + 12, accent());

            g.text(
                    font,
                    "Confirm outgoing /pay commands at this limit.",
                    x,
                    top + 68,
                    text()
            );

            g.text(
                    font,
                    "Payments below the limit are sent normally.",
                    x,
                    top + 88,
                    0xFFCBD5E1
            );

            g.text(
                    font,
                    "Use values such as 250k, 1.5m or 2b.",
                    x,
                    top + 108,
                    0xFFCBD5E1
            );

        } else if (tab == 10) {
            g.text(font, "Profit tracker", x, top + 12, accent());

            g.text(
                    font,
                    "Current profit: " + signed(cfg.profit),
                    x,
                    top + 54,
                    sign(cfg.profit)
            );

            g.text(
                    font,
                    "Tracking: " + (cfg.profitRunning ? "ON" : "PAUSED"),
                    x,
                    top + 74,
                    text()
            );

            button(
                    g,
                    x,
                    top + 100,
                    90,
                    "Reset",
                    false,
                    mx,
                    my,
                    Core::resetProfit
            );

            button(
                    g,
                    x + 100,
                    top + 100,
                    100,
                    cfg.profitRunning ? "Stop" : "Start",
                    cfg.profitRunning,
                    mx,
                    my,
                    () -> {
                        if (cfg.profitRunning) {
                            stopProfit();
                        } else {
                            startProfit();
                        }
                    }
            );

            g.text(font, "Profit history", x, top + 132, accent());

            for (int i = 0; i < TIMES.length; i++) {
                int index = i;

                button(
                        g,
                        x + i * 48,
                        top + 150,
                        44,
                        TIMES[i],
                        time == i,
                        mx,
                        my,
                        () -> time = index
                );
            }

            double result = profitFor(MS[time]);

            g.text(
                    font,
                    TIMES[time] + ": " + signed(result),
                    x,
                    top + 178,
                    sign(result)
            );

            g.text(
                    font,
                    "Edit profit in the field above.",
                    x,
                    top + 204,
                    0xFFCBD5E1
            );

        } else if (tab == 11) {
            g.text(font, "Balance history", x, top + 12, accent());

            for (int i = 0; i < TIMES.length; i++) {
                int index = i;

                button(
                        g,
                        x + i * 48,
                        top + 36,
                        44,
                        TIMES[i],
                        time == i,
                        mx,
                        my,
                        () -> time = index
                );
            }

            double change = balanceFor(MS[time]);

            g.text(
                    font,
                    "Balance now: " + fmt(cfg.nowMoney),
                    x,
                    top + 72,
                    text()
            );

            g.text(
                    font,
                    TIMES[time] + " change: " + signed(change),
                    x,
                    top + 94,
                    sign(change)
            );

            g.text(
                    font,
                    "Daily change: " + signed(cfg.nowMoney - cfg.startMoney),
                    x,
                    top + 116,
                    sign(cfg.nowMoney - cfg.startMoney)
            );

            g.text(
                    font,
                    "Use /bal to synchronize your balance.",
                    x,
                    top + 148,
                    0xFFCBD5E1
            );

            g.text(
                    font,
                    "History is kept for up to 31 days.",
                    x,
                    top + 168,
                    0xFFCBD5E1
            );

        } else if (tab == 12) {
            g.text(font, "Keybinds", x, top + 12, accent());

            g.text(
                    font,
                    "Open menu: O",
                    x,
                    top + 58,
                    text()
            );

            g.text(
                    font,
                    "Toggle HUD: H",
                    x,
                    top + 82,
                    text()
            );

            g.text(
                    font,
                    "You can change both keys in Minecraft Controls.",
                    x,
                    top + 120,
                    0xFFCBD5E1
            );

            g.text(
                    font,
                    "Options > Controls > Key Binds",
                    x,
                    top + 140,
                    0xFFCBD5E1
            );
        }

        super.extractRenderState(g, mx, my, delta);
    }

    private void toggle(
            GuiGraphicsExtractor g,
            int i,
            String label,
            boolean on,
            int mx,
            int my,
            Runnable run
    ) {
        button(
                g,
                left + 340,
                top + 30 + i * 22,
                90,
                label,
                on,
                mx,
                my,
                () -> {
                    run.run();
                    save();
                }
        );
    }

    private void pick(
            GuiGraphicsExtractor g,
            int from,
            int lines,
            int mx,
            int my
    ) {
        String query = search.toLowerCase(Locale.ROOT)
                .replace(' ', '_');

        var ids = icons().keySet()
                .stream()
                .filter(id -> id.contains(query))
                .toList();

        int cols = 18;

        int start = tab == 5
                ? Math.min(scroll, Math.max(0, (ids.size() - 1) / cols)) * cols
                : 0;

        for (int i = 0; i < cols * lines && start + i < ids.size(); i++) {
            String id = ids.get(start + i);

            int x = left + 96 + (i % cols) * 18;
            int y = top + from + (i / cols) * 18;

            boolean hover = mx >= x
                    && mx < x + 18
                    && my >= y
                    && my < y + 18;

            if (id.equals(picked) || hover) {
                g.fill(
                        x,
                        y,
                        x + 18,
                        y + 18,
                        color(cfg.accent, 90)
                );
            }

            g.item(icons().get(id), x + 1, y + 1);

            if (hover) {
                g.text(
                        font,
                        name(id),
                        left + 230,
                        top + 222,
                        accent()
                );
            }

            zones.add(new Zone(x, y, 18, 18, () -> picked = id));
        }
    }

    private void list(
            GuiGraphicsExtractor g,
            List<String[]> data,
            int from,
            int mx,
            int my,
            Consumer<Integer> click
    ) {
        int y = top + from;
        int x = left + 96;

        int start = Math.min(scroll, Math.max(0, data.size() - 1));

        for (int i = start;
             i < data.size() && y + 18 <= top + H - 4;
             i++, y += 19) {

            String[] row = data.get(i);

            boolean hover = mx >= x
                    && mx < x + 338
                    && my >= y
                    && my < y + 18;

            g.fill(
                    x,
                    y,
                    x + 338,
                    y + 18,
                    hover ? 0xD0334A7D : 0xB8172A4D
            );

            var icon = icons().get(row[0].split(" ")[0]);

            if (icon != null) {
                g.item(icon, x + 2, y + 1);
            }

            g.text(font, row[0], x + 22, y + 5, text());
            g.text(font, row[1], x + 185, y + 5, accent());

            g.text(
                    font,
                    row[2],
                    x + 278,
                    y + 5,
                    row[2].startsWith("-")
                            ? color(cfg.minus, 255)
                            : color(cfg.plus, 255)
            );

            if (click != null) {
                int index = i;
                zones.add(
                        new Zone(
                                x,
                                y,
                                338,
                                18,
                                () -> click.accept(index)
                        )
                );
            }
        }
    }

    @Override
    public boolean mouseClicked(
            MouseButtonEvent e,
            boolean doubleClick
    ) {
        if (tab == 6) {
            if (e.button() == 0 && cfg.hud
                    && Hud.contains(Hud.mainBounds(), e.x(), e.y())) {

                dragTarget = 1;
                dragOffsetX = (int) e.x() - cfg.hudX;
                dragOffsetY = (int) e.y() - cfg.hudY;
                return true;
            }

            if (e.button() == 1 && cfg.showEvents
                    && Hud.contains(Hud.eventBounds(), e.x(), e.y())) {

                dragTarget = 2;
                dragOffsetX = (int) e.x() - cfg.eventX;
                dragOffsetY = (int) e.y() - cfg.eventY;
                return true;
            }

            if (e.button() == 2 && cfg.hud
                    && Hud.contains(Hud.profitBounds(), e.x(), e.y())) {

                dragTarget = 3;
                dragOffsetX = (int) e.x() - cfg.profitX;
                dragOffsetY = (int) e.y() - cfg.profitY;
                return true;
            }
        }

        for (Zone z : List.copyOf(zones)) {
            if (e.x() >= z.x()
                    && e.x() < z.x() + z.w()
                    && e.y() >= z.y()
                    && e.y() < z.y() + z.h()) {

                z.run().run();
                return true;
            }
        }

        return super.mouseClicked(e, doubleClick);
    }

    @Override
    public boolean mouseDragged(
            MouseButtonEvent e,
            double dx,
            double dy
    ) {
        if (tab == 6 && dragTarget != 0) {
            int newX = (int) e.x() - dragOffsetX;
            int newY = (int) e.y() - dragOffsetY;

            if (dragTarget == 1) {
                cfg.hudX = newX;
                cfg.hudY = newY;
            } else if (dragTarget == 2) {
                cfg.eventX = newX;
                cfg.eventY = newY;
            } else if (dragTarget == 3) {
                cfg.profitX = newX;
                cfg.profitY = newY;
            }

            save();
            return true;
        }

        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        dragTarget = 0;
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(
            double x,
            double y,
            double sx,
            double sy
    ) {
        scroll = Math.max(0, scroll - (int) Math.signum(sy));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
