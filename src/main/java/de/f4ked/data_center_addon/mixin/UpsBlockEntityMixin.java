package de.f4ked.data_center_addon.mixin;

import com.example.datacenter.api.DataCenterApi;
import com.example.datacenter.power.UpsBlockEntity;
import de.f4ked.data_center_addon.progression.SiteCensus;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

/** A UPS cabinet reports itself to the {@link SiteCensus} about once a second, for the stage goals. Only reads. */
@Mixin(value = UpsBlockEntity.class, remap = false)
public abstract class UpsBlockEntityMixin {
    @Inject(method = "serverTick", at = @At("HEAD"), require = 0)
    private void data_center_addon$census(Level level, BlockPos pos, BlockState state, CallbackInfo ci) {
        if (level instanceof ServerLevel server && SiteCensus.due(level, pos)) {
            UUID owner = DataCenterApi.accountAt(server, pos);
            if (owner != null) {
                SiteCensus.ups(owner, level, pos);
            }
        }
    }
}
