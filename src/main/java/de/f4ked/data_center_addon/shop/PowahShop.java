package de.f4ked.data_center_addon.shop;

import com.example.datacenter.ConfigSync;
import com.example.datacenter.mining.MiningEra;
import com.example.datacenter.shop.ShopCatalog;
import com.example.datacenter.shop.ShopEntry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;

import java.time.LocalDate;
import java.util.function.Supplier;

/**
 * The partner tab of Powah ({@link AddonCategories#powah()}): power for the server rooms without dozens of wind
 * generators. Only shows with Powah installed.
 * <ul>
 *   <li>The generators, reactor blocks, energy cells and cables of every tier. A tier is sold from a date, so
 *       stronger power comes with the calendar like stronger hardware: Starter and Basic from the world's start,
 *       Hardened from 2002, Blazing 2006, Niotic 2010, Spirited 2015, Nitro 2020.</li>
 *   <li>What they burn and what is hard to come by on a SkyBlock island: lava (Magmator, Thermo Generator),
 *       uraninite (Reactor) and clay (Dielectric Paste).</li>
 * </ul>
 * Prices follow the output at Powah's default config: about $4 per FE/t for the fuel generators, $10 for the
 * Solar Panel (its power is free) and $3 for a whole Reactor (36 blocks). They stay at the base price; Data
 * Center's global price multiplier applies, and they are not written down like computer parts.
 */
public final class PowahShop {
    private static final String MOD = "powah";
    private static final String[] TIERS = {"starter", "basic", "hardened", "blazing", "niotic", "spirited", "nitro"};
    private static final LocalDate[] TIER_DATES = {MiningEra.FROM_WORLD_START, MiningEra.FROM_WORLD_START,
            LocalDate.of(2002, 1, 1), LocalDate.of(2006, 1, 1), LocalDate.of(2010, 1, 1), LocalDate.of(2015, 1, 1),
            LocalDate.of(2020, 1, 1)};
    /** Powah's default output in FE/t by tier: fuel generators, Solar Panel, a whole Reactor. */
    private static final long[] ACTIVE_FE = {20, 80, 200, 800, 2_000, 8_000, 40_000};
    private static final long[] SOLAR_FE = {20, 60, 100, 200, 400, 800, 2_000};
    private static final long[] REACTOR_FE = {250, 1_000, 2_500, 10_000, 25_000, 100_000, 500_000};
    /** Blocks of one Reactor (3 × 4 × 3). */
    private static final int REACTOR_BLOCKS = 36;
    /** US cents per FE/t. */
    private static final long ACTIVE_CENTS = 400, SOLAR_CENTS = 1_000, REACTOR_CENTS = 300;
    /** Energy cells and cables by tier, in US cents. */
    private static final long[] CELL_PRICES = {5_000, 20_000, 50_000, 200_000, 500_000, 2_000_000, 10_000_000};
    private static final long[] CABLE_PRICES = {200, 800, 2_000, 8_000, 20_000, 80_000, 400_000};

    private PowahShop() {
    }

    /** Registers the tab's entries; called while the add-on is constructed, like its other shop entries. */
    public static void register() {
        for (int t = 0; t < TIERS.length; t++) {
            String tier = TIERS[t];
            LocalDate from = TIER_DATES[t];
            add(powah("magmator_" + tier), ACTIVE_FE[t] * ACTIVE_CENTS, from);
            add(powah("thermo_generator_" + tier), ACTIVE_FE[t] * ACTIVE_CENTS, from);
            add(powah("furnator_" + tier), ACTIVE_FE[t] * ACTIVE_CENTS, from);
            add(powah("solar_panel_" + tier), SOLAR_FE[t] * SOLAR_CENTS, from);
            add(powah("reactor_" + tier), Math.round(REACTOR_FE[t] * REACTOR_CENTS / (double) REACTOR_BLOCKS), from);
            add(powah("energy_cell_" + tier), CELL_PRICES[t], from);
            add(powah("energy_cable_" + tier), CABLE_PRICES[t], from);
        }
        add(withPowah(Items.LAVA_BUCKET), 200, MiningEra.FROM_WORLD_START);
        add(withPowah(Items.CLAY_BALL), 50, MiningEra.FROM_WORLD_START);
        add(powah("uraninite"), 2_000, MiningEra.FROM_WORLD_START);
    }

    private static void add(Supplier<ItemStack> stack, long cents, LocalDate from) {
        ShopCatalog.register(new ShopEntry(AddonCategories.powah(), stack, cents, from));
    }

    /** Whether the entry is one of the Powah tab's. */
    public static boolean owns(ShopEntry entry) {
        return entry.category() == AddonCategories.powah();
    }

    /** Today's price of a Powah entry: the base price with Data Center's multiplier. */
    public static long priceUsdCents(ShopEntry entry) {
        return Math.max(1L, Math.round(entry.priceUsdCents() * ConfigSync.priceMultiplier()));
    }

    /** A Powah item, or nothing while Powah is missing. */
    private static Supplier<ItemStack> powah(String path) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(MOD, path);
        return () -> {
            Item item = BuiltInRegistries.ITEM.get(id);
            return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
        };
    }

    /** A vanilla item sold in the tab, so only while Powah is installed (the tab hides without it). */
    private static Supplier<ItemStack> withPowah(Item item) {
        return () -> ModList.get().isLoaded(MOD) ? new ItemStack(item) : ItemStack.EMPTY;
    }
}
