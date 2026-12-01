package de.f4ked.data_center_addon;

/**
 * How much goes wrong on its own ({@code difficulty.mode} in the common config). Data Center lets parts
 * wear out and fail, machines crash when they run too hot, and incidents happen at random: grid outages,
 * DDoS attacks, seized fans, coolant leaks, tripped power supplies and software crashes. Each costs uptime
 * and reputation, which hits hardest in the early game.
 * <ul>
 *   <li>{@link #RELAXED} (default): nothing breaks or crashes by itself. Heat still throttles, and power
 *       you do not supply is still downtime.</li>
 *   <li>{@link #STANDARD}: only what you cause yourself. A machine that runs too hot crashes, and parts wear
 *       out over the years (faster when hot). No random incidents and no sudden failures.</li>
 *   <li>{@link #REALISTIC}: Data Center as its own config sets it, with everything on.</li>
 * </ul>
 */
public enum Difficulty {
    RELAXED,
    STANDARD,
    REALISTIC;

    /** The mode of the running game (the server's, synced to the clients). */
    public static Difficulty current() {
        return Config.difficulty();
    }

    /** Random incidents, software crashes included. */
    public static boolean incidents() {
        return current() == REALISTIC;
    }

    /** Parts that fail suddenly, at random. */
    public static boolean suddenFailures() {
        return current() == REALISTIC;
    }

    /** Parts and ready-made miners wearing out over the years. */
    public static boolean wear() {
        return current() != RELAXED;
    }

    /** Machines crashing when they run too hot. */
    public static boolean thermalCrashes() {
        return current() != RELAXED;
    }
}
