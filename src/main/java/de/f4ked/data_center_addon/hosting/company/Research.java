package de.f4ked.data_center_addon.hosting.company;

import java.util.Locale;

/**
 * What a company can research in the Hosting Manager's Company tab. Every research has a few levels; each
 * level costs research points (one per level reached so far, at most three) and money, and needs a company
 * level. The effects are read where they apply ({@code ContractService}, {@link CompanyService}).
 *
 * @param max       highest level
 * @param minLevel  company level needed for each research level (index = research level - 1)
 * @param baseUsd   money the first level costs; level n costs n² times as much
 */
public enum Research {
    /** +1 contract that can run at once per level. */
    CONTRACT_SLOTS(3, new int[]{2, 6, 12}, 2_000),
    /** +1 offer waiting per level. */
    OFFER_SLOTS(2, new int[]{1, 5}, 1_000),
    /** +6 % pay of new contracts per level. */
    NEGOTIATION(5, new int[]{1, 3, 6, 10, 15}, 1_500),
    /** Rarer contracts and projects: the rarity chances as if the customer class were 1.5 classes higher per level. */
    SCOUTING(3, new int[]{3, 8, 14}, 3_000),
    /** -15 % penalty of new contracts per level. */
    RISK(3, new int[]{2, 5, 9}, 1_200),
    /** +2 % on every hosting rack's income per level. */
    OPERATIONS(5, new int[]{4, 7, 11, 16, 22}, 4_000),
    /** +10 % renown from new contracts and projects per level. */
    PUBLIC_RELATIONS(3, new int[]{3, 7, 12}, 2_500),
    /** +15 % project pay and +2 days for every project stage per level. */
    PROJECT_MANAGEMENT(3, new int[]{4, 9, 15}, 3_500),
    /** +10 % company experience per level. */
    TRAINING(3, new int[]{1, 4, 8}, 1_000);

    private static final Research[] VALUES = values();

    public final int max;
    private final int[] minLevel;
    private final int baseUsd;

    Research(int max, int[] minLevel, int baseUsd) {
        this.max = max;
        this.minLevel = minLevel;
        this.baseUsd = baseUsd;
    }

    public static Research of(int ordinal) {
        return VALUES[Math.max(0, Math.min(VALUES.length - 1, ordinal))];
    }

    public String key() {
        return "data_center_addon.company.research." + name().toLowerCase(Locale.ROOT);
    }

    /** Company level needed for research level {@code level} (1-based). */
    public int minCompanyLevel(int level) {
        return minLevel[Math.max(0, Math.min(minLevel.length - 1, level - 1))];
    }

    /** Research points research level {@code level} (1-based) costs. */
    public static int points(int level) {
        return Math.min(3, Math.max(1, level));
    }

    /** Money research level {@code level} (1-based) costs before the config multiplier, in cents. */
    public long baseCents(int level) {
        return (long) baseUsd * 100L * level * level;
    }

    /** The effect of {@code level} levels as a number for the text: slots, percent, or classes. */
    public double effect(int level) {
        return switch (this) {
            case CONTRACT_SLOTS, OFFER_SLOTS -> level;
            case NEGOTIATION -> 6 * level;
            case SCOUTING -> 1.5 * level;
            case RISK -> 15 * level;
            case OPERATIONS -> 2 * level;
            case PUBLIC_RELATIONS, TRAINING -> 10 * level;
            case PROJECT_MANAGEMENT -> 15 * level;
        };
    }
}
