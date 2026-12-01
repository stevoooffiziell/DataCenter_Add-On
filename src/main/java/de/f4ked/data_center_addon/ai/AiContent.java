package de.f4ked.data_center_addon.ai;

import com.example.datacenter.mining.MiningEra;
import com.example.datacenter.shop.ShopCatalog;
import com.example.datacenter.shop.ShopCategory;
import com.example.datacenter.shop.ShopEntry;
import de.f4ked.data_center_addon.Data_center_addon;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Block, block entity, item, menu and Shop entry of the AI Manager. */
public final class AiContent {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Data_center_addon.MODID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Data_center_addon.MODID);

    public static final DeferredBlock<AiManagerBlock> MANAGER = Data_center_addon.BLOCKS.registerBlock(
            "ai_manager", AiManagerBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(2.0f, 6.0f)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()
                    .noOcclusion());
    public static final DeferredItem<BlockItem> MANAGER_ITEM = Data_center_addon.ITEMS.registerSimpleBlockItem(MANAGER);

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AiManagerBlockEntity>> MANAGER_ENTITY =
            BLOCK_ENTITIES.register("ai_manager", () -> BlockEntityType.Builder.of(AiManagerBlockEntity::new, MANAGER.get()).build(null));

    public static final DeferredHolder<MenuType<?>, MenuType<AiManagerMenu>> MENU = MENUS.register("ai_manager",
            () -> IMenuTypeExtension.create((id, inventory, buf) -> new AiManagerMenu(id, inventory, buf.readBlockPos())));

    /** Shop price of the AI Manager in US cents. */
    private static final long PRICE_CENTS = 3_000_00L;

    private AiContent() {
    }

    public static void register(IEventBus modEventBus) {
        BLOCK_ENTITIES.register(modEventBus);
        MENUS.register(modEventBus);
        ShopCatalog.register(new ShopEntry(ShopCategory.INFRASTRUCTURE, () -> new ItemStack(MANAGER_ITEM.get()),
                PRICE_CENTS, MiningEra.FROM_WORLD_START));
    }
}
