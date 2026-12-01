package de.f4ked.data_center_addon.shop;

import com.example.datacenter.mining.MiningEra;
import com.example.datacenter.registry.ModBlocks;
import com.example.datacenter.shop.ShopCatalog;
import com.example.datacenter.shop.ShopCategory;
import com.example.datacenter.shop.ShopEntry;
import de.f4ked.data_center_addon.Config;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Shop entries beyond Data Center's own range:
 * <ul>
 *   <li>The bigger Mekanism energy cubes and the parts of the induction matrix (Data Center only sells
 *       the basic energy cube). They show only with Mekanism installed.</li>
 *   <li>Every Mekanism transport tier, which Data Center only shows with its arcade catalog
 *       ({@link Config#mekanismTiers()}, {@code ShopCatalogMixin}).</li>
 *   <li>The AC Indoor and Outdoor Unit ({@link Config#acUnits()}) and the Room Fan ({@link Config#roomFan()}),
 *       which Data Center retired from the shop and which have no recipe.</li>
 *   <li>The devices of Flux Networks, for wireless power from the generators to the server rooms: Flux Plug
 *       and Point, Controller, the three Flux Storages and the Configurator. In their own partner tab
 *       ({@link AddonCategories#flux()}), which only shows with Flux Networks installed.</li>
 *   <li>Powah's generators, reactors, cells and cables, with lava, clay and uraninite, in the Powah tab
 *       ({@link PowahShop}).</li>
 * </ul>
 */
public final class ShopExtras {
    /** Mekanism items and their prices in US cents (Data Center sells the basic energy cube for $20). */
    private static final String[] MEKANISM_ITEMS = {
            "advanced_energy_cube", "elite_energy_cube", "ultimate_energy_cube",
            "induction_casing", "induction_port",
            "basic_induction_cell", "basic_induction_provider",
            "advanced_induction_cell", "advanced_induction_provider"};
    private static final long[] MEKANISM_PRICES = {
            20_000L, 80_000L, 320_000L,
            5_000L, 25_000L,
            150_000L, 100_000L,
            600_000L, 400_000L};

    /**
     * Flux Networks items and their base prices in US cents (a Flux Plug or Point moves 800,000 FE/t). These are
     * the prices up to the end of 2008; from then on they rise every year ({@link FluxPricing}).
     */
    private static final String[] FLUX_ITEMS = {
            "flux_plug", "flux_point", "flux_controller",
            "basic_flux_storage", "herculean_flux_storage", "gargantuan_flux_storage",
            "flux_configurator"};
    private static final long[] FLUX_PRICES = {
            250_000L, 250_000L, 750_000L,
            60_000L, 300_000L, 1_500_000L,
            25_000L};

    /** Retired Data Center entries the add-on can sell again, each behind its own config option. */
    private enum Retired { NONE, AC_UNIT, ROOM_FAN }

    private static final Map<ShopEntry, Retired> RETIRED_CACHE = new IdentityHashMap<>();

    private ShopExtras() {
    }

    /** Registers the extra entries; called while the add-on is constructed, like its other shop entries. */
    public static void register() {
        for (int i = 0; i < MEKANISM_ITEMS.length; i++) {
            ShopCatalog.register(new ShopEntry(ShopCategory.MEKANISM, stack("mekanism", MEKANISM_ITEMS[i]),
                    MEKANISM_PRICES[i], MiningEra.FROM_WORLD_START));
        }
        // a partner tab: without Flux Networks its items are empty and the tab hides
        for (int i = 0; i < FLUX_ITEMS.length; i++) {
            ShopCatalog.register(new ShopEntry(AddonCategories.flux(), stack("fluxnetworks", FLUX_ITEMS[i]),
                    FLUX_PRICES[i], MiningEra.FROM_WORLD_START));
        }
        PowahShop.register();
    }

    /** The item of another mod, or nothing while it is missing. */
    private static Supplier<ItemStack> stack(String namespace, String path) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(namespace, path);
        return () -> {
            Item item = BuiltInRegistries.ITEM.get(id);
            return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
        };
    }

    /** Whether an arcade-only entry is sold anyway: the Mekanism transports, with the config on. */
    public static boolean unlocksArcade(ShopEntry entry) {
        return entry.category() == ShopCategory.MEKANISM && Config.mekanismTiers();
    }

    /**
     * Whether a retired entry is sold anyway: the split air conditioning units and the Room Fan, each with its
     * config on.
     */
    public static boolean unretires(ShopEntry entry) {
        if (entry.category() != ShopCategory.INFRASTRUCTURE) {
            return false;
        }
        Retired kind;
        synchronized (RETIRED_CACHE) {
            kind = RETIRED_CACHE.computeIfAbsent(entry, e -> {
                Item item = e.createStack().getItem();
                if (item == ModBlocks.AC_INDOOR_UNIT.get().asItem() || item == ModBlocks.AC_OUTDOOR_UNIT.get().asItem()) {
                    return Retired.AC_UNIT;
                }
                return item == ModBlocks.ROOM_FAN.get().asItem() ? Retired.ROOM_FAN : Retired.NONE;
            });
        }
        return switch (kind) {
            case AC_UNIT -> Config.acUnits();
            case ROOM_FAN -> Config.roomFan();
            case NONE -> false;
        };
    }
}
