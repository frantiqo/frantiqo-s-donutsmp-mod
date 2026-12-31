
package dh;

import com.google.gson.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;

import java.io.*;
import java.net.Socket;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import javax.net.ssl.SSLSocketFactory;

public class Core implements ClientModInitializer {
    public static class Buy {
        String item;
        int n;
        double each;

        Buy(String i, int n, double e) {
            item = i;
            this.n = n;
            each = e;
        }
    }

    public static class Flip {
        String item, day;
        int n;
        double buy, sell;
    }

    public static class ProfitPoint {
        long time;
        double value;

        ProfitPoint(long time, double value) {
            this.time = time;
            this.value = value;
        }
    }

    public static class BalancePoint {
        long time;
        double value;

        BalancePoint(long time, double value) {
            this.time = time;
            this.value = value;
        }
    }

    public static class Cfg {boolean showFlip = false;
boolean showOrder = false;
        String apiKey = "", ordersKey = "", twitch = "", keyword = "!join", ignore = "";

        double payLimit = 10_000_000;
        double buyLimit = 10_000_000;
        double popupLimit = 1_000_000;

        int auctionSeconds = 30, raffleSeconds = 60;
        String auctionWorth = "", buyMode = "popup";

        int minSales = 3;
        int hudX = 6, hudY = 6;
        int eventX = 6, eventY = 90;
        int profitX = 6, profitY = 150;
        int hudScale = 100, opacity = 90;

        boolean hud = true;
        boolean showBalance = true;
        boolean showCraft = true;
        boolean showEvents = true;
        boolean seeThrough = false;

        boolean profitRunning = true;
        boolean balanceKnown = false;

        String accent = "38BDF8";
        String bg = "050914";
        String text = "F8FAFC";
        String plus = "4ADE80";
        String minus = "FB7185";

        String day = "";
        double startMoney, nowMoney;
        double profit = 0;

        List<Buy> buys = new ArrayList<>();
        List<Flip> flips = new ArrayList<>();
        List<ProfitPoint> profitHistory = new ArrayList<>();
        List<BalancePoint> balanceHistory = new ArrayList<>();
    }

    static final Gson GSON = new Gson();
    static final Path DIR = FabricLoader.getInstance().getConfigDir();
    static final Path FILE = DIR.resolve("donuthelper.json");

    static Cfg cfg = new Cfg();

