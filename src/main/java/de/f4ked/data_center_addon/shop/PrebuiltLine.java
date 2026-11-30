package de.f4ked.data_center_addon.shop;

import java.util.Locale;

/**
 * The add-on's pre-built servers: one model of each line per quarter, composed from the parts on the
 * shelf at that date ({@link AddonPrebuilts}).
 * <p>
 * Every hosting kind (web, VPS, game, dedicated, storage) comes in five tiers, coloured like the parts and
 * contracts: the <b>common</b> model is the best value for money; <b>uncommon</b> to <b>epic</b> are the best
 * value within a band of the quarter's strongest build (10-30 %, 30-55 %, 55-85 %), <b>legendary</b> is the
 * strongest build there is. The shop shows every tier in its own tab.
 *
 * @param kind    what the server is built for
 * @param tier    0 common, 1 uncommon, 2 rare, 3 epic, 4 legendary ({@code ContractRarity} ordinal)
 * @param markup  shop price over the parts and the chassis
 * @param sockets most CPUs the build may take
 * @param costCap a build may cost at most this many times the cheapest complete server of its quarter (0:
 *                no cap), which keeps the early-game lines affordable
 */
public enum PrebuiltLine {
    /** Early game: the most shared-hosting customers per dollar among the cheap builds. */
    STARTER(Kind.STARTER, 0, 1.10, 1, 2.0),
    /** Early game: the most shared-hosting customers per watt, for a small power budget. */
    ECO(Kind.ECO, 0, 1.15, 1, 3.0),
    /** Shared web hosting: many customers in one server (customers squared per dollar), for full racks. */
    WEB(Kind.WEB, 0, 1.25, 2, 0),
    /** VPS: the most virtual servers per dollar. */
    VPS(Kind.VPS, 0, 1.25, 2, 0),
    /** Game servers: the most game slots per dollar. */
    GAME(Kind.GAME, 0, 1.25, 2, 0),
    /** Dedicated rent: the most rent per dollar (data-centre grade chips earn three times as much). */
    DEDICATED(Kind.DEDICATED, 0, 1.30, 2, 0),
    /** Storage rent: the most gigabytes per dollar. */
    STORAGE(Kind.STORAGE, 0, 1.25, 1, 0),

    // the tiers: the strongest build within the budget; new lines go at the end (the buy buttons use the ordinal)
    WEB_UNCOMMON(Kind.WEB, 1), WEB_RARE(Kind.WEB, 2), WEB_EPIC(Kind.WEB, 3), WEB_LEGENDARY(Kind.WEB, 4),
    VPS_UNCOMMON(Kind.VPS, 1), VPS_RARE(Kind.VPS, 2), VPS_EPIC(Kind.VPS, 3), VPS_LEGENDARY(Kind.VPS, 4),
    GAME_UNCOMMON(Kind.GAME, 1), GAME_RARE(Kind.GAME, 2), GAME_EPIC(Kind.GAME, 3), GAME_LEGENDARY(Kind.GAME, 4),
    DEDICATED_UNCOMMON(Kind.DEDICATED, 1), DEDICATED_RARE(Kind.DEDICATED, 2), DEDICATED_EPIC(Kind.DEDICATED, 3),
    DEDICATED_LEGENDARY(Kind.DEDICATED, 4),
    STORAGE_UNCOMMON(Kind.STORAGE, 1), STORAGE_RARE(Kind.STORAGE, 2), STORAGE_EPIC(Kind.STORAGE, 3),
    STORAGE_LEGENDARY(Kind.STORAGE, 4);

    /** What a line is built for. */
    public enum Kind { STARTER, ECO, WEB, VPS, GAME, DEDICATED, STORAGE }

    /** Highest tier. */
    public static final int TOP_TIER = 4;

    public final Kind kind;
    public final int tier;
    public final double markup;
    public final int sockets;
    public final double costCap;

    PrebuiltLine(Kind kind, int tier, double markup, int sockets, double costCap) {
        this.kind = kind;
        this.tier = tier;
        this.markup = markup;
        this.sockets = sockets;
        this.costCap = costCap;
    }

    PrebuiltLine(Kind kind, int tier) {
        this(kind, tier, tierMarkup(tier), tier >= 3 ? 4 : 2, 0);
    }

    /**
     * Share of the quarter's strongest build of the kind above which a tier starts ... (legendary is the
     * strongest build itself).
     */
    public static double bandLow(int tier) {
        return switch (tier) {
            case 1 -> 0.10;
            case 2 -> 0.30;
            case 3 -> 0.55;
            default -> 0.85;
        };
    }

    /** ... and up to which it goes. */
    public static double bandHigh(int tier) {
        return switch (tier) {
            case 1 -> 0.30;
            case 2 -> 0.55;
            case 3 -> 0.85;
            default -> 1.0;
        };
    }

    /** Shop price over the parts of a tier: rarer builds carry a bigger assembly and test fee. */
    private static double tierMarkup(int tier) {
        return switch (tier) {
            case 1 -> 1.20;
            case 2 -> 1.25;
            case 3 -> 1.30;
            default -> 1.35;
        };
    }

    /** The common line of a kind (STARTER and ECO are their own). */
    public PrebuiltLine base() {
        return switch (kind) {
            case STARTER -> STARTER;
            case ECO -> ECO;
            case WEB -> WEB;
            case VPS -> VPS;
            case GAME -> GAME;
            case DEDICATED -> DEDICATED;
            case STORAGE -> STORAGE;
        };
    }

    /** The line of a kind and tier, or null if there is none. */
    public static PrebuiltLine of(Kind kind, int tier) {
        for (PrebuiltLine line : values()) {
            if (line.kind == kind && line.tier == tier) {
                return line;
            }
        }
        return null;
    }

    public String key() {
        return base().name().toLowerCase(Locale.ROOT);
    }

    public String nameKey() {
        return "item.data_center_addon.prebuilt." + key();
    }

    /** What the line is for; the tiers above common say what they maximise instead of the value for money. */
    public String loreKey() {
        return "item.data_center_addon.prebuilt." + key() + (tier > 0 ? ".strong" : "") + ".lore";
    }

    /** English name, used when the language file lacks it. */
    public String fallback() {
        return switch (kind) {
            case STARTER -> "Starter Server - %s";
            case ECO -> "Eco Server - %s";
            case WEB -> "Web Hosting Server - %s";
            case VPS -> "VPS Host - %s";
            case GAME -> "Game Server - %s";
            case DEDICATED -> "Dedicated Server - %s";
            case STORAGE -> "Storage Server - %s";
        };
    }

    public boolean earlyGame() {
        return kind == Kind.STARTER || kind == Kind.ECO;
    }
}
