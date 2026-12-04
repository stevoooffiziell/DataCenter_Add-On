package de.f4ked.data_center_addon.client.center;

import de.f4ked.data_center_addon.progression.Unlocks;

import java.util.Locale;

/**
 * The areas of the Control Center, in the order of its navigation. An area of a later expansion stage is
 * shown greyed out with its condition instead of missing.
 */
enum Nav {
    OVERVIEW(1),
    CUSTOMERS(1),
    INFRASTRUCTURE(1),
    AI(Unlocks.Feature.AI.stage),
    INDUSTRY(Unlocks.Feature.INDUSTRY.stage),
    COMPANY(1),
    NOTICES(1);

    /** The expansion stage the area opens at. */
    final int stage;

    Nav(int stage) {
        this.stage = stage;
    }

    String key() {
        return "data_center_addon.center.nav." + name().toLowerCase(Locale.ROOT);
    }

    boolean locked(int companyStage) {
        return companyStage < stage;
    }
}
