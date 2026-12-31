package dh;

import com.google.gson.*;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/** Prodeje z AH, recepty z herního jaru, výpočet zisků. Vše běží na Core.pool. */
class Market {
    record Sale(long t, double p, int n) {}
    record Recipe(String type, String out, int count, List<List<String>> in) {}
    static final long HOUR = 3_600_000L;
    Map<String, List<Sale>> data = new HashMap<>();
    final Path file;
    List<Recipe> recipes;
    volatile String topCraft = "...", topFlip = "...";

    Market(Path file) {
        this.file = file;
        try {
            if (Files.exists(file)) data = Core.GSON.fromJson(Files.readString(file), new TypeToken<Map<String, List<Sale>>>(){}.getType());
        } catch (Exception e) { System.err.println("donuthelper history: " + e); }
    }

    void scan() {
        if (Core.cfg.apiKey.isBlank()) return;
        Core.lastScan = System.currentTimeMillis();
        try {
            long now = System.currentTimeMillis();
            for (int page = 1; page <= 10; page++) {
                int fresh = 0;
                for (JsonElement el : Core.get("https://api.donutsmp.net/v1/auction/transactions/" + page, Core.cfg.apiKey).getAsJsonArray("result")) {
                    JsonObject o = el.getAsJsonObject(), item = o.getAsJsonObject("item");
                    if (item.toString().contains("\"levels\":{\"")) continue;
                    String id = item.get("id").getAsString().replace("minecraft:", "");
                    int n = Math.max(1, item.get("count").getAsInt());
                    Sale s = new Sale(o.get("unixMillisDateSold").getAsLong(), o.get("price").getAsDouble() / n, n);
                    var list = data.computeIfAbsent(id, k -> new ArrayList<>());
                    if (!list.contains(s)) { list.add(s); fresh++; }
                }
                if (fresh == 0) break;
            }
            // starší než 31 dní smazat, na položku nejvýš 3000 prodejů
            data.values().forEach(l -> {
                l.removeIf(s -> s.t() < now - 31 * 24 * HOUR);
                if (l.size() > 3000) { l.sort(Comparator.comparingLong(Sale::t)); l.subList(0, l.size() - 3000).clear(); }
            });
            Files.writeString(file, Core.GSON.toJson(data));
            var top = rank("craft", 24 * HOUR, false);
            topCraft = top.isEmpty() ? "no data yet" : top.get(0)[0];
        } catch (Exception e) { System.err.println("donuthelper scan: " + e.getMessage()); }
    }

    Double price(String id, long window) {
        long from = System.currentTimeMillis() - window;
        double[] p = data.getOrDefault(id, List.of()).stream().filter(s -> s.t() >= from).mapToDouble(Sale::p).sorted().toArray();
        return p.length < (window <= 60_000 ? 2 : Core.cfg.minSales) ? null : p[p.length / 2];
    }

    double perHour(String id, long window) {
        long from = System.currentTimeMillis() - window;
        var l = data.getOrDefault(id, List.of()).stream().filter(s -> s.t() >= from).toList();
        if (l.isEmpty()) return 0;
        long oldest = l.stream().mapToLong(Sale::t).min().getAsLong();
        return l.stream().mapToInt(Sale::n).sum() / Math.max(0.25, (System.currentTimeMillis() - oldest) / (double) HOUR);
    }

    boolean ignored(String id) { return Arrays.asList(Core.cfg.ignore.split("[ ,]+")).contains(id); }

    /** řádky: {název, zisk/ks, prodeje} */
    List<String[]> rank(String type, long window, boolean bySpeed) {
        if (recipes == null) recipes = load();
        Map<String, Double> cost = new HashMap<>();
        for (String id : data.keySet()) { Double p = price(id, window); if (p != null) cost.put(id, p); }
        for (int pass = 0; pass < 3; pass++)
            for (Recipe r : recipes) {
                double c = cost(r, cost) / r.count();
                if (c < cost.getOrDefault(r.out(), Double.MAX_VALUE)) cost.put(r.out(), c);
            }
        Map<String, Double> score = new HashMap<>();
        Map<String, String[]> rows = new HashMap<>();
        for (Recipe r : recipes) {
            if (!r.type().equals(type) || ignored(r.out())) continue;
            Double sell = price(r.out(), window);
            if (sell == null) continue;
            double profit = sell - cost(r, cost) / r.count(), rate = perHour(r.out(), window);
            double sc = bySpeed ? profit * rate : profit;
            if (!(profit > 0) || sc <= score.getOrDefault(r.out(), 0.0)) continue;
            score.put(r.out(), sc);
            rows.put(r.out(), new String[]{r.out(), "+" + Core.fmt(profit) + " each", Math.round(rate) + "/h"});
        }
        return score.entrySet().stream().sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
                .map(e -> rows.get(e.getKey())).toList();
    }