    static final ScheduledExecutorService pool =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r);
                t.setDaemon(true);
                return t;
            });

    static final Set<String> entrants = ConcurrentHashMap.newKeySet();

    static volatile boolean raffleOpen;
    static volatile long auctionEnd, raffleEnd, lastScan, lastLocal;
    static volatile String auctionItem = "", topBidder = "";
    static volatile double topBid, auctionValue;
    static volatile String popupText = "", player;
    static volatile long popupUntil;
    static volatile Socket twitchSocket;

    static Market market;
    static boolean bypass;
    static net.minecraft.client.gui.screens.Screen nextScreen;

    private MouseButtonEvent pendingClick;
    private AbstractContainerScreen<?> pendingScreen;
    private double pendingPrice;
    private int pendingSlot = -1;
    private long pendingAt;
    private String pendingItem = "";
    private String lastMsg = "";
    private long lastMsgAt;

    @Override
    public void onInitializeClient() {
        boolean ok = true;

        try {
            if (Files.exists(FILE)) {
                cfg = GSON.fromJson(Files.readString(FILE), Cfg.class);
            }
        } catch (Exception e) {
            ok = false;
            System.err.println("donuthelper config: " + e);
        }

        if (cfg == null) cfg = new Cfg();

        if (cfg.buys == null) cfg.buys = new ArrayList<>();
        if (cfg.flips == null) cfg.flips = new ArrayList<>();
        if (cfg.profitHistory == null) cfg.profitHistory = new ArrayList<>();
        if (cfg.balanceHistory == null) cfg.balanceHistory = new ArrayList<>();
        if (cfg.buyMode == null) cfg.buyMode = "popup";
        if (cfg.auctionWorth == null) cfg.auctionWorth = "";

        if (ok) save();

        market = new Market(DIR.resolve("donuthelper-history.json"));

        pool.scheduleWithFixedDelay(market::scan, 5, 30, TimeUnit.SECONDS);
        pool.scheduleWithFixedDelay(this::money, 10, 30, TimeUnit.SECONDS);

        KeyMapping menu = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("Donut menu", InputConstants.Type.KEYBOARD,
                        InputConstants.KEY_O, KeyMapping.Category.MISC));

        KeyMapping hud = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("Donut HUD on/off", InputConstants.Type.KEYBOARD,
                        InputConstants.KEY_H, KeyMapping.Category.MISC));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.player != null) {
                player = mc.player.getName().getString();
            }

            if (raffleOpen && raffleEnd > 0
                    && System.currentTimeMillis() >= raffleEnd) {
                finishRaffle();
            }

            if (nextScreen != null) {
                mc.gui.setScreen(nextScreen);
                nextScreen = null;
            }

            while (menu.consumeClick()) {
                mc.gui.setScreen(new Menu());
            }

            while (hud.consumeClick()) {
                cfg.hud = !cfg.hud;
                save();
            }
        });

        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath("donuthelper", "hud"),
                (g, dt) -> Hud.draw(g)
        );

        ClientSendMessageEvents.ALLOW_COMMAND.register(cmd -> {
            String[] p = cmd.trim().split("\\s+");

            if (bypass || p.length < 3
                    || !p[0].equalsIgnoreCase("pay")) {
                return true;
            }

            double amount = parse(p[2]);

            if (amount < 0 || amount < cfg.payLimit) {
                return true;
            }

            nextScreen = new Confirm(
                    "Send " + fmt(amount) + " to " + p[1] + "?",
                    "PAYMENT PROTECTION",
                    "SEND",
                    () -> {
                        var mc = Minecraft.getInstance();
                        bypass = true;
                        try {
                            mc.player.connection.sendCommand(cmd);
                        } finally {
                            bypass = false;
                        }
                    }
            );

            return false;
        });

        ClientReceiveMessageEvents.GAME.register(
                (msg, overlay) -> chat(msg.getString().replaceAll("§.", ""))
        );

        ClientReceiveMessageEvents.CHAT.register(
                (msg, signed, sender, params, time) -> {
                    if (sender != null) {
                        viewer(sender.name(), msg.getString());
                    }
                }
        );

        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> cs)) return;

            String title = screen.getTitle().getString()
                    .toLowerCase(Locale.ROOT);

            boolean confirm = title.contains("confirm");

            if (!confirm && !title.contains("auction")) return;

            pendingClick = null;

            ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> {
                if (pendingClick != null && pendingScreen == cs
                        && cfg.buyMode.equalsIgnoreCase("double")) {

                    int slotNow = cs.hoveredSlot == null
                            ? -1 : cs.hoveredSlot.index;

                    if (slotNow == pendingSlot
                            && System.currentTimeMillis() - pendingAt <= 2200) {
                        pendingClick = null;
                        pendingSlot = -1;
                        return true;
                    }

                    pendingClick = e;
                    pendingSlot = slotNow;
                    pendingAt = System.currentTimeMillis();

                    popup("Click the same item again to buy");
                    return false;
                }

                if (pendingClick != null && pendingScreen == cs) {
                    int cx = cs.width / 2;
                    int top = 8;

                    boolean yes = e.x() >= cx - 90 && e.x() < cx - 10;
                    boolean no = e.x() >= cx + 10 && e.x() < cx + 90;

                    if (e.y() >= top + 62 && e.y() < top + 82
                            && (yes || no)) {

                        var click = pendingClick;
                        pendingClick = null;

                        if (yes) {
                            if (slotFingerprint(cs, pendingSlot).equals(pendingItem)
                                    && slotPrice(mc, cs, pendingSlot) == pendingPrice) {
                                cs.mouseClicked(click, false);
                            } else {
                                popup("Item changed, purchase cancelled");
                            }
                        }

                        pendingSlot = -1;
                        pendingAt = 0;
                        pendingItem = "";
                    }

                    return false;
                }

                if (isOwnListing(mc, cs)) return true;

                double max = price(mc, cs, confirm);

                if (max < cfg.buyLimit) {
                    pendingSlot = -1;
                    pendingAt = 0;
                    pendingItem = "";
                    return true;
                }

                if (cfg.buyMode.equalsIgnoreCase("double")) {
                    int slotNow = cs.hoveredSlot == null
                            ? -1 : cs.hoveredSlot.index;

                    String fingerprint = slotFingerprint(cs, slotNow);

                    boolean sameItem = pendingSlot == slotNow
                            && pendingAt > 0
                            && System.currentTimeMillis() - pendingAt <= 2200
                            && pendingItem.equals(fingerprint)
                            && pendingPrice == max;

                    if (sameItem) {
                        pendingSlot = -1;
                        pendingAt = 0;
                        pendingItem = "";
                        pendingPrice = 0;
                        return true;
                    }

                    pendingSlot = slotNow;
                    pendingAt = System.currentTimeMillis();
                    pendingItem = fingerprint;
                    pendingPrice = max;

                    popup("Click the same item again to buy");
                    return false;
                }

                pendingClick = e;
                pendingScreen = cs;
                pendingPrice = max;
                pendingSlot = cs.hoveredSlot == null
                        ? -1 : cs.hoveredSlot.index;
                pendingItem = slotFingerprint(cs, pendingSlot);

                return false;
            });

            ScreenKeyboardEvents.allowKeyPress(screen).register((s, e) -> {
                if (e.key() == InputConstants.KEY_ESCAPE) {
                    pendingClick = null;
                    pendingSlot = -1;
                    pendingAt = 0;
                    pendingItem = "";
                    return true;
                }

                return pendingClick == null
                        && price(mc, cs, confirm) < cfg.buyLimit;
            });

            ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
                if (pendingClick == null || pendingScreen != cs) return;

                Confirm.boxAt(
                        g,
                        cs.width / 2,
                        8,
                        "Buy for " + fmt(pendingPrice) + "?",
                        "BUY PROTECTION",
                        "BUY"
                );
            });
        });

        recordProfit();
    }

    static String slotFingerprint(AbstractContainerScreen<?> cs, int index) {
        if (index < 0 || index >= cs.getMenu().slots.size()) return "";

        var stack = cs.getMenu().slots.get(index).getItem();

        if (stack.isEmpty()) return "";

        return net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(stack.getItem()) + "x" + stack.getCount();
    }

    static double slotPrice(Minecraft mc,
                            AbstractContainerScreen<?> cs,
                            int index) {
        if (index < 0 || index >= cs.getMenu().slots.size()) return 0;

        var slot = cs.getMenu().slots.get(index);

        if (slot.container == mc.player.getInventory() || !slot.hasItem()) {
            return 0;
        }

        double max = 0;

        for (Component line : slot.getItem().getTooltipLines(
                Item.TooltipContext.EMPTY, null, TooltipFlag.NORMAL)) {

            Matcher m = Pattern.compile(MONEY).matcher(line.getString());

            while (m.find()) {
                max = Math.max(max, parse(m.group(1)));
            }
        }

        return max;
    }

    static boolean isOwnListing(Minecraft mc,
                                AbstractContainerScreen<?> cs) {
        if (cs.hoveredSlot == null
                || !cs.hoveredSlot.hasItem()
                || mc.player == null) {
            return false;
        }

        String own = mc.player.getName().getString()
                .toLowerCase(Locale.ROOT);

        for (Component line : cs.hoveredSlot.getItem().getTooltipLines(
                Item.TooltipContext.EMPTY, null, TooltipFlag.NORMAL)) {

            String text = line.getString()
                    .replaceAll("§.", "")
                    .toLowerCase(Locale.ROOT)
                    .trim();

            if (text.equals(own)
                    || ((text.contains("seller")
                    || text.contains("listed by")
                    || text.contains("owner")) && text.contains(own))) {
                return true;
            }
        }

        return false;
    }

    static double price(Minecraft mc,
                        AbstractContainerScreen<?> cs,
                        boolean confirm) {
        if (cs.hoveredSlot == null) return 0;

        double max = 0;

        for (var slot : confirm
                ? cs.getMenu().slots
                : List.of(cs.hoveredSlot)) {

            if (slot.container == mc.player.getInventory()
                    || !slot.hasItem()) {
                continue;
            }

            for (Component line : slot.getItem().getTooltipLines(
                    Item.TooltipContext.EMPTY, null, TooltipFlag.NORMAL)) {

                Matcher m = Pattern.compile(MONEY)
                        .matcher(line.getString());

                while (m.find()) {
                    max = Math.max(max, parse(m.group(1)));
                }
            }
        }

        return max;
    }

    static final String MONEY = "\\$ ?([\\d.,]+[KMBTkmbt]?)";

    static Matcher match(String re, String s) {
        Matcher m = Pattern.compile(re.replace("$A", MONEY)).matcher(s);
        return m.find() ? m : null;
    }

    static void move(double delta) {
        if (!Double.isFinite(delta)) return;

        cfg.nowMoney += delta;

        if (cfg.profitRunning) {
            cfg.profit += delta;
            recordProfit();
        }

        lastLocal = System.currentTimeMillis();
        recordBalance();
        save();
    }

    static void balance(double amount) {
        if (!Double.isFinite(amount) || amount < 0) return;

        String today = LocalDate.now().toString();

        if (!cfg.balanceKnown) {
            cfg.nowMoney = amount;
            cfg.startMoney = amount;
            cfg.day = today;
            cfg.balanceKnown = true;
            recordBalance();
            save();
            return;
        }

        if (!today.equals(cfg.day)) {
            cfg.day = today;
            cfg.startMoney = amount;
        }

        double difference = amount - cfg.nowMoney;
        cfg.nowMoney = amount;

        if (cfg.profitRunning && Math.abs(difference) > 0.001) {
            cfg.profit += difference;
            recordProfit();
        }

        recordBalance();
        save();
    }

    static void recordProfit() {
        if (cfg.profitHistory == null) {
            cfg.profitHistory = new ArrayList<>();
        }

        long now = System.currentTimeMillis();

        cfg.profitHistory.add(new ProfitPoint(now, cfg.profit));

        long cutoff = now - 31L * 24 * 60 * 60 * 1000;

        cfg.profitHistory.removeIf(p -> p.time < cutoff);
    }

    static void recordBalance() {
        if (cfg.balanceHistory == null) {
            cfg.balanceHistory = new ArrayList<>();
        }

        long now = System.currentTimeMillis();

        cfg.balanceHistory.add(new BalancePoint(now, cfg.nowMoney));

        long cutoff = now - 31L * 24 * 60 * 60 * 1000;

        cfg.balanceHistory.removeIf(p -> p.time < cutoff);
    }

    static double profitFor(long duration) {
        if (cfg.profitHistory == null || cfg.profitHistory.isEmpty()) {
            return 0;
        }

        long cutoff = System.currentTimeMillis() - duration;
        double previous = cfg.profit;
        boolean found = false;

        for (ProfitPoint p : cfg.profitHistory) {
            if (p.time <= cutoff) {
                previous = p.value;
                found = true;
            } else {
                break;
            }
        }

        return found ? cfg.profit - previous : 0;
    }

    static double balanceFor(long duration) {
        if (cfg.balanceHistory == null || cfg.balanceHistory.isEmpty()) {
            return 0;
        }

        long cutoff = System.currentTimeMillis() - duration;
        double previous = cfg.nowMoney;
        boolean found = false;

        for (BalancePoint p : cfg.balanceHistory) {
            if (p.time <= cutoff) {
                previous = p.value;
                found = true;
            } else {
                break;
            }
        }

        return found ? cfg.nowMoney - previous : 0;
    }

    static void resetProfit() {
        cfg.profit = 0;
        cfg.profitHistory.clear();
        recordProfit();
        save();
    }

    static void editProfit(double value) {
        if (!Double.isFinite(value)) return;

        cfg.profit = value;
        recordProfit();
        save();
    }

    static void stopProfit() {
        cfg.profitRunning = false;
        save();
    }

    static void startProfit() {
        cfg.profitRunning = true;
        recordProfit();
        save();
    }

    void chat(String raw) {
        String s = raw.replaceFirst("^[^A-Za-z0-9_$+.]+", "").trim();

        long now = System.currentTimeMillis();

        if (s.equals(lastMsg) && now - lastMsgAt < 300) return;

        lastMsg = s;
        lastMsgAt = now;

        Matcher m;

        if ((m = match("^You have $A", s)) != null) {
            lastLocal = now;
            balance(parse(m.group(1)));
        } else if ((m = match("^You were paid $A by (\\S+)", s)) != null) {
            incoming(m.group(2), parse(m.group(1)));
        } else if ((m = match("^(\\.?\\w+) paid you $A", s)) != null) {
            incoming(m.group(1), parse(m.group(2)));
        } else if ((m = match("^You paid \\S+ $A", s)) != null) {
            move(-parse(m.group(1)));
        } else if ((m = match("^You bought (\\d+) (.+?) for $A", s)) != null) {
            int n = Math.max(1, Integer.parseInt(m.group(1)));
            double total = parse(m.group(3));

            cfg.buys.add(new Buy(m.group(2), n, total / n));
            move(-total);
            save();
        } else if ((m = match("^\\.?\\w+ bought your (?:(\\d+)x? )?(.+?) for $A", s)) != null) {
            double total = parse(m.group(3));

            move(total);

            sold(m.group(2),
                    m.group(1) == null ? 1 : Integer.parseInt(m.group(1)),
                    total);
        } else if ((m = match("^\\+?$A$", s)) != null) {
            move(parse(m.group(1)));
        }

        viewer(null, s);
    }

    static void incoming(String who, double value) {
        move(value);

        if (System.currentTimeMillis() < auctionEnd && value > topBid) {
            topBid = value;
            topBidder = who;
            popup("Auction payment: " + who + " - " + fmt(value));
        }
    }

    static String norm(String item) {
        return item.toLowerCase(Locale.ROOT).replaceAll("s$", "");
    }

    static void sold(String item, int sold, double total) {
        int left = sold;
        double cost = 0;

        for (Iterator<Buy> it = cfg.buys.iterator();
             it.hasNext() && left > 0;) {

            Buy b = it.next();

            if (!norm(b.item).equals(norm(item))) continue;

            int take = Math.min(left, b.n);

            cost += take * b.each;
            b.n -= take;
            left -= take;

            if (b.n == 0) it.remove();
        }

        if (left < sold) {
            Flip f = new Flip();
            f.item = item;
            f.n = sold - left;
            f.buy = cost;
            f.sell = total / sold * f.n;
            f.day = LocalDate.now().toString();

            cfg.flips.add(0, f);
        }

        save();
    }

    static synchronized void finishRaffle() {
        if (!raffleOpen) return;

        raffleOpen = false;
        raffleEnd = 0;

        var entries = new ArrayList<>(entrants);

        if (entries.isEmpty()) {
            Menu.winner = "";
            popup("Giveaway ended - no entries");
        } else {
            Collections.shuffle(entries, new java.security.SecureRandom());
            Menu.winner = entries.get(0);
            popup("Giveaway winner: " + Menu.winner);
        }

        save();
    }

    static synchronized void viewer(String name, String text) {
        if (name == null) {
            Matcher m = Pattern.compile(
                    "(\\.?\\w{3,16})\\s*[:>»]\\s*(!.+)$"
            ).matcher(text);

            if (!m.find()) return;

            name = m.group(1);
            text = m.group(2);
        }

        text = text.trim();

        if (raffleOpen
                && (raffleEnd <= 0 || System.currentTimeMillis() < raffleEnd)
                && text.equalsIgnoreCase(cfg.keyword)) {

            String entrant = name;

            boolean exists = entrants.stream()
                    .anyMatch(n -> n.equalsIgnoreCase(entrant));

            if (!exists) entrants.add(entrant);
        }
    }

    static void popup(String s) {
        popupText = s;
        popupUntil = System.currentTimeMillis() + 5000;
    }

    static synchronized void save() {
        try {
            Files.writeString(FILE, GSON.toJson(cfg));
        } catch (Exception e) {
            System.err.println("donuthelper save: " + e);
        }
    }

    static double parse(String s) {
        try {
            s = s.trim().toLowerCase(Locale.ROOT)
                    .replace("$", "")
                    .replace(" ", "");

            if (s.isEmpty()) return -1;

            char suffix = s.charAt(s.length() - 1);
            int power = "kmbt".indexOf(suffix);

            if (power >= 0) {
                s = s.substring(0, s.length() - 1);
            }

            if (s.contains(",") && !s.contains(".")) {
                s = s.replace(',', '.');
            } else {
                s = s.replace(",", "");
            }

            double value = Double.parseDouble(s)
                    * Math.pow(1000, power + 1);

            return Double.isFinite(value) && value >= 0
                    ? value : -1;
        } catch (Exception e) {
            return -1;
        }
    }

    static String fmt(double v) {
        if (!Double.isFinite(v)) return "$0";

        double a = Math.abs(v);
        String sign = v < 0 ? "-" : "";

        if (a >= 1_000_000_000_000d) {
            return sign + "$" + String.format(Locale.US, "%.2ft", a / 1e12);
        }

        if (a >= 1_000_000_000d) {
            return sign + "$" + String.format(Locale.US, "%.2fb", a / 1e9);
        }

        if (a >= 1_000_000d) {
            return sign + "$" + String.format(Locale.US, "%.2fm", a / 1e6);
        }

        if (a >= 1_000d) {
            return sign + "$" + String.format(Locale.US, "%.1fk", a / 1e3);
        }

        return sign + "$" + String.format(Locale.US, "%.1f", a);
    }

    static JsonObject get(String url, String key) {
        try {
            var req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + key)
                    .build();

            var res = HttpClient.newHttpClient()
                    .send(req, HttpResponse.BodyHandlers.ofString());

            if (res.statusCode() != 200) {
                throw new IOException("API " + res.statusCode());
            }

            return JsonParser.parseString(res.body()).getAsJsonObject();
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage());
        }
    }

    void money() {
        try {
            if (player == null || cfg.apiKey.isBlank()) return;

            double amount = get(
                    "https://api.donutsmp.net/v1/stats/" + player,
                    cfg.apiKey
            ).getAsJsonObject("result")
                    .get("money").getAsDouble();

            if (System.currentTimeMillis() - lastLocal > 90_000
                    || !cfg.balanceKnown) {
                balance(amount);
            }
        } catch (Exception e) {
            System.err.println("donuthelper stats: " + e.getMessage());
        }
    }

    static void twitch() {
        String channel = cfg.twitch.trim().toLowerCase(Locale.ROOT);

        if (channel.isEmpty()
                || (twitchSocket != null && !twitchSocket.isClosed())) {
            return;
        }

        Thread t = new Thread(() -> {
            try (Socket s = SSLSocketFactory.getDefault()
                    .createSocket("irc.chat.twitch.tv", 6697)) {

                twitchSocket = s;

                var out = new PrintStream(
                        s.getOutputStream(), true, StandardCharsets.UTF_8
                );

                var in = new BufferedReader(
                        new InputStreamReader(
                                s.getInputStream(), StandardCharsets.UTF_8
                        )
                );

                out.print("NICK justinfan12345\r\nJOIN #" + channel + "\r\n");
                out.flush();

                for (String line; (line = in.readLine()) != null;) {
                    if (line.startsWith("PING")) {
                        out.print("PONG :tmi.twitch.tv\r\n");
                        out.flush();
                    }

                    Matcher m = Pattern.compile(
                            "^:(\\w+)!\\S+ PRIVMSG #\\S+ :(.*)$"
                    ).matcher(line);

                    if (m.find()) {
                        viewer(m.group(1), m.group(2));
                    }
                }
            } catch (Exception e) {
                popup("Twitch: " + e.getMessage());
            }
        });

        t.setDaemon(true);
        t.start();
    }
}
