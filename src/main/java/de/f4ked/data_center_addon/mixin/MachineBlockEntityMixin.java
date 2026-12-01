package de.f4ked.data_center_addon.mixin;

import com.example.datacenter.api.DataCenterApi;
import com.example.datacenter.certification.CertificationRegistry;
import com.example.datacenter.machine.MachineBlockEntity;
import com.example.datacenter.rack.AiRackBlock;
import de.f4ked.data_center_addon.ai.AiPods;
import de.f4ked.data_center_addon.progression.SiteCensus;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

/**
 * Every Data Center machine (Rack, Hosting Rack, Mining Rig and the rest) reports itself to the
 * {@link SiteCensus} about once a second: whether it runs, the certification of its room, a cold plate, and
 * for AI Racks whether they are part of an AI Pod. The stage goals count from there. This hook only reads.
 */
@Mixin(value = MachineBlockEntity.class, remap = false)
public abstract class MachineBlockEntityMixin {
    @Inject(method = "serverTick", at = @At("TAIL"), require = 0)
    private void data_center_addon$census(CallbackInfo ci) {
        MachineBlockEntity machine = (MachineBlockEntity) (Object) this;
        if (!(machine.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockPos pos = machine.getBlockPos();
        if (!SiteCensus.due(level, pos)) {
            return;
        }
        UUID owner = DataCenterApi.accountAt(level, pos);
        if (owner == null) {
            return;
        }
        BlockState state = machine.getBlockState();
        boolean running = machine.getLastPowerDemand() > 0 && !machine.isFaulted();
        boolean pod = state.getBlock() instanceof AiRackBlock && AiPods.inPod(level, pos, state);
        SiteCensus.machine(owner, level, pos, running, CertificationRegistry.tierFor(level, machine.getThermal()),
                machine.hasColdPlate(), pod);
    }
}
