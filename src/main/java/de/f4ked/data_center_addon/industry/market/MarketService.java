package de.f4ked.data_center_addon.industry.market;

import com.example.datacenter.api.DataCenterApi;
import de.f4ked.data_center_addon.Config;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** The commodity market on the server: the goods ({@link MarketCatalog}) at today's prices ({@link CommodityMarket}). */
public final class MarketService {
    private static long snapshotTick = -1;
    private static WeakReference<Object> snapshotServer = new WeakReference<>(null);
    private static MarketSnapshot snapshot = MarketSnapshot.EMPTY;

    private MarketService() {
    }

    /** The good the market buys for this item, or null (also with the market switched off). */
    @Nullable
    public static MarketCatalog.Good good(Level level, Item item) {
        return Config.marketEnabled() ? MarketCatalog.of(level.registryAccess()).good(item) : null;
    }

    /** The market moved on to today. */
    public static CommodityMarket market(ServerLevel level) {
        CommodityMarket market = CommodityMarket.get(level.getServer());
        market.update(level.getServer(), MarketCatalog.of(level.registryAccess()), DataCenterApi.currentDate(level).toEpochDay());
        return market;
    }

    /** Sells {@code count} items of the good; returns what the market pays, in cents with fractions. */
    public static double sell(ServerLevel level, MarketCatalog.Good good, int count) {
        return market(level).sell(good, count, DataCenterApi.currentDate(level));
    }

    /** The market as the Sales Terminal shows it; built at most once a tick. */
    public static MarketSnapshot snapshot(ServerLevel level) {
        long tick = level.getServer().getTickCount();
        if (tick == snapshotTick && snapshotServer.get() == level.getServer()) {
            return snapshot;
        }
        snapshotTick = tick;
        snapshotServer = new WeakReference<>(level.getServer());
        if (!Config.marketEnabled()) {
            snapshot = MarketSnapshot.EMPTY;
            return snapshot;
        }
        CommodityMarket market = market(level);
        LocalDate date = DataCenterApi.currentDate(level);
        List<MarketSnapshot.Row> rows = new ArrayList<>();
        for (MarketCatalog.Good good : MarketCatalog.of(level.registryAccess()).goods()) {
            List<Float> history = market.history(good);
            float[] h = new float[history.size()];
            for (int i = 0; i < h.length; i++) {
                h[i] = history.get(i);
            }
            rows.add(new MarketSnapshot.Row(good.id(), Math.round(market.priceCents(good, date)), Math.round(good.baseCents(date)),
                    (float) market.factor(good), (float) market.change(good), (float) market.demand(good, date), h));
        }
        snapshot = new MarketSnapshot(true, List.copyOf(rows));
        return snapshot;
    }
}
