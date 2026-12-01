package de.f4ked.data_center_addon.ai;

import com.example.datacenter.api.DataCenterApi;
import com.example.datacenter.net.NetLink;
import com.mojang.serialization.MapCodec;
import de.f4ked.data_center_addon.progression.Unlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** The AI Manager ({@link AiManagerBlockEntity}): a dashboard for the AI jobs of its owner's account. */
public class AiManagerBlock extends BaseEntityBlock {
    public static final MapCodec<AiManagerBlock> CODEC = simpleCodec(AiManagerBlock::new);
    private static final VoxelShape SHAPE_NS = Block.box(1, 0, 4, 15, 16, 12);
    private static final VoxelShape SHAPE_EW = Block.box(4, 0, 1, 12, 16, 15);

    public AiManagerBlock(Properties properties) {
        super(properties);
        registerDefaultState(this.stateDefinition.any().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HorizontalDirectionalBlock.FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(HorizontalDirectionalBlock.FACING).getAxis() == Direction.Axis.Z ? SHAPE_NS : SHAPE_EW;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AiManagerBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, AiContent.MANAGER_ENTITY.get(), AiManagerBlockEntity::serverTick);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer != null) {
            NetLink.placedBy(level, pos, placer);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (Unlocks.denied(player, Unlocks.Feature.AI)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof AiManagerBlockEntity be) {
            if (be.netMachineOwner().id() == null) {
                be.netMachineOwner().claimIfUnowned(player);
            }
            if (!be.netMachineOwner().mayControlOrTell(level, player)) {
                return InteractionResult.CONSUME;
            }
            serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, p) -> new AiManagerMenu(id, inventory, pos),
                    Component.translatable("block.data_center_addon.ai_manager")), buf -> buf.writeBlockPos(pos));
            AiPayloads.sendSnapshot(serverPlayer, serverLevel, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** The account whose jobs a manager shows: its owner's, else the player's. */
    static java.util.UUID accountFor(ServerLevel level, BlockPos pos, Player player) {
        if (level.getBlockEntity(pos) instanceof AiManagerBlockEntity be && be.account() != null) {
            return be.account();
        }
        return DataCenterApi.accountOf(level, player.getUUID());
    }
}
