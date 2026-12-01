package de.f4ked.data_center_addon;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/**
 * Common config, stored in {@code config/data_center_addon-common.toml}. The server's values count; they are
 * sent to the clients ({@link ServerConfigSync}).
 * <p>
 * 2.0 keeps only what a player or a pack would really change: the game mode, prices and speeds, and what
 * the add-on adds or hides. Fine-tuning values of 1.x are constants now. Entries of a 1.x file that no
 * longer exist are dropped when the file is loaded.
 * <p>
 * Part definitions are data-pack registry entries, so changes to the part options only take effect the next
 * time a world is loaded (leave the world and join it again).
 */
public final class Config {
    /** Shop categories whose original Data Center parts are hidden by default when hiding is on. */
    public static final List<String> DEFAULT_HIDDEN_CATEGORIES = List.of(
            "CPU_AMD", "CPU_INTEL", "CPU_SERVER",
            "GPU_NVIDIA", "GPU_AMD", "GPU_DATACENTER", "GPU_MINING",
            "RAM", "STORAGE", "PSU", "MAINBOARD", "MAINBOARD_MINING");

    private static final List<String> ALL_PART_CATEGORIES = List.of(
            "CPU_AMD", "CPU_INTEL", "CPU_SERVER",
            "GPU_NVIDIA", "GPU_AMD", "GPU_DATACENTER", "GPU_MINING",
            "RAM", "STORAGE", "PSU", "MAINBOARD", "MAINBOARD_MINING", "FAN");

    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.EnumValue<Difficulty> DIFFICULTY;
    private static final ModConfigSpec.BooleanValue HIDE_ORIGINAL_PARTS;
    private static final ModConfigSpec.ConfigValue<List<? extends String>> HIDDEN_CATEGORIES;
    private static final ModConfigSpec.DoubleValue HOSTING_STORAGE_BOOST;
    private static final ModConfigSpec.DoubleValue SHARED_NET_SHARE;
    private static final ModConfigSpec.DoubleValue SHARED_RESOURCE_NEED;
    private static final ModConfigSpec.DoubleValue RESEARCH_COST;
    private static final ModConfigSpec.DoubleValue RUNNING_COSTS;
    private static final ModConfigSpec.DoubleValue PURCHASE_PRICES;
    private static final ModConfigSpec.DoubleValue SALES_PRICES;
    private static final ModConfigSpec.DoubleValue MACHINE_SPEED;
    private static final ModConfigSpec.DoubleValue MACHINE_ENERGY;
    private static final ModConfigSpec.DoubleValue HARDWARE_COST;
    private static final ModConfigSpec.BooleanValue MARKET_ENABLED;
    private static final ModConfigSpec.BooleanValue MEKANISM_TIERS;
    private static final ModConfigSpec.BooleanValue AC_UNITS;
    private static final ModConfigSpec.BooleanValue ROOM_FAN;
    private static final ModConfigSpec.IntValue WIND_SPEED_UPGRADES;
    private static final ModConfigSpec.BooleanValue HIDE_ORIGINAL_NETWORK;
    private static final ModConfigSpec.BooleanValue SWITCHES_NEED_POWER;
    private static final ModConfigSpec.BooleanValue CABLE_REACH_LIMITS;
    private static final ModConfigSpec.BooleanValue INSTALL_QUESTS;

