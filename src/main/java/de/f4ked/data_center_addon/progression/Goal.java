package de.f4ked.data_center_addon.progression;

import com.example.datacenter.certification.CertificationTier;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * One goal of an expansion stage: a figure of the company that has to reach {@code target}.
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

    /** "Room certified Tier II", "150 hosting customers": the goal as text. */
    public Component text() {
        Object target = kind == Kind.ROOM
                ? Component.translatable(CertificationTier.ofLevel((int) this.target).translationKey())
                : (Object) Math.round(this.target);
        return Component.translatable(kind.key(), target);
    }

    /** The current value as text, in the goal's unit. */
    public String value(double value) {
        return kind == Kind.ROOM ? Component.translatable(CertificationTier.ofLevel((int) value).translationKey()).getString()
                : String.valueOf(Math.round(Math.floor(value)));
    }
}
