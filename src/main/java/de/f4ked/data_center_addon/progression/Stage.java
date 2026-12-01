package de.f4ked.data_center_addon.progression;

import com.example.datacenter.certification.CertificationTier;

import java.util.List;
import java.util.Locale;

/**
 * The five expansion stages, from the first rack to the hyperscaler. A stage's goals have to be met, all at the
 * same time, to reach the next one. The thresholds are a first proposal; the balance simulation of alpha.3 will
 * set them.
 */
public enum Stage {
    GARAGE(349, List.of(
            new Goal(Goal.Kind.RUNNING, 2),
            new Goal(Goal.Kind.CUSTOMERS, 25),
            new Goal(Goal.Kind.RUF, 30))),
    SERVER_ROOM(599, List.of(
            new Goal(Goal.Kind.ROOM, CertificationTier.TIER_I.level),
            new Goal(Goal.Kind.RUNNING, 6),
            new Goal(Goal.Kind.CUSTOMERS, 150),
            new Goal(Goal.Kind.RUF, 50))),
    DATA_CENTER(849, List.of(
            new Goal(Goal.Kind.ROOM, CertificationTier.TIER_II.level),
            new Goal(Goal.Kind.UPS, 1),
            new Goal(Goal.Kind.GREEN, 50),
            new Goal(Goal.Kind.RUF, 65))),
    CAMPUS(1000, List.of(
            new Goal(Goal.Kind.ROOM, CertificationTier.TIER_III.level),
            new Goal(Goal.Kind.AI_PODS, 1),
            new Goal(Goal.Kind.COLD_PLATES, 4),
            new Goal(Goal.Kind.RUF, 80))),
    HYPERSCALER(1000, List.of());

    private static final Stage[] VALUES = values();

    /**
     * The most of Data Center's hosting reputation points (0 to 1000) the stage allows, which decides the
     * customer classes it reaches (Data Center's classes start at 150, 350, 600 and 850 points).
     */
    public final int reputationCap;
    /** What has to be met to reach the next stage; empty for the last. */
    public final List<Goal> goals;

    Stage(int reputationCap, List<Goal> goals) {
        this.reputationCap = reputationCap;
        this.goals = goals;
    }

    /** The stage by its number, 1 to 5. */
    public static Stage of(int number) {
        return VALUES[Math.max(0, Math.min(VALUES.length - 1, number - 1))];
    }

    public int number() {
        return ordinal() + 1;
    }

    public boolean last() {
        return ordinal() == VALUES.length - 1;
    }

    public String key() {
        return "data_center_addon.stage." + name().toLowerCase(Locale.ROOT);
    }
}