    // Fine-tuning of 1.x, now fixed. Checked in play during the beta.
    /** Sales Terminal: dollars (at full price) of one product sold recently until its price is halfway to the floor. */
    private static final double SALES_HALF_LIFE_USD = 5_000;
    /** Sales Terminal: in-game days for the sold amount to fade by half. */
    private static final double SALES_RECOVERY_DAYS = 7.0;
    /** Sales Terminal: lowest share of the price a saturated market still pays. */
    private static final double SALES_DEMAND_FLOOR = 0.3;
    /** Commodity market: what one million bytes of simulation are worth on average, in USD. */
    private static final double MARKET_VALUE_PER_MEGABYTE = 1.0;
    /** Commodity market: how strongly prices move from day to day (0 fixed, 1 normal, 2 wild). */
    private static final double MARKET_VOLATILITY = 1.0;
    /** Commodity market: items of one good sold at its base price until it is halfway to the floor. */
    private static final int MARKET_DEPTH_ITEMS = 256;
    /** Commodity market: in-game days until the saturation of a good has halved. */
    private static final double MARKET_RECOVERY_DAYS = 1.0;
    /** Commodity market: lowest share of the day's price a saturated good still pays. */
    private static final double MARKET_DEMAND_FLOOR = 0.15;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.comment("Game mode: how much goes wrong on its own.").push("difficulty");
        DIFFICULTY = builder
                .comment("RELAXED: nothing breaks or crashes by itself - no part failures or wear, no crashes from heat,",
                        "no random incidents (grid outages, DDoS, seized fans, coolant leaks, tripped power supplies,",
                        "software crashes). Heat still throttles, and missing power is still downtime.",
                        "STANDARD: only what you cause yourself - machines that run too hot crash, and parts wear out",
                        "over the years (faster when hot). No random incidents and no sudden failures.",
                        "REALISTIC: Data Center as its own config sets it (features.incidents and so on).",
                        "Can be changed at any time; the server's setting counts.")
                .defineEnum("mode", Difficulty.RELAXED);
        builder.pop();

        builder.comment("Real computer parts added by this add-on.").push("parts");
        HIDE_ORIGINAL_PARTS = builder
                .comment("Hide Data Center's own (fictional brand) parts from the Shop, so only the real parts",
                        "of this add-on are for sale. Parts you already own keep working.",
                        "Takes effect the next time a world is loaded.")
                .define("hideOriginalParts", false);
        HIDDEN_CATEGORIES = builder
                .comment("Shop categories in which the original parts are hidden when hideOriginalParts is true.",
                        "Fans are kept by default.",
                        "Allowed: " + String.join(", ", ALL_PART_CATEGORIES))
                .defineListAllowEmpty("hiddenCategories", DEFAULT_HIDDEN_CATEGORIES, () -> "CPU_AMD",
                        o -> o instanceof String s && ALL_PART_CATEGORIES.contains(s));
        builder.pop();

        builder.comment("Hosting racks.").push("hosting");
        HOSTING_STORAGE_BOOST = builder
                .comment("Capacity multiplier for this add-on's storage parts while their server runs in a Hosting Rack",
                        "(more storage to rent out in dedicated mode, more shared capacity in shared mode).",
                        "1.0 turns the boost off.")
                .defineInRange("storageBoost", 1.10, 1.0, 2.0);
        SHARED_NET_SHARE = builder
                .comment("Share of a shared web or mail hosting customer's price that is profit (Data Center: 0.10 for web,",
                        "0.15 for mail). Reseller, game, VPS and colocation keep Data Center's values.")
                .defineInRange("sharedNetShare", 0.25, 0.05, 1.0);
        SHARED_RESOURCE_NEED = builder
                .comment("Multiplier for what a shared web, mail or reseller customer needs of a server (compute, RAM and",
                        "disk). 1.0 = Data Center's values, where one server holds a whole market; higher values mean more",
                        "servers for the same customers.")
                .defineInRange("sharedResourceNeed", 3.0, 1.0, 10.0);
        builder.pop();

        builder.comment("The company's books: the monthly statement and the running costs.").push("economy");
        RUNNING_COSTS = builder
                .comment("Multiplier for the running costs the add-on books at the close of each in-world month (staff and",
                        "floor space, growing with the expansion stage; the garage is free). 0 turns them off. Power, the",
                        "technicians and the bank's interest are billed by Data Center and stay as they are.")
                .defineInRange("runningCosts", 1.0, 0.0, 5.0);
        builder.pop();

        builder.comment("AI racks and the AI Manager.").push("ai");
        RESEARCH_COST = builder
                .comment("Multiplier on the money AI research costs (the experience it needs stays the same).")
                .defineInRange("researchCost", 1.0, 0.0, 10.0);
        builder.pop();

