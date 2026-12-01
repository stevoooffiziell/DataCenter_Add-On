package de.f4ked.data_center_addon.mixin;

import com.example.datacenter.shop.ShopCategory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Arrays;

/**
 * Adds the add-on's shop categories to Data Center's: {@code FLUX} and {@code POWAH}, the partner tabs of
 * Flux Networks and Powah, and the tabs of the pre-built tiers uncommon to legendary
 * ({@link de.f4ked.data_center_addon.shop.AddonCategories}). Data Center never switches over the categories,
 * so constants at the end are safe. The pre-built servers themselves stay in {@code PREBUILT} (prices,
 * buying and licences key on it); only the shop screen sorts them into the tier tabs.
 */
@Mixin(value = ShopCategory.class, remap = false)
public abstract class ShopCategoryMixin {
    @Shadow
    @Final
    @Mutable
    private static ShopCategory[] $VALUES;

    @Invoker("<init>")
    private static ShopCategory data_center_addon$create(String name, int ordinal, String translationKey, boolean vendor) {
        throw new AssertionError();
    }

    @Inject(method = "<clinit>", at = @At("TAIL"))
    private static void data_center_addon$addCategories(CallbackInfo ci) {
        String[] tiers = de.f4ked.data_center_addon.shop.AddonCategories.PREBUILT_TIERS;
        ShopCategory[] values = Arrays.copyOf($VALUES, $VALUES.length + 2 + tiers.length);
        int i = $VALUES.length;
        values[i] = data_center_addon$create("FLUX", i, "shop.vendor.flux", true);
        for (String tier : tiers) {
            i++;
            values[i] = data_center_addon$create(tier, i, "shop.category." + tier.toLowerCase(java.util.Locale.ROOT), false);
        }
        // added after the tiers, so the earlier constants keep their ordinals
        i++;
        values[i] = data_center_addon$create("POWAH", i, "shop.vendor.powah", true);
        $VALUES = values;
    }
}
