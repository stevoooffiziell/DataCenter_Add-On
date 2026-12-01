package de.f4ked.data_center_addon.ai;

import java.util.Locale;

/**
 * What can be researched in the AI Manager. Every research has a few levels; a level costs money (level n
 * costs n² times the first) and needs a number of AI jobs finished, the AI experience of the account.
 * The effects are read in {@link AiService}.
 *
 * @param max     highest level
 * @param minJobs AI jobs finished needed for each level (index = level - 1)
 * @param baseUsd money the first level costs
 */
public enum AiResearch {
    /** +1 job that can run at once per level. */
    JOB_SLOTS(2, new int[]{3, 12}, 2_500),
    /** +1 offer waiting per level. */
    OFFER_SLOTS(2, new int[]{1, 6}, 1_000),
    /** +5 % accelerator compute per level: better kernels and libraries. */
    KERNELS(3, new int[]{2, 8, 20}, 3_000),
    /** +8 % pay of new jobs per level. */
    SALES(3, new int[]{2, 6, 15}, 1_500),
    /** Unlocks the medium and the large own model. */
    MODEL_SIZE(2, new int[]{4, 15}, 4_000),
    /** Own models need 25 % less training data per level. */
    DATA_PIPELINE(2, new int[]{5, 18}, 2_500);

    private static final AiResearch[] VALUES = values();

    public final int max;
    private final int[] minJobs;
    private final int baseUsd;

    AiResearch(int max, int[] minJobs, int baseUsd) {
        this.max = max;
        this.minJobs = minJobs;
        this.baseUsd = baseUsd;
    }

    public static AiResearch of(int ordinal) {
        return VALUES[Math.max(0, Math.min(VALUES.length - 1, ordinal))];
    }

    public String key() {
        return "data_center_addon.ai.research." + name().toLowerCase(Locale.ROOT);
    }

    /** AI jobs finished needed for research level {@code level} (1-based). */
    public int minJobs(int level) {
        return minJobs[Math.max(0, Math.min(minJobs.length - 1, level - 1))];
    }

    /** Money research level {@code level} (1-based) costs before the config multiplier, in cents. */
    public long baseCents(int level) {
        return (long) baseUsd * 100L * level * level;
    }

    /** The effect of {@code level} levels as a number for the text: slots, percent, or model sizes. */
    public double effect(int level) {
        return switch (this) {
            case JOB_SLOTS, OFFER_SLOTS, MODEL_SIZE -> level;
            case KERNELS -> 5 * level;
            case SALES -> 8 * level;
            case DATA_PIPELINE -> 25 * level;
        };
    }
}