        builder.comment("Industry: buying raw materials, processing them in factories and selling the components.").push("industry");
        PURCHASE_PRICES = builder
                .comment("Multiplier for the prices of the raw materials sold by the Purchase Terminal.")
                .defineInRange("purchasePrices", 1.0, 0.1, 10.0);
        SALES_PRICES = builder
                .comment("Multiplier for what the Sales Terminal pays for materials and components.")
                .defineInRange("salesPrices", 1.0, 0.1, 10.0);
        MACHINE_SPEED = builder
                .comment("Speed of the factory machines. 2.0 = twice as fast (and twice the power per tick).")
                .defineInRange("machineSpeed", 1.0, 0.1, 10.0);
        MACHINE_ENERGY = builder
                .comment("Multiplier for the power the factory machines draw.")
                .defineInRange("machineEnergy", 1.0, 0.0, 10.0);
        HARDWARE_COST = builder
                .comment("Hardware Fab: components a part needs, as a multiple of half its Shop price. 1.0 = components",
                        "worth about 50 % of the Shop price, 2.0 = 100 %.")
                .defineInRange("hardwareCost", 1.0, 0.1, 4.0);
        builder.pop();

        builder.comment("The commodity market of the Sales Terminal: it buys everything Data Center's Simulator can produce.")
                .push("commodities");
        MARKET_ENABLED = builder
                .comment("Sell the Simulator's goods at the Sales Terminal.")
                .define("commodityMarket", true);
        builder.pop();

        builder.comment("What the Shop sells beyond Data Center's own range.").push("shop");
        MEKANISM_TIERS = builder
                .comment("Sell every Mekanism transport tier (universal cables, pipes, tubes, transporters and conductors,",
                        "basic to ultimate) even with Data Center's shop.arcadeCatalog off. The add-on also sells the",
                        "bigger Mekanism energy cubes and the parts of the induction matrix either way.")
                .define("mekanismTiers", true);
        AC_UNITS = builder
                .comment("Sell the AC Indoor Unit and AC Outdoor Unit (split air conditioning), which Data Center no longer",
                        "lists and which cannot be crafted.")
                .define("acUnits", true);
        ROOM_FAN = builder
                .comment("Sell the Room Fan, which Data Center no longer lists and which cannot be crafted.")
                .define("roomFan", true);
        builder.pop();

        builder.comment("Changes to other mods' machines.").push("mekanism");
        WIND_SPEED_UPGRADES = builder
                .comment("How many Speed Upgrades a Mekanism Wind Generator takes (Mekanism's machines take 8). Each one",
                        "raises its generation like a machine's speed: x maxUpgradeMultiplier^(upgrades / 8), so x3.16 with",
                        "4 upgrades and Mekanism's default multiplier of 10. 0 = no Speed Upgrades. Needs a restart.")
                .defineInRange("windSpeedUpgrades", 4, 0, 8);
        builder.pop();

        builder.comment("Network cables (CAT, fibre) and switches added by this add-on.").push("network");
        HIDE_ORIGINAL_NETWORK = builder
                .comment("Hide Data Center's own cables and switches: its switch leaves the Shop and its cable recipes",
                        "are disabled. Cables and switches already placed keep working.",
                        "Takes effect the next time a world is loaded.")
                .define("hideOriginalNetwork", false);
        SWITCHES_NEED_POWER = builder
                .comment("Switches need power (FE, their real wattage). A switch without power cuts its network.")
                .define("switchesNeedPower", true);
        CABLE_REACH_LIMITS = builder
                .comment("A cable run longer than the cable's real reach (e.g. 100 blocks for CAT5e, 30 for CAT8)",
                        "falls back to a tenth of its speed. Switches start a new run.")
                .define("cableReachLimits", true);
        builder.pop();

