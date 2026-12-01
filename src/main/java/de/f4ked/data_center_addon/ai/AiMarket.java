package de.f4ked.data_center_addon.ai;

import com.example.datacenter.api.DataCenterApi;
import com.example.datacenter.catalog.PartPacks;
import com.example.datacenter.component.ProcessorSpec;
import com.example.datacenter.shop.ShopCatalog;
import com.example.datacenter.shop.ShopEntry;
import com.example.datacenter.shop.ShopPricing;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import java.time.LocalDate;

/**
 * What an accelerator card of the day can do and costs, the yardstick of every AI job.
 * <ul>
 *   <li>{@link #referenceCompute}: the compute of the strongest accelerator in the shop released in the last
 *       {@value #RECENT_YEARS} years (any graphics card in an AI Rack is an accelerator).</li>
 *   <li>{@link #centsPerCompute}: the lowest price per compute among them, so a player who buys well earns a
 *       card back in {@link AiService#PAYBACK_DAYS} days of jobs.</li>
 * </ul>
 * Worked out once per in-game day.
 */
public final class AiMarket {
    static final int RECENT_YEARS = 3;
    /** Used until the shop has any accelerator: about the first neural cards. */
    private static final long FALLBACK_COMPUTE = 3;
    private static final double FALLBACK_CENTS_PER_COMPUTE = 30_000;

    private static long cachedDay = Long.MIN_VALUE;
    private static long referenceCompute = FALLBACK_COMPUTE;
    private static double centsPerCompute = FALLBACK_CENTS_PER_COMPUTE;

    private AiMarket() {
    }

    /** Compute per tick of one accelerator card of the day. */
    public static long referenceCompute(ServerLevel level) {
        refresh(level);
        return referenceCompute;
    }

    /** Price of one compute per tick of accelerator, in US cents, for a card bought well. */
    public static double centsPerCompute(ServerLevel level) {
        refresh(level);
        return centsPerCompute;
    }

    private static void refresh(ServerLevel level) {
        LocalDate today = DataCenterApi.currentDate(level);
        if (today.toEpochDay() == cachedDay) {
            return;
        }
        cachedDay = today.toEpochDay();
        LocalDate recent = today.minusYears(RECENT_YEARS);
        long best = 0;
        double cheapest = Double.MAX_VALUE;
        for (ShopEntry entry : ShopCatalog.entries()) {
            if (!entry.releasedOn(today) || !entry.isAvailableOn(today) || entry.releaseDate().isBefore(recent)) {
                continue;
            }
            ItemStack stack = entry.createStack();
            if (!DataCenterApi.isAccelerator(stack) || !(PartPacks.spec(stack) instanceof ProcessorSpec spec)) {
                continue;
            }
            long compute = spec.getComputePerTick();
            if (compute <= 0) {
                continue;
            }
            best = Math.max(best, compute);
            long price = ShopPricing.currentPriceUsdCents(entry, level);
            if (price > 0) {
                cheapest = Math.min(cheapest, price / (double) compute);
            }
        }
        referenceCompute = best > 0 ? best : FALLBACK_COMPUTE;
        centsPerCompute = cheapest < Double.MAX_VALUE ? cheapest : FALLBACK_CENTS_PER_COMPUTE;
    }
}
