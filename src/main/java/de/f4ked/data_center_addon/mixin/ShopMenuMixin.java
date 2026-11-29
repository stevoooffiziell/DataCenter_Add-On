package de.f4ked.data_center_addon.mixin;

import com.example.datacenter.mining.MiningEra;
import com.example.datacenter.shop.ShopCatalog;
import com.example.datacenter.shop.ShopEntry;
import com.example.datacenter.shop.ShopMenu;
import de.f4ked.data_center_addon.shop.AddonPrebuilts;
import de.f4ked.data_center_addon.shop.PrebuiltLine;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Optional;

/**
 * Buying the shop's entries that have no part id:
 * <ul>
 *   <li>Data Center buys them by their index in {@link ShopCatalog#entries()} but only accepts indices of
 *       its static entries; the check covers the whole list, so the data-pack lines after them count too
 *       ({@code buy} still checks that the entry is on sale).</li>
 *   <li>The add-on's pre-built servers are bought by their line instead ({@link AddonPrebuilts#buttonId}):
 *       client and server compose them each from the parts they know, and an index into two lists that
 *       differ even slightly would buy another model, which Data Center refuses as replaced. The server
 *       sells the model of the line on sale on its own date.</li>
 * </ul>
 */
@Mixin(value = ShopMenu.class, remap = false)
public abstract class ShopMenuMixin {
    @Shadow
    @Final
    private boolean remote;

    @Shadow
    private boolean buy(Player player, ServerLevel level, ShopEntry entry, boolean bulk) {
        throw new AssertionError();
    }

    @Redirect(method = "clickMenuButton", at = @At(value = "INVOKE",
            target = "Lcom/example/datacenter/shop/ShopCatalog;staticEntries()Ljava/util/List;"), require = 0)
    private List<ShopEntry> data_center_addon$allEntries() {
        return ShopCatalog.entries();
    }

    @Inject(method = "clickMenuButton", at = @At("HEAD"), cancellable = true, require = 0)
    private void data_center_addon$prebuiltByLine(Player player, int id, CallbackInfoReturnable<Boolean> cir) {
        PrebuiltLine line = AddonPrebuilts.lineOfButton(id);
        if (line == null) {
            return;
        }
        if (player.level().isClientSide) {
            cir.setReturnValue(true);
            return;
        }
        if (remote || !(player.level() instanceof ServerLevel level)) {
            cir.setReturnValue(false);
            return;
        }
        boolean bulk = AddonPrebuilts.bulkButton(id);
        Optional<ShopEntry> entry = AddonPrebuilts.onSaleOf(line, MiningEra.currentDate(level));
        // nothing of the line on sale here: let Data Center refuse it as replaced
        ShopEntry target = entry.orElseGet(() -> AddonPrebuilts.anyOf(line));
        cir.setReturnValue(target != null && buy(player, level, target, bulk));
    }
}
