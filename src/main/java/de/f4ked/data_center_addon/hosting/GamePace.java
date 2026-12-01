package de.f4ked.data_center_addon.hosting;

import com.example.datacenter.mining.MiningEra;

/**
 * The calendar's pace (Data Center's {@code calendar.fictionalDaysPerMcDay}) for the timers a player has
 * to keep an eye on: offers, deadlines, cooldowns, strikes. Those count in Minecraft days, so they last as
 * long in real time whatever the pace; what describes the economy (monthly prices, the market, renown)
 * stays in fictional time.
 * <p>
 * The add-on was balanced at {@link #BALANCED_PACE} fictional days per Minecraft day; {@link #days} turns
 * a number of days at that pace into the same stretch of real time at the pace that is set.
 */
public final class GamePace {
    /** Fictional days per Minecraft day the timers were balanced at (Data Center's old default). */
    public static final int BALANCED_PACE = 12;
    /** Fictional days per Minecraft day for new configs: one Minecraft day is one month. */
    public static final int DEFAULT_PACE = 30;
    /** Fewest days settled at once after a gap (sleeping, a time skip). */
    private static final int MIN_CATCH_UP_DAYS = 60;

    private GamePace() {
    }

    /** Fictional days per Minecraft day, as the server sets it. */
    public static int pace() {
        return Math.max(1, MiningEra.fictionalDaysPerMcDay());
    }

    /** How much faster the calendar runs than at {@link #BALANCED_PACE}. */
    public static double factor() {
        return pace() / (double) BALANCED_PACE;
    }

    /** {@code balancedDays} at the balanced pace, as fictional days at the pace that is set (at least 1). */
    public static int days(double balancedDays) {
        return Math.max(1, (int) Math.round(balancedDays * factor()));
    }

    /** A number of Minecraft days, as fictional days (at least 1). */
    public static int mcDays(double mcDays) {
        return Math.max(1, (int) Math.round(mcDays * pace()));
    }

    /** Most fictional days settled at once: three Minecraft days, at least {@link #MIN_CATCH_UP_DAYS}. */
    public static int catchUpDays() {
        return Math.max(MIN_CATCH_UP_DAYS, 3 * pace());
    }
}
