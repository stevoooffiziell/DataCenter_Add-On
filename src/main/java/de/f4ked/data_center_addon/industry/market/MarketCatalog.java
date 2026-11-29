package de.f4ked.data_center_addon.industry.market;

import com.example.datacenter.simulation.SimProgram;
import com.example.datacenter.simulation.SimPrograms;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import de.f4ked.data_center_addon.Config;
import de.f4ked.data_center_addon.industry.Commodity;
import com.example.datacenter.shop.ShopCatalog;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The goods of the commodity market: everything Data Center's Simulator can produce, read from its
 * simulation programs (the data-pack registry {@code datacenter:simulation}), with a base price each.
 * <p>
 * A good's base price is its share of a roll: one roll of a program is worth
 * {@code valuePerMegabyte × cost / 1,000,000} on average, split evenly over the program's goods, so a good
 * that comes with weight {@code w} out of {@code W} is worth {@code rollValue × W / (n × w)}. A good from
 * several programs takes the cheapest. Only goods of installed mods count. Goods the Purchase Terminal or
 * the Shop sells are worth at most 80 % of their price there, so nothing can be bought and sold back at a
 * profit.
 */
public final class MarketCatalog {
    /** What a good is worth at most, as a share of what it costs at the Purchase Terminal or in the Shop. */
    static final double RESALE_CAP = 0.8;

    /** A program that produces a good, and the chance of the good per roll. */
    public record Source(ResourceLocation program, long costBytes, double chance) {
    }

    /**
     * One good: its item, its base price in cents (before the date's cap), what the Shop sells it for
     * (0: not at all) and where it comes from.
     */
    public record Good(Item item, ResourceLocation id, double baseCents, long shopCents, List<Source> sources) {
        /** The base price on that date: the share of a roll, at most 80 % of a price elsewhere. */
        public double baseCents(LocalDate date) {
            double base = baseCents;
            Commodity commodity = Commodity.byItem(item);
            if (commodity != null) {
                base = Math.min(base, RESALE_CAP * commodity.priceCents(date));
            }
            if (shopCents > 0) {
                base = Math.min(base, RESALE_CAP * shopCents);
            }
            return Math.max(1, base);
        }
    }

    /** A program as JEI shows it: its goods with their chances. */
    public record Program(ResourceLocation id, SimProgram program, long costBytes, List<Item> items, List<Double> chances) {
    }

    private static WeakReference<RegistryAccess> cachedFor = new WeakReference<>(null);
    private static double cachedValue = Double.NaN;
    private static MarketCatalog cached;

    private final Map<Item, Good> goods;
    private final List<Good> sorted;
    private final List<Program> programs;

    private MarketCatalog(Map<Item, Good> goods, List<Program> programs) {
        this.goods = goods;
        List<Good> list = new ArrayList<>(goods.values());
        list.sort(Comparator.comparing(g -> g.item().getDescription().getString()));
        this.sorted = Collections.unmodifiableList(list);
        this.programs = programs;
    }

    /** The catalogue of these registries (server or client); rebuilt when the registries or the value change. */
    public static synchronized MarketCatalog of(RegistryAccess access) {
        double value = Config.marketValuePerMegabyte();
        if (cached == null || cachedFor.get() != access || value != cachedValue) {
            cached = build(access, value);
            cachedFor = new WeakReference<>(access);
            cachedValue = value;
        }
        return cached;
    }

    @Nullable
    public Good good(Item item) {
        return goods.get(item);
    }

    public boolean trades(Item item) {
        return goods.containsKey(item);
    }

    /** All goods, by name. */
    public List<Good> goods() {
        return sorted;
    }

    /** The programs in Data Center's order, with the goods of installed mods. */
    public List<Program> programs() {
        return programs;
    }

    private static MarketCatalog build(RegistryAccess access, double valuePerMegabyte) {
        Map<Item, Double> base = new IdentityHashMap<>();
        Map<Item, List<Source>> sources = new IdentityHashMap<>();
        List<Program> programs = new ArrayList<>();
        for (ResourceLocation id : SimPrograms.sortedIds(access)) {
            SimProgram program = SimPrograms.get(access, id);
            if (program == null) {
                continue;
            }
            Map<Item, Double> weights = weights(program.toJson());
            if (weights.isEmpty()) {
                continue;
            }
            double total = weights.values().stream().mapToDouble(Double::doubleValue).sum();
            double rollCents = valuePerMegabyte * 100.0 * program.cost() / 1_000_000.0;
            List<Item> items = new ArrayList<>();
            List<Double> chances = new ArrayList<>();
            for (Map.Entry<Item, Double> e : weights.entrySet()) {
                Item item = e.getKey();
                double chance = e.getValue() / total;
                double cents = rollCents / (weights.size() * chance);
                base.merge(item, cents, Math::min);
                sources.computeIfAbsent(item, i -> new ArrayList<>()).add(new Source(id, program.cost(), chance));
                items.add(item);
                chances.add(chance);
            }
            programs.add(new Program(id, program, program.cost(), List.copyOf(items), List.copyOf(chances)));
        }
        Map<Item, Good> goods = new IdentityHashMap<>();
        for (Map.Entry<Item, Double> e : base.entrySet()) {
            Item item = e.getKey();
            long shop = ShopCatalog.findEntryFor(item).map(entry -> entry.priceUsdCents()).orElse(0L);
            goods.put(item, new Good(item, BuiltInRegistries.ITEM.getKey(item), e.getValue(), shop, List.copyOf(sources.get(item))));
        }
        return new MarketCatalog(goods, List.copyOf(programs));
    }

    /** The goods of a program that exist, with their weights summed (a good listed twice counts once). */
    private static Map<Item, Double> weights(JsonObject json) {
        Map<Item, Double> weights = new LinkedHashMap<>();
        if (!json.has("loot") || !json.get("loot").isJsonArray()) {
            return weights;
        }
        for (JsonElement e : json.getAsJsonArray("loot")) {
            if (!e.isJsonObject()) {
                continue;
            }
            JsonObject o = e.getAsJsonObject();
            ResourceLocation id = o.has("item") ? ResourceLocation.tryParse(o.get("item").getAsString()) : null;
            double weight = o.has("weight") ? o.get("weight").getAsDouble() : 0;
            if (id == null || !(weight > 0)) {
                continue;
            }
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item != Items.AIR) {
                weights.merge(item, weight, Double::sum);
            }
        }
        return weights;
    }
}
