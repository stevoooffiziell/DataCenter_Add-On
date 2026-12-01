package de.f4ked.data_center_addon.mixin;

import com.example.datacenter.Config;
import de.f4ked.data_center_addon.hosting.GamePace;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A new default for Data Center's {@code calendar.fictionalDaysPerMcDay}: {@link GamePace#DEFAULT_PACE}
 * (one Minecraft day is one month) instead of 12. Only a config file written from now on gets it; an
 * existing file keeps its value, because changing the pace of a running world moves its date (Data Center
 * computes the date from the world's time and the pace).
 * <p>
 * {@code require = 0}: if a Data Center update changes its config, the old default stays.
 */
@Mixin(value = Config.class, remap = false)
public abstract class CalendarPaceMixin {
    @Redirect(method = "<clinit>", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/common/ModConfigSpec$Builder;defineInRange(Ljava/lang/String;III)Lnet/neoforged/neoforge/common/ModConfigSpec$IntValue;"))
    private static ModConfigSpec.IntValue data_center_addon$pace(ModConfigSpec.Builder builder, String path, int defaultValue,
                                                                 int min, int max) {
        if ("calendar.fictionalDaysPerMcDay".equals(path)) {
            defaultValue = Math.max(min, Math.min(max, GamePace.DEFAULT_PACE));
        }
        return builder.defineInRange(path, defaultValue, min, max);
    }
}
