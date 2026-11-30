package de.f4ked.data_center_addon.mixin;

import com.example.datacenter.hosting.HostingModeRates;
import com.example.datacenter.hosting.HostingProduct;
import de.f4ked.data_center_addon.Config;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.time.LocalDate;

/**
 * Shared hosting in the add-on's balance:
 * <ul>
 *   <li>A shared web or mail customer leaves {@link Config#sharedNetShare()} of the price as profit instead of
 *       Data Center's 10 % (web) and 15 % (mail).</li>
 *   <li>A shared customer needs {@link Config#sharedResourceNeed()} times Data Center's compute, RAM and disk,
 *       so a growing company needs more than one server for a whole market.</li>
 * </ul>
 * The hosting rack, the shop's capacity figures and the pre-built servers all read these methods.
 */
@Mixin(value = HostingModeRates.class, remap = false)
public abstract class HostingModeRatesMixin {
    @Inject(method = "sharedNetPerAccount", at = @At("RETURN"), cancellable = true, require = 0)
    private static void data_center_addon$sharedNet(LocalDate date, CallbackInfoReturnable<Double> cir) {
        cir.setReturnValue(cir.getReturnValue() * Config.sharedNetShare() / HostingModeRates.SHARED_NET_SHARE);
    }

    @Inject(method = "unitNet", at = @At("RETURN"), cancellable = true, require = 0)
    private static void data_center_addon$mailNet(HostingProduct product, LocalDate date, CallbackInfoReturnable<Double> cir) {
        if (product == HostingProduct.SHARED_MAIL) {
            cir.setReturnValue(cir.getReturnValue() * Config.sharedNetShare() / HostingModeRates.MAIL_NET_SHARE);
        }
    }

    @Inject(method = "sharedCapacity", at = @At("RETURN"), cancellable = true, require = 0)
    private static void data_center_addon$sharedNeed(LocalDate date, double compute, double ramMb, double diskGb,
                                                     CallbackInfoReturnable<Double> cir) {
        cir.setReturnValue(cir.getReturnValue() / Config.sharedResourceNeed());
    }
}
