package de.f4ked.data_center_addon.progression;

import com.example.datacenter.certification.CertificationTier;
import net.minecraft.network.chat.Component;

/** A stage goal in words. */
public final class GoalText {
    private GoalText() {
    }

    /** "Room certified Tier II", "150 hosting customers": the goal as text. */
    public static Component text(Goal goal) {
        Object target = goal.kind() == Goal.Kind.ROOM
                ? Component.translatable(CertificationTier.ofLevel((int) goal.target()).translationKey())
                : (Object) Math.round(goal.target());
        return Component.translatable(goal.kind().key(), target);
    }

    /** The current value as text, in the goal's unit. */
    public static String value(Goal goal, double value) {
        return goal.kind() == Goal.Kind.ROOM
                ? Component.translatable(CertificationTier.ofLevel((int) value).translationKey()).getString()
                : String.valueOf(Math.round(Math.floor(value)));
    }
}