    /** nejprodávanější položky: AH -> order, nebo vlastní order -> AH */
    List<String[]> orderFlips(long window) {
        List<Map.Entry<Double, String[]>> out = new ArrayList<>();
        data.keySet().stream().filter(id -> !ignored(id) && price(id, window) != null)
                .sorted(Comparator.comparingDouble((String id) -> -perHour(id, window) * price(id, window)))
                .limit(25).forEach(id -> {
            double ah = price(id, window), rate = perHour(id, window), best = 0;
            for (JsonElement el : Core.get("https://api.donutapi.xyz/v1/orders/list/1?search=" + id, Core.cfg.ordersKey).getAsJsonArray("result")) {
                JsonObject o = el.getAsJsonObject();
                if (o.getAsJsonObject("item").get("id").getAsString().equals("minecraft:" + id) && o.get("remaining").getAsLong() > 0)
                    best = Math.max(best, o.get("price").getAsDouble());
            }
            if (best <= 0) return;
            boolean toOrder = best > ah;
            double profit = toOrder ? best - ah : ah - best * 1.01;
            if (profit > 0) out.add(Map.entry(profit * rate, new String[]{id + (toOrder ? " AH>order" : " order>AH"),
                    "+" + Core.fmt(profit) + " each", Core.fmt(profit * rate) + "/h max"}));
        });
        out.sort((a, b) -> Double.compare(b.getKey(), a.getKey()));
        if (!out.isEmpty()) topFlip = out.get(0).getValue()[0];
        return out.stream().map(Map.Entry::getValue).toList();
    }

    static double cost(Recipe r, Map<String, Double> cost) {
        double sum = 0;
        for (var opts : r.in())
            sum += opts.stream().mapToDouble(o -> cost.getOrDefault(o, Double.POSITIVE_INFINITY)).min().orElse(Double.POSITIVE_INFINITY);
        return sum;
    }

    static Path mc(String p) {
        return FabricLoader.getInstance().getModContainer("minecraft").orElseThrow().findPath(p).orElse(null);
    }

    static List<Recipe> load() {
        List<Recipe> out = new ArrayList<>();
        try (Stream<Path> files = Files.walk(mc("data/minecraft/recipe"))) {
            for (Path f : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                JsonObject j = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
                String t = j.get("type").getAsString().replace("minecraft:", "");
                List<JsonElement> in = new ArrayList<>();
                String type;
                if (t.equals("crafting_shaped")) {
                    type = "craft";
                    JsonObject key = j.getAsJsonObject("key");
                    for (JsonElement row : j.getAsJsonArray("pattern"))
                        for (char c : row.getAsString().toCharArray())
                            if (c != ' ') in.add(key.get(String.valueOf(c)));
                } else if (t.equals("crafting_shapeless")) {
                    type = "craft"; j.getAsJsonArray("ingredients").forEach(in::add);
                } else if (t.equals("smelting") || t.equals("blasting")) {
                    type = "smelt"; in.add(j.get("ingredient"));
                } else continue;
                JsonObject res = j.getAsJsonObject("result");
                out.add(new Recipe(type, res.get("id").getAsString().replace("minecraft:", ""),
                        res.has("count") ? res.get("count").getAsInt() : 1, in.stream().map(Market::options).toList()));
            }
        } catch (Exception e) { System.err.println("donuthelper recipes: " + e); }
        return out;
    }

    static List<String> options(JsonElement e) {
        List<String> out = new ArrayList<>();
        if (e.isJsonArray()) e.getAsJsonArray().forEach(x -> out.addAll(options(x)));
        else if (e.isJsonObject()) e.getAsJsonObject().entrySet().forEach(x -> out.addAll(options(x.getValue())));
        else {
            String s = e.getAsString().replace("minecraft:", "");
            if (!s.startsWith("#")) out.add(s.replace("#", ""));
            else try {
                JsonObject tag = JsonParser.parseString(Files.readString(mc("data/minecraft/tags/item/" + s.substring(1) + ".json"))).getAsJsonObject();
                tag.getAsJsonArray("values").forEach(v -> out.addAll(options(v.isJsonObject() ? v.getAsJsonObject().get("id") : v)));
            } catch (Exception ex) { System.err.println("donuthelper tag " + s); }
        }
        return out;
    }
}
