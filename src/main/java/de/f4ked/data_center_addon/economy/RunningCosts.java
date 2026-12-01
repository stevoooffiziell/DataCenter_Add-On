package de.f4ked.data_center_addon.economy;

/**
 * What a company pays every month on top of what Data Center bills (power, technicians, the bank), booked at the
 * close of the month. Both grow with the expansion stage: the garage is free, a campus is not.
 * <ul>
 *   <li><b>Staff</b>: a base team per stage and a share of a person per running machine. In the garage the player
 *       does everything alone.</li>
 *   <li><b>Space</b>: rent for the floor of the stage.</li>
 * </ul>
 * Amounts in US dollars per month, before the {@code runningCosts} setting. No Minecraft classes, so the balance
 * simulation uses the same numbers.
 */
public final class RunningCosts {
    /** Staff base per stage (1 to 5). */
    static final int[] STAFF_BASE_USD = {0, 100, 1_000, 5_000, 10_000};
    /** Staff per running machine per stage. */
    static final int[] STAFF_PER_MACHINE_USD = {0, 5, 15, 35, 50};
    /** Floor rent per stage. */
    static final int[] SPACE_USD = {0, 100, 1_000, 5_000, 10_000};

    private RunningCosts() {
    }

    private static int at(int[] table, int stage) {
        return table[Math.max(0, Math.min(table.length - 1, stage - 1))];
    }

    /** Staff of a month, in cents. */
    public static long staffCents(int stage, int runningMachines, double factor) {
        double usd = at(STAFF_BASE_USD, stage) + at(STAFF_PER_MACHINE_USD, stage) * (double) Math.max(0, runningMachines);
        return Math.round(usd * 100 * Math.max(0, factor));
    }

    /** Floor rent of a month, in cents. */
    public static long spaceCents(int stage, double factor) {
        return Math.round(at(SPACE_USD, stage) * 100.0 * Math.max(0, factor));
    }
}
