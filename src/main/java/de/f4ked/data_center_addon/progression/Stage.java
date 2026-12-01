package de.f4ked.data_center_addon.progression;

import com.example.datacenter.certification.CertificationTier;

import java.util.List;
import java.util.Locale;

/**
 * The five expansion stages, from the first rack to the hyperscaler. A stage's goals have to be met, all at the
 * same time, to reach the next one. The thresholds come from the balance simulation ({@code gradlew balanceReport}):
 * a model player reaches stage 2 after about 1 hour, 3 after 4, 4 after 10 and 5 after 20 hours of play.
 */
public enum Stage {
    GARAGE(349, List.of(
            new Goal(Goal.Kind.RUNNING, 3),
            new Goal(Goal.Kind.CUSTOMERS, 100),
            new Goal(Goal.Kind.RUF, 35))),
    SERVER_ROOM(599, List.of(
            new Goal(Goal.Kind.ROOM, CertificationTier.TIER_I.level),
            new Goal(Goal.Kind.RUNNING, 6),
            new Goal(Goal.Kind.CUSTOMERS, 300),
            new Goal(Goal.Kind.RUF, 55))),
    DATA_CENTER(849, List.of(
            new Goal(Goal.Kind.ROOM, CertificationTier.TIER_II.level),
            new Goal(Goal.Kind.UPS, 1),
            new Goal(Goal.Kind.GREEN, 50),
            new Goal(Goal.Kind.CUSTOMERS, 1800),
            new Goal(Goal.Kind.RUF, 75))),
    CAMPUS(1000, List.of(
            new Goal(Goal.Kind.ROOM, CertificationTier.TIER_III.level),
            new Goal(Goal.Kind.AI_PODS, 1),
            new Goal(Goal.Kind.COLD_PLATES, 4),
            new Goal(Goal.Kind.CUSTOMERS, 3300),
            new Goal(Goal.Kind.RUF, 85))),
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
