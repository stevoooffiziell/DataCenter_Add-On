package de.f4ked.data_center_addon.center;

import com.example.datacenter.mining.MiningEra;
import com.example.datacenter.shop.ShopCatalog;
import com.example.datacenter.shop.ShopCategory;
import com.example.datacenter.shop.ShopEntry;
import de.f4ked.data_center_addon.Data_center_addon;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Block, item and Shop entry of the Control Center, the one manager of 2.0. Until alpha.4 it is a placeholder.
 * The Hosting Manager of 1.x worlds turns into it.
 */
public final class CenterContent {
    public static final DeferredBlock<ControlCenterBlock> BLOCK = Data_center_addon.BLOCKS.registerBlock(
            "control_center", ControlCenterBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(2.0f, 6.0f)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()
                    .noOcclusion());
    public static final DeferredItem<BlockItem> ITEM = Data_center_addon.ITEMS.registerSimpleBlockItem(BLOCK);

    private static final ResourceLocation OLD_HOSTING_MANAGER =
            ResourceLocation.fromNamespaceAndPath(Data_center_addon.MODID, "hosting_manager");

    /** Shop price of the Control Center in US cents. */
    private static final long PRICE_CENTS = 2_500_00L;

    private CenterContent() {
    }

    public static void register(IEventBus modEventBus) {
        // 1.x worlds: the Hosting Manager becomes the Control Center
        Data_center_addon.BLOCKS.addAlias(OLD_HOSTING_MANAGER, BLOCK.getId());
        Data_center_addon.ITEMS.addAlias(OLD_HOSTING_MANAGER, BLOCK.getId());
        ShopCatalog.register(new ShopEntry(ShopCategory.INFRASTRUCTURE, () -> new ItemStack(ITEM.get()),
                PRICE_CENTS, MiningEra.FROM_WORLD_START));
    }
}
