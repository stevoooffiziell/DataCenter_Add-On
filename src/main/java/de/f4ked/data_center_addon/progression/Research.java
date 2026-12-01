package de.f4ked.data_center_addon.progression;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The one research tree of 2.0: hosting, industry and AI in one place. A level costs experience and money,
 * both growing with the square of the level, and needs the node's expansion stage.
 * <p>
 * Levels are saved by name ({@link de.f4ked.data_center_addon.core.Account#research(String)}), so nodes can
 * be added or reordered. The AI nodes keep the text keys of the AI research of 1.17.
 */
public enum Research {
    /** +5 % hosting capacity of the add-on's storage parts per level. */
    STORAGE_DENSITY(Branch.INFRASTRUCTURE, 1, 3, 20, 1_500, "data_center_addon.research.storage_density"),
    /** The Ruf follows good uptime 25 % faster per level. */
    SERVICE_QUALITY(Branch.INFRASTRUCTURE, 1, 2, 30, 2_000, "data_center_addon.research.service_quality"),
    /** +10 % speed of the factory machines, the Hardware Fab and the Chip Fab per level. */
    PRODUCTION_SPEED(Branch.INDUSTRY, 2, 3, 30, 2_500, "data_center_addon.research.production_speed"),
    /** The Hardware Fab needs 10 % fewer components per level. */
    MATERIAL_EFFICIENCY(Branch.INDUSTRY, 2, 2, 40, 3_000, "data_center_addon.research.material_efficiency"),
    /** +1 AI job that can run at once per level. */
    AI_JOB_SLOTS(Branch.AI, 3, 2, 40, 2_500, "data_center_addon.ai.research.job_slots"),
    /** +1 AI offer waiting per level. */
    AI_OFFER_SLOTS(Branch.AI, 3, 2, 20, 1_000, "data_center_addon.ai.research.offer_slots"),
    /** +5 % accelerator compute for AI jobs per level: better kernels and libraries. */
    AI_KERNELS(Branch.AI, 3, 3, 40, 3_000, "data_center_addon.ai.research.kernels"),
    /** +8 % pay of new AI jobs and new own models per level. */
    AI_SALES(Branch.AI, 3, 3, 30, 1_500, "data_center_addon.ai.research.sales"),
    /** Unlocks the medium, then the large own model. */
    AI_MODEL_SIZE(Branch.AI, 3, 2, 60, 4_000, "data_center_addon.ai.research.model_size"),
    /** Own models need 25 % less training data per level. */
    AI_DATA_PIPELINE(Branch.AI, 3, 2, 50, 2_500, "data_center_addon.ai.research.data_pipeline");

    public enum Branch {
        INFRASTRUCTURE, INDUSTRY, AI;

        public String key() {
            return "data_center_addon.research.branch." + name().toLowerCase(Locale.ROOT);
        }
    }

    private static final Research[] VALUES = values();

    public final Branch branch;
    /** The expansion stage the node needs. */
    public final int stage;
    public final int max;
    private final int baseExperience;
    private final int baseUsd;
    private final String key;

    Research(Branch branch, int stage, int max, int baseExperience, int baseUsd, String key) {
        this.branch = branch;
        this.stage = stage;
        this.max = max;
        this.baseExperience = baseExperience;
        this.baseUsd = baseUsd;
        this.key = key;
    }

    public static Research of(int ordinal) {
        return VALUES[Math.max(0, Math.min(VALUES.length - 1, ordinal))];
    }

    public static List<Research> of(Branch branch) {
        return Arrays.stream(VALUES).filter(r -> r.branch == branch).toList();
    }

    /** Text key of the name; {@code .desc} and {@code .effect} follow it. */
    public String key() {
        return key;
    }

    /** The name used in commands. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Experience level {@code level} (1-based) costs. */
    public long experience(int level) {
        return (long) baseExperience * level * level;
    }

    /** Money level {@code level} (1-based) costs before the config multiplier, in cents. */
    public long baseCents(int level) {
        return (long) baseUsd * 100L * level * level;
    }

    /** The effect of {@code level} levels as a number for the text: slots, percent or model sizes. */
    public double effect(int level) {
        return switch (this) {
            case AI_JOB_SLOTS, AI_OFFER_SLOTS, AI_MODEL_SIZE -> level;
            case STORAGE_DENSITY, AI_KERNELS -> 5 * level;
            case PRODUCTION_SPEED, MATERIAL_EFFICIENCY -> 10 * level;
            case AI_SALES -> 8 * level;
            case SERVICE_QUALITY, AI_DATA_PIPELINE -> 25 * level;
        };
    }

    /** The effect as a factor: 1 + percent / 100, for the nodes that work in percent. */
    public double factor(int level) {
        return 1 + effect(level) / 100;
    }
}
