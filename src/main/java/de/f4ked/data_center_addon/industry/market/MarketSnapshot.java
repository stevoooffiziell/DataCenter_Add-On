package de.f4ked.data_center_addon.industry.market;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * The commodity market as the Sales Terminal shows it, sent to the players who have one open.
 *
 * @param enabled whether the market is open (config)
 * @param rows    one row per good, by name
 */
public record MarketSnapshot(boolean enabled, List<Row> rows) {
    public static final MarketSnapshot EMPTY = new MarketSnapshot(false, List.of());

    /**
     * One good.
     *
     * @param priceCents what one item pays now
     * @param baseCents  its base price (normal day, unsaturated)
     * @param factor     today's price factor (1 = normal)
     * @param change     change of the factor since yesterday (0.25 = +25 %)
     * @param demand     share of the day's price the saturation leaves
     * @param history    price factors of the last days, oldest first
     */
    public record Row(ResourceLocation item, long priceCents, long baseCents, float factor, float change, float demand,
                      float[] history) {
        static final StreamCodec<FriendlyByteBuf, Row> STREAM_CODEC = StreamCodec.of(
                (buf, r) -> {
                    buf.writeResourceLocation(r.item);
                    buf.writeVarLong(r.priceCents);
                    buf.writeVarLong(r.baseCents);
                    buf.writeFloat(r.factor);
                    buf.writeFloat(r.change);
                    buf.writeFloat(r.demand);
                    buf.writeVarInt(r.history.length);
                    for (float f : r.history) {
                        buf.writeFloat(f);
                    }
                },
                buf -> {
                    ResourceLocation item = buf.readResourceLocation();
                    long price = buf.readVarLong();
                    long base = buf.readVarLong();
                    float factor = buf.readFloat();
                    float change = buf.readFloat();
                    float demand = buf.readFloat();
                    float[] history = new float[Math.min(CommodityMarket.HISTORY, buf.readVarInt())];
                    for (int i = 0; i < history.length; i++) {
                        history[i] = buf.readFloat();
                    }
                    return new Row(item, price, base, factor, change, demand, history);
                });
    }

    public static final StreamCodec<FriendlyByteBuf, MarketSnapshot> STREAM_CODEC = StreamCodec.of(
            (buf, s) -> {
                buf.writeBoolean(s.enabled);
                buf.writeVarInt(s.rows.size());
                for (Row r : s.rows) {
                    Row.STREAM_CODEC.encode(buf, r);
                }
            },
            buf -> {
                boolean enabled = buf.readBoolean();
                int n = Math.min(4096, buf.readVarInt());
                List<Row> rows = new ArrayList<>(n);
                for (int i = 0; i < n; i++) {
                    rows.add(Row.STREAM_CODEC.decode(buf));
                }
                return new MarketSnapshot(enabled, rows);
            });
}
