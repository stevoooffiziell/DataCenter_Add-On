package de.f4ked.data_center_addon.progression;

/**
 * The numbers of the company's progress that the game and the balance simulation share: how fast the Ruf
 * follows the uptime and where experience comes from. No Minecraft classes.
 */
public final class Rates {
    /** Share of the way to the day's target the Ruf moves per in-world day. */
    public static final double RUF_DAILY_RATE = 0.03;
    /** What a crash from heat takes from the Ruf at once. */
    public static final double RUF_CRASH = 3;
    /** Uptime at or below which a day is worth nothing to the Ruf. */
    public static final double WORTHLESS_UPTIME = 0.90;
    /** Experience for reaching a stage, times the stage's number. */
    public static final long STAGE_EXPERIENCE = 50;
    /** Experience per in-world day: this times the square root of the company's hosting customers. */
    public static final double CUSTOMER_EXPERIENCE = 0.5;

    private Rates() {
    }

    /** What a day at this uptime (0 to 1) is worth to the Ruf, 0 to 100: 100 at full uptime, 90 at 99 %. */
    public static double rufTarget(double uptime) {
        return 100 * Math.max(0, Math.min(1, (uptime - WORTHLESS_UPTIME) / (1 - WORTHLESS_UPTIME)));
    }

    /** The Ruf after {@code days} days at a target, with the given research factor on the rate. */
    public static double rufAfter(double ruf, double target, int days, double rateFactor) {
        double keep = Math.pow(1 - Math.min(1, RUF_DAILY_RATE * rateFactor), Math.max(1, days));
        return target + (ruf - target) * keep;
    }

    /** Experience of a day with this many hosting customers. */
    public static double customerExperience(double customers) {
        return customers > 0 ? CUSTOMER_EXPERIENCE * Math.sqrt(customers) : 0;
    }

    /** Experience for a finished AI job on this many accelerator cards. */
    public static long aiJobExperience(int cards) {
        return Math.round(4 + 2 * Math.sqrt(cards));
    }
}
