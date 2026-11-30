package de.f4ked.data_center_addon.mixin;

import com.example.datacenter.software.OperatingSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.time.LocalDate;

/**
 * Data Center offers its early operating systems (before 2009) only in worlds that start before 2009. For
 * the hypervisors that leaves worlds starting in 2009 without any until Windows Server 2008 (October 2009),
 * although VPS hosting is sold from 2002 and VMware ESX, Virtuozzo, Xen and OpenVZ were what VPS ran on
 * then. The add-on offers these in every world while they are released and still supported.
 */
@Mixin(value = OperatingSystem.class, remap = false)
public abstract class OperatingSystemMixin {
    @Inject(method = "offered", at = @At("HEAD"), cancellable = true, require = 0)
    private void data_center_addon$earlyHypervisors(LocalDate date, LocalDate worldStart, CallbackInfoReturnable<Boolean> cir) {
        OperatingSystem self = (OperatingSystem) (Object) this;
        if (self.isHypervisor() && self.isBeforeCryptoEra() && self.releasedOn(date) && self.yearsUnsupported(date) <= 0) {
            cir.setReturnValue(true);
        }
    }
}
