package de.f4ked.data_center_addon.mixin;

import com.example.datacenter.api.DataCenterApi;
import com.example.datacenter.power.GridConnectionBlockEntity;
import com.example.datacenter.wallet.Wallet;
import de.f4ked.data_center_addon.economy.Bookkeeping;
import de.f4ked.data_center_addon.economy.Item;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The power bill of a Grid Connection: paid as before, and booked on its company's monthly statement
 * ({@link Bookkeeping}). {@code require = 0}: if a Data Center update changes the method, the bill lands in the
 * statement's "other" line instead.
 */
@Mixin(value = GridConnectionBlockEntity.class, remap = false)
public abstract class GridConnectionBlockEntityMixin {
    @Redirect(
            method = "serverTick",
            at = @At(value = "INVOKE", target = "Lcom/example/datacenter/wallet/Wallet;trySpendUsdCents(J)Z"),
            require = 0)
    private boolean data_center_addon$bookPower(Wallet wallet, long cents) {
        boolean paid = wallet.trySpendUsdCents(cents);
        GridConnectionBlockEntity grid = (GridConnectionBlockEntity) (Object) this;
        if (paid && cents != 0 && grid.getLevel() instanceof ServerLevel level) {
            Bookkeeping.record(level, DataCenterApi.accountAt(level, grid.getBlockPos()), Item.POWER, -cents);
        }
        return paid;
    }
}
