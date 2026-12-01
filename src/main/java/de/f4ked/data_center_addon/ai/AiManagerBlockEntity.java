package de.f4ked.data_center_addon.ai;

import com.example.datacenter.api.DataCenterApi;
import com.example.datacenter.net.NetLink;
import com.example.datacenter.net.NetMachine;
import com.example.datacenter.wallet.MachineOwner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The AI Manager on the compute network: it takes the accelerator compute of the AI Racks it is cabled to
 * (as much as its account's jobs want) and hands it to {@link AiService}.
 */
public class AiManagerBlockEntity extends BlockEntity implements NetMachine {
    private final MachineOwner owner = new MachineOwner();
    private final NetLink link;
    @Nullable
    private UUID account;

    public AiManagerBlockEntity(BlockPos pos, BlockState state) {
        super(AiContent.MANAGER_ENTITY.get(), pos, state);
        this.link = NetLink.acceleratorConsumer(this, owner, () -> account == null ? 0 : AiService.demand(account), host -> true);
    }

    @Override
    public NetLink netLink() {
        return link;
    }

    @Override
    public MachineOwner netMachineOwner() {
        return owner;
    }

    /** Whether anything on the cable delivers accelerator compute to this manager. */
    public boolean connected() {
        return link.connected() && link.acceleratorEligible() > 0;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        link.onLoad();
    }

    @Override
    public void setRemoved() {
        link.onRemoved();
        super.setRemoved();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, AiManagerBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (be.account == null && be.owner.id() != null) {
            be.account = DataCenterApi.accountOf(serverLevel, be.owner.id());
        }
        be.link.refresh();
        if (be.account != null) {
            AiService.supply(be.account, be.link.granted());
        }
    }

    /** The owner's account, once known. */
    @Nullable
    public UUID account() {
        return account;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        owner.save(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        owner.load(tag);
        account = null;
    }
}
