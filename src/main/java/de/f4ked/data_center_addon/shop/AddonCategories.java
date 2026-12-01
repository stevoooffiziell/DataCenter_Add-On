package de.f4ked.data_center_addon.shop;

import com.example.datacenter.shop.ShopCategory;

/**
 * The shop categories the add-on adds to Data Center's ({@code ShopCategoryMixin}, {@code ShopGroupMixin}).
 */
public final class AddonCategories {
    private static ShopCategory flux;
    private static ShopCategory powah;
    private static ShopCategory[] prebuilt;
    /** The names of the pre-built tiers' tabs after the common one (Data Center's own PREBUILT). */
    public static final String[] PREBUILT_TIERS = {"PREBUILT_UNCOMMON", "PREBUILT_RARE", "PREBUILT_EPIC", "PREBUILT_LEGENDARY"};

    private AddonCategories() {
    }

    /** The partner tab of Flux Networks; like every partner tab it only shows with the mod installed. */
    public static ShopCategory flux() {
        if (flux == null) {
            flux = ShopCategory.valueOf("FLUX");
        }
        return flux;
    }

    /** The partner tab of Powah; like every partner tab it only shows with the mod installed. */
    public static ShopCategory powah() {
        if (powah == null) {
            powah = ShopCategory.valueOf("POWAH");
        }
        return powah;
    }

    /** The pre-built tab of a tier: 0 is Data Center's own, 1 to 4 the add-on's. */
    public static ShopCategory prebuilt(int tier) {
        if (prebuilt == null) {
            ShopCategory[] tabs = new ShopCategory[PREBUILT_TIERS.length + 1];
            tabs[0] = ShopCategory.PREBUILT;
            for (int i = 0; i < PREBUILT_TIERS.length; i++) {
                tabs[i + 1] = ShopCategory.valueOf(PREBUILT_TIERS[i]);
            }
            prebuilt = tabs;
        }
        return prebuilt[Math.max(0, Math.min(prebuilt.length - 1, tier))];
    }
}
