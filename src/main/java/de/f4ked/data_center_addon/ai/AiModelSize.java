package de.f4ked.data_center_addon.ai;

import java.util.Locale;

/**
 * Sizes of the account's own AI models, in accelerator cards of the day ({@link AiMarket#referenceCompute}):
 * a model trains on that many cards and then serves its API on half of them.
 *
 * @param cards    cards of the day the training keeps busy
 * @param research level of {@link de.f4ked.data_center_addon.progression.Research#AI_MODEL_SIZE} it needs
 */
public enum AiModelSize {
    SMALL(4, 0),
    MEDIUM(12, 1),
    LARGE(32, 2);

    private static final AiModelSize[] VALUES = values();

    public final int cards;
    public final int research;

    AiModelSize(int cards, int research) {
        this.cards = cards;
        this.research = research;
    }

    public static AiModelSize of(int ordinal) {
        return VALUES[Math.max(0, Math.min(VALUES.length - 1, ordinal))];
    }

    public String key() {
        return "data_center_addon.ai.model.size." + name().toLowerCase(Locale.ROOT);
    }
}
