package de.f4ked.data_center_addon.industry.market;

import de.f4ked.data_center_addon.Config;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.saveddata.SavedData;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The commodity market of the world: one market for every company, like the plort market in Slime Rancher.
 * <ul>
 *   <li><b>Daily prices.</b> Every in-game day each good's price factor takes a random step: it is pulled
 *       back towards normal ({@link #PULL}) and pushed by chance ({@link #SIGMA}). Now and then a good
 *       booms or crashes ({@link #EVENT_CHANCE}). The factor stays between {@link #MIN_FACTOR} and
 *       {@link #MAX_FACTOR}. The steps follow from the world seed, the good and the day.</li>
 *   <li><b>Saturation.</b> What is sold of a good lowers its price: {@code floor + (1 − floor) ×
 *       0.5^(sold / (depth × base))}. It wears off by half every {@code recoveryDays}. A sale is paid
 *       along the curve, so one big batch pays the same as many small ones.</li>
 * </ul>
 * Price of a good now: {@code base × factor × demand}.
 */
public final class CommodityMarket extends SavedData {
    private static final String NAME = "data_center_addon_commodity_market";
    /** Days of price history kept and shown. */
    public static final int HISTORY = 14;
    /** How much of yesterday's deviation stays (the rest is pulled back to normal). */
    static final double PULL = 0.7;
    /** Daily random push of the log price factor, at volatility 1. */
    static final double SIGMA = 0.22;
    /** Chance per good and day of a boom or crash, at volatility 1, and its size in log price. */
    static final double EVENT_CHANCE = 0.04, EVENT_SIZE = 0.75;
    static final double MIN_FACTOR = 0.3, MAX_FACTOR = 3.0;
    /** Days caught up at most when the world was not running. */
    private static final int MAX_STEPS = 60;

    private static final class State {
        /** Log of the price factor today and yesterday. */
        double x, previous;
        /** Base value sold recently, in cents (fades out). */
        double sold;
        /** Price factors of the last days, oldest first. */
        final List<Float> history = new ArrayList<>();
    }

    private final Map<ResourceLocation, State> states = new HashMap<>();
    /** Epoch day the market was last moved to; {@link Long#MIN_VALUE} before the first. */
    private long day = Long.MIN_VALUE;

    public static CommodityMarket get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(CommodityMarket::new, CommodityMarket::load, null), NAME);
    }

    // ------------------------------------------------------------------ moving on

    /** Moves the market on to {@code today} and starts goods it does not know yet. */
    public void update(MinecraftServer server, MarketCatalog catalog, long today) {
        long seed = server.getWorldData().worldGenOptions().seed();
        if (day == Long.MIN_VALUE || today < day) {
            day = today;
            setDirty();
        }
        for (MarketCatalog.Good good : catalog.goods()) {
            if (!states.containsKey(good.id())) {
                states.put(good.id(), start(seed, good.id(), day));
                setDirty();
            }
        }
        if (today == day) {
            return;
        }
        long days = today - day;
        int steps = (int) Math.min(MAX_STEPS, days);
        double fade = Math.pow(0.5, days / Math.max(0.1, Config.marketRecoveryDays()));
        for (Map.Entry<ResourceLocation, State> e : states.entrySet()) {
            State st = e.getValue();
            for (int i = steps - 1; i >= 0; i--) {
                step(st, seed, e.getKey(), today - i);
            }
            st.sold *= fade;
            if (st.sold < 1) {
                st.sold = 0;
            }
        }
        day = today;
        setDirty();
    }

    private static RandomSource random(long seed, ResourceLocation id, long day) {
        return RandomSource.create(seed ^ (id.hashCode() * 0x9E3779B97F4A7C15L) ^ (day * 0xC2B2AE3D27D4EB4FL));
    }

    /** A new good starts somewhere around normal, as if it had been traded for a while. */
    private static State start(long seed, ResourceLocation id, long day) {
        State st = new State();
        double volatility = Config.marketVolatility();
        st.x = clamp(random(seed, id, day - 1).nextGaussian() * SIGMA * volatility / Math.sqrt(1 - PULL * PULL));
        st.previous = st.x;
        st.history.add((float) factor(st.x));
        return st;
    }

    /** One day: pulled back to normal, a random push, now and then a boom or a crash. */
    private static void step(State st, long seed, ResourceLocation id, long day) {
        double volatility = Config.marketVolatility();
        st.previous = st.x;
        if (volatility <= 0) {
            st.x = 0;
        } else {
            RandomSource random = random(seed, id, day);
            double x = PULL * st.x + random.nextGaussian() * SIGMA * volatility;
            if (random.nextDouble() < Math.min(0.5, EVENT_CHANCE * volatility)) {
                double size = EVENT_SIZE * (0.7 + 0.6 * random.nextDouble());
                x += random.nextBoolean() ? size : -size;
            }
            st.x = clamp(x);
        }
        st.history.add((float) factor(st.x));
        while (st.history.size() > HISTORY) {
            st.history.remove(0);
        }
    }

    private static double clamp(double x) {
        return Math.max(Math.log(MIN_FACTOR), Math.min(Math.log(MAX_FACTOR), x));
    }

    private static double factor(double x) {
        return Math.exp(x);
    }

    // ------------------------------------------------------------------ prices

    private State state(MarketCatalog.Good good) {
        return states.computeIfAbsent(good.id(), id -> {
            State st = new State();
            st.history.add(1f);
            return st;
        });
    }

    /** Today's price factor of the good (1 = normal). */
    public double factor(MarketCatalog.Good good) {
        return factor(state(good).x);
    }

    /** The change of the price factor since yesterday, e.g. 0.25 for +25 %. */
    public double change(MarketCatalog.Good good) {
        State st = state(good);
        return factor(st.x) / factor(st.previous) - 1;
    }

    private static double halfLife(double baseCents) {
        return Math.max(1, Config.marketDepthItems() * baseCents);
    }

    private static double decay(double soldCents, double baseCents) {
        return Math.pow(0.5, soldCents / halfLife(baseCents));
    }

    /** How much of the day's price the saturated good still pays, between the floor and 1. */
    public double demand(MarketCatalog.Good good, LocalDate date) {
        double floor = Config.marketDemandFloor();
        return floor + (1 - floor) * decay(state(good).sold, good.baseCents(date));
    }

    /** What one item pays now, in cents. */
    public double priceCents(MarketCatalog.Good good, LocalDate date) {
        return good.baseCents(date) * factor(good) * demand(good, date);
    }

    /** Price factors of the last days, oldest first (today last). */
    public List<Float> history(MarketCatalog.Good good) {
        return List.copyOf(state(good).history);
    }

    /** Sells {@code count} items of the good; returns what the market pays, in cents with fractions, and books it. */
    public double sell(MarketCatalog.Good good, int count, LocalDate date) {
        if (count <= 0) {
            return 0;
        }
        State st = state(good);
        double base = good.baseCents(date);
        double floor = Config.marketDemandFloor();
        double soldNow = base * count;
        double before = decay(st.sold, base);
        double after = decay(st.sold + soldNow, base);
        double pay = soldNow * floor + (1 - floor) * halfLife(base) / Math.log(2) * (before - after);
        st.sold += soldNow;
        setDirty();
        return pay * factor(st.x);
    }

    // ------------------------------------------------------------------ saving

    private static CommodityMarket load(CompoundTag tag, HolderLookup.Provider registries) {
        CommodityMarket market = new CommodityMarket();
        market.day = tag.contains("day") ? tag.getLong("day") : Long.MIN_VALUE;
        for (Tag t : tag.getList("goods", Tag.TAG_COMPOUND)) {
            CompoundTag g = (CompoundTag) t;
            ResourceLocation id = ResourceLocation.tryParse(g.getString("id"));
            if (id == null) {
                continue;
            }
            State st = new State();
            st.x = clamp(g.getDouble("x"));
            st.previous = clamp(g.getDouble("previous"));
            st.sold = Math.max(0, g.getDouble("sold"));
            for (int f : g.getIntArray("history")) {
                st.history.add(f / 1000f);
            }
            if (st.history.isEmpty()) {
                st.history.add((float) factor(st.x));
            }
            market.states.put(id, st);
        }
        return market;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (day != Long.MIN_VALUE) {
            tag.putLong("day", day);
        }
        ListTag list = new ListTag();
        states.forEach((id, st) -> {
            CompoundTag g = new CompoundTag();
            g.putString("id", id.toString());
            g.putDouble("x", st.x);
            g.putDouble("previous", st.previous);
            if (st.sold > 0) {
                g.putDouble("sold", st.sold);
            }
            g.putIntArray("history", st.history.stream().mapToInt(f -> Math.round(f * 1000)).toArray());
            list.add(g);
        });
        tag.put("goods", list);
        return tag;
    }
}
