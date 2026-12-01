package de.f4ked.data_center_addon.progression;

import java.util.Locale;

/**
 * One goal of an expansion stage: a figure of the company that has to reach {@code target}. Plain data, so the
 * balance simulation reads the same goals; {@link GoalText} puts them into words.
 *
 * @param kind   what is counted
 * @param target the value to reach
 */
public record Goal(Kind kind, double target) {
    public enum Kind {
        /** Data Center machines that are running. */
        RUNNING,
        /** Hosting customers of all products. */
        CUSTOMERS,
        /** The Ruf, 0 to 100. */
        RUF,
        /** The certification level (1 to 4) of the best room a running machine stands in. */
        ROOM,
        /** UPS cabinets. */
        UPS,
        /** Share of the site's power from its own generation, in percent. */
        GREEN,
        /** Running machines with a cold plate. */
        COLD_PLATES,
        /** AI Pods: three AI Racks stacked to one cabinet. */
        AI_PODS;

        public String key() {
            return "data_center_addon.goal." + name().toLowerCase(Locale.ROOT);
        }
    }

    public boolean met(double value) {
        return value >= target;
    }
}
