package de.f4ked.data_center_addon.mixin;

import com.example.datacenter.api.DataCenterApi;
import com.example.datacenter.component.StorageSpec;
import com.example.datacenter.hosting.HostingRackBlockEntity;
import com.example.datacenter.hosting.HostingReputation;
import com.example.datacenter.wallet.Wallet;
import de.f4ked.data_center_addon.economy.Bookkeeping;
import de.f4ked.data_center_addon.economy.Item;
import de.f4ked.data_center_addon.part.HostingStorageBoost;
import de.f4ked.data_center_addon.progression.Research;
import de.f4ked.data_center_addon.progression.ResearchService;
import de.f4ked.data_center_addon.progression.RufService;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.UUID;

/**
 * Hooks into the Hosting Rack's {@code runLoadout}, which runs once per tick while the rack works:
 * <ul>
 *   <li>It reads the capacity of every storage part of its servers: once for the storage rent (dedicated mode)
 *       and once for the shared capacity pool. Both reads go through {@link HostingStorageBoost}, which raises the
 *       capacity of the add-on's storage parts (more with the owner's Storage Density research).</li>
 *   <li>Its service of the tick (places served and down) goes to the one Ruf ({@link RufService}) instead of
 *       Data Center's reputation points; so does a crash from heat. Data Center's points are set from the Ruf.</li>
 *   <li>The rent it pays out is booked on its company's monthly statement ({@link Bookkeeping}).</li>
 * </ul>
 * {@code require = 0}: if a Data Center update changes this method, the hooks stop and Data Center's own
 * reputation applies again.
 */
@Mixin(value = HostingRackBlockEntity.class, remap = false)
public abstract class HostingRackBlockEntityMixin {
    @Redirect(
            method = "runLoadout",
            at = @At(value = "INVOKE", target = "Lcom/example/datacenter/component/StorageSpec;getCapacityGb()J"),
            require = 0)
    private long data_center_addon$boostHostedStorage(StorageSpec spec) {
        HostingRackBlockEntity rack = (HostingRackBlockEntity) (Object) this;
        int level = rack.getLevel() == null ? 0 : ResearchService.levelAt(rack.getLevel(), rack.getBlockPos(), Research.STORAGE_DENSITY);
        return HostingStorageBoost.capacityGb(spec, Research.STORAGE_DENSITY.factor(level));
    }

    /** Shared hosting, VPS and colocation: customers served and down this tick. */
    @Redirect(
            method = "runLoadout",
            at = @At(value = "INVOKE",
                    target = "Lcom/example/datacenter/hosting/HostingReputation;recordService(Lnet/minecraft/server/MinecraftServer;DZIDD)V"),
            require = 0)
    private void data_center_addon$sharedService(HostingReputation reputation, MinecraftServer server, double earning,
                                                 boolean throttled, int certification, double down, double overloaded) {
        RufService.service(data_center_addon$owner(), earning, down);
    }

    /** Dedicated servers: bays earning and bays down this tick. */
    @Redirect(
            method = "runLoadout",
            at = @At(value = "INVOKE",
                    target = "Lcom/example/datacenter/hosting/HostingReputation;recordService(Lnet/minecraft/server/MinecraftServer;IZII)V"),
            require = 0)
    private void data_center_addon$dedicatedService(HostingReputation reputation, MinecraftServer server, int earningBays,
                                                    boolean throttled, int certification, int downBays) {
        RufService.service(data_center_addon$owner(), earningBays, downBays);
    }

    /** A crash from heat (only in the standard and realistic game modes). */
    @Redirect(
            method = "runLoadout",
            at = @At(value = "INVOKE",
                    target = "Lcom/example/datacenter/hosting/HostingReputation;recordCrash(Lnet/minecraft/server/MinecraftServer;)V"),
            require = 0)
    private void data_center_addon$crash(HostingReputation reputation, MinecraftServer server) {
        HostingRackBlockEntity rack = (HostingRackBlockEntity) (Object) this;
        if (rack.getLevel() instanceof ServerLevel level) {
            RufService.crash(level, rack.getBlockPos(), data_center_addon$owner());
        }
    }

    /** The rent of the tick: paid as before, and booked as hosting income. */
    @Redirect(
            method = "runLoadout",
            at = @At(value = "INVOKE", target = "Lcom/example/datacenter/wallet/Wallet;addUsdCents(J)V"),
            require = 0)
    private void data_center_addon$bookRent(Wallet wallet, long cents) {
        wallet.addUsdCents(cents);
        HostingRackBlockEntity rack = (HostingRackBlockEntity) (Object) this;
        if (cents != 0 && rack.getLevel() instanceof ServerLevel level) {
            Bookkeeping.record(level, data_center_addon$owner(), Item.HOSTING, cents);
        }
    }

    /** The rack's company, looked up once every few seconds. */
    @Unique
    @Nullable
    private UUID data_center_addon$cachedOwner;
    @Unique
    private long data_center_addon$ownerUntil = Long.MIN_VALUE;

    @Unique
    @Nullable
    private UUID data_center_addon$owner() {
        HostingRackBlockEntity rack = (HostingRackBlockEntity) (Object) this;
        if (!(rack.getLevel() instanceof ServerLevel level)) {
            return null;
        }
        long now = level.getGameTime();
        if (now >= data_center_addon$ownerUntil) {
            data_center_addon$cachedOwner = DataCenterApi.accountAt(level, rack.getBlockPos());
            data_center_addon$ownerUntil = now + 100;
        }
        return data_center_addon$cachedOwner;
    }
}
