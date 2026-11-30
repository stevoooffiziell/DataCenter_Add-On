package de.f4ked.data_center_addon.mixin;

import com.example.datacenter.client.screen.ShopScreen;
import de.f4ked.data_center_addon.client.ShopWidth;
import com.example.datacenter.shop.ShopCatalog;
import com.example.datacenter.shop.ShopEntry;
import de.f4ked.data_center_addon.shop.AddonPrebuilts;
import de.f4ked.data_center_addon.shop.PrebuiltLine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/**
 * Widens the Shop page with {@link ShopWidth#extra()}: the content width (250) and the widths
 * derived from it (244 chip rows, 242 list rows, 234 wrapped text). In {@code contentClicked} the
 * second 250 is the list height and stays as it is.
 */
@Mixin(value = ShopScreen.class, remap = false)
public abstract class ShopScreenMixin {
    @ModifyConstant(method = {"layoutSearchBox", "renderContent", "renderHoveredRowTooltip", "mouseScrolled"},
            constant = @Constant(intValue = 250), require = 0)
    private int data_center_addon$contentWidth(int width) {
        return width + ShopWidth.extra();
    }

    @ModifyConstant(method = "contentClicked",
            constant = {@Constant(intValue = 250, ordinal = 0), @Constant(intValue = 250, ordinal = 2)},
            require = 0)
    private int data_center_addon$clickWidth(int width) {
        return width + ShopWidth.extra();
    }

    @ModifyConstant(method = {"facilityChipLayout", "tabPad", "sortPad"},
            constant = @Constant(intValue = 244), require = 0)
    private int data_center_addon$chipRowWidth(int width) {
        return width + ShopWidth.extra();
    }

    @ModifyConstant(method = "renderRow", constant = @Constant(intValue = 242), require = 0)
    private int data_center_addon$rowWidth(int width) {
        return width + ShopWidth.extra();
    }

    @ModifyConstant(method = "renderContent", constant = @Constant(intValue = 234), require = 0)
    private int data_center_addon$textWidth(int width) {
        return width + ShopWidth.extra();
    }

    /** Data Center's pre-built tab holds the common tier now, so its label says so. */
    @Redirect(method = {"tabPad", "renderContent", "contentClicked"}, at = @At(value = "INVOKE",
            target = "Lcom/example/datacenter/shop/ShopCategory;getTabKey()Ljava/lang/String;"), require = 0)
    private String data_center_addon$tabKey(com.example.datacenter.shop.ShopCategory category) {
        return category == com.example.datacenter.shop.ShopCategory.PREBUILT
                ? "data_center_addon.shop.tab.prebuilt_common" : category.getTabKey();
    }

    /** The add-on's pre-built servers show in the tab of their tier ({@link AddonPrebuilts#displayCategory}). */
    @Redirect(method = "stockOf", at = @At(value = "INVOKE",
            target = "Lcom/example/datacenter/shop/ShopEntry;category()Lcom/example/datacenter/shop/ShopCategory;"), require = 0)
    private static com.example.datacenter.shop.ShopCategory data_center_addon$tierTabStock(ShopEntry entry) {
        return AddonPrebuilts.displayCategory(entry);
    }

    @Redirect(method = {"computeVisibleEntries", "emptyKey"}, at = @At(value = "INVOKE",
            target = "Lcom/example/datacenter/shop/ShopEntry;category()Lcom/example/datacenter/shop/ShopCategory;"), require = 0)
    private com.example.datacenter.shop.ShopCategory data_center_addon$tierTab(ShopEntry entry) {
        return AddonPrebuilts.displayCategory(entry);
    }

    /** The add-on's pre-built servers are bought by their line, not by their index ({@code ShopMenuMixin}). */
    @Redirect(method = "contentClicked", at = @At(value = "INVOKE",
            target = "Lcom/example/datacenter/shop/ShopCatalog;buyButtonId(IZ)I"), require = 0)
    private int data_center_addon$prebuiltButton(int index, boolean bulk) {
        List<ShopEntry> entries = ShopCatalog.entries();
        if (index >= 0 && index < entries.size()) {
            PrebuiltLine line = AddonPrebuilts.lineOf(entries.get(index));
            if (line != null) {
                return AddonPrebuilts.buttonId(line, bulk);
            }
        }
        return ShopCatalog.buyButtonId(index, bulk);
    }
}