        builder.comment("FTB Quests guide and release calendar.").push("quests");
        INSTALL_QUESTS = builder
                .comment("Add the add-on's chapters (a guide and a release calendar) to the FTB Quests quest book when a",
                        "world starts. They are only rewritten when the add-on brings a new version of them; other",
                        "chapters are never touched. Turn this off to keep your own edits of these chapters.")
                .define("installQuests", true);
        builder.pop();

        SPEC = builder.build();
    }

    private Config() {
    }

    public static Difficulty difficulty() {
        return SPEC.isLoaded() ? DIFFICULTY.get() : Difficulty.RELAXED;
    }

    public static boolean hidesOriginal(String category) {
        return SPEC.isLoaded() && HIDE_ORIGINAL_PARTS.get() && HIDDEN_CATEGORIES.get().contains(category);
    }

    public static double hostingStorageBoost() {
        return SPEC.isLoaded() ? HOSTING_STORAGE_BOOST.get() : 1.0;
    }

    public static double sharedNetShare() {
        return SPEC.isLoaded() ? SHARED_NET_SHARE.get() : 0.25;
    }

    public static double sharedResourceNeed() {
        return SPEC.isLoaded() ? SHARED_RESOURCE_NEED.get() : 3.0;
    }

    public static double researchCost() {
        return SPEC.isLoaded() ? RESEARCH_COST.get() : 1.0;
    }

    public static double runningCosts() {
        return SPEC.isLoaded() ? RUNNING_COSTS.get() : 1.0;
    }

    public static double purchasePrices() {
        return SPEC.isLoaded() ? PURCHASE_PRICES.get() : 1.0;
    }

    public static double salesPrices() {
        return SPEC.isLoaded() ? SALES_PRICES.get() : 1.0;
    }

    public static double machineSpeed() {
        return SPEC.isLoaded() ? MACHINE_SPEED.get() : 1.0;
    }

    public static double machineEnergy() {
        return SPEC.isLoaded() ? MACHINE_ENERGY.get() : 1.0;
    }

    public static double hardwareCost() {
        return SPEC.isLoaded() ? HARDWARE_COST.get() : 1.0;
    }

    public static double salesHalfLifeUsd() {
        return SALES_HALF_LIFE_USD;
    }

    public static double salesRecoveryDays() {
        return SALES_RECOVERY_DAYS;
    }

    public static double salesDemandFloor() {
        return SALES_DEMAND_FLOOR;
    }

    public static boolean marketEnabled() {
        return !SPEC.isLoaded() || MARKET_ENABLED.get();
    }

    public static double marketValuePerMegabyte() {
        return MARKET_VALUE_PER_MEGABYTE;
    }

    public static double marketVolatility() {
        return MARKET_VOLATILITY;
    }

    public static int marketDepthItems() {
        return MARKET_DEPTH_ITEMS;
    }

    public static double marketRecoveryDays() {
        return MARKET_RECOVERY_DAYS;
    }

    public static double marketDemandFloor() {
        return MARKET_DEMAND_FLOOR;
    }

    public static boolean mekanismTiers() {
        return !SPEC.isLoaded() || MEKANISM_TIERS.get();
    }

    public static boolean acUnits() {
        return !SPEC.isLoaded() || AC_UNITS.get();
    }

    public static boolean roomFan() {
        return !SPEC.isLoaded() || ROOM_FAN.get();
    }

    public static int windSpeedUpgrades() {
        return SPEC.isLoaded() ? WIND_SPEED_UPGRADES.get() : 4;
    }

    public static boolean hidesOriginalNetwork() {
        return SPEC.isLoaded() && HIDE_ORIGINAL_NETWORK.get();
    }

    public static boolean switchesNeedPower() {
        return !SPEC.isLoaded() || SWITCHES_NEED_POWER.get();
    }

    public static boolean cableReachLimits() {
        return !SPEC.isLoaded() || CABLE_REACH_LIMITS.get();
    }

    public static boolean installQuests() {
        return !SPEC.isLoaded() || INSTALL_QUESTS.get();
    }
}
