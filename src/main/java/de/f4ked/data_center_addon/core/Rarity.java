package de.f4ked.data_center_addon.core;

import java.util.Locale;

/** How rare and valuable something is: offers, contracts and pre-built servers share these five grades. */
public enum Rarity {
    COMMON(0xC6C6C6),
    UNCOMMON(0x62D96B),
    RARE(0x4FA3FF),
    EPIC(0xBF73FF),
    LEGENDARY(0xFFAE3D);

    private static final Rarity[] VALUES = values();

    /** Text colour, as RGB. */
    public final int color;

    Rarity(int color) {
        this.color = color;
    }

    public String translationKey() {
        return "data_center_addon.tier." + name().toLowerCase(Locale.ROOT);
    }

    public static Rarity of(int ordinal) {
        return VALUES[Math.max(0, Math.min(VALUES.length - 1, ordinal))];
    }
}
