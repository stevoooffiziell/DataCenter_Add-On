package de.f4ked.data_center_addon.economy;

import java.util.Locale;

/**
 * One line of the monthly statement. Amounts are kept signed, in cents: what came in is positive, what went
 * out negative.
 */
public enum Item {
    /** Rent of the Hosting Racks (shared, VPS, colocation, dedicated). */
    HOSTING(Kind.INCOME),
    /** Pay of AI jobs and own models, less penalties. */
    AI(Kind.INCOME),
    /** What the Sales Terminal paid. */
    INDUSTRY(Kind.INCOME),
    /** Power from the grid, as Data Center's grid connections bill it. */
    POWER(Kind.COST),
    /** The add-on's operations staff, booked at the close. */
    STAFF(Kind.COST),
    /** Rent for floor space, booked at the close. */
    SPACE(Kind.COST),
    /** Research bought. */
    RESEARCH(Kind.COST),
    /** Raw materials of the Purchase Terminal. */
    PURCHASES(Kind.COST),
    /** Interest of Data Center's bank. It is added to the debt, not taken from the wallet. */
    INTEREST(Kind.COST),
    /** Money borrowed from Data Center's bank (positive) or paid back (negative). Not part of the result. */
    LOAN(Kind.FINANCE),
    /**
     * Everything else the wallet saw: the Shop, sold coins, technicians' wages, transfers. Worked out at the close
     * as the change of the balance that no other line explains.
     */
    OTHER(Kind.OTHER);

    public enum Kind {
        INCOME, COST, FINANCE, OTHER
    }

    private static final Item[] VALUES = values();
    public static final int COUNT = VALUES.length;

    public final Kind kind;

    Item(Kind kind) {
        this.kind = kind;
    }

    public static Item of(int ordinal) {
        return VALUES[Math.max(0, Math.min(VALUES.length - 1, ordinal))];
    }

    /** Whether the line moves money in the wallet ({@link #INTEREST} only adds to the debt). */
    public boolean cash() {
        return this != INTEREST;
    }

    /** Whether the line counts towards the month's result ({@link #LOAN} is financing, not earning). */
    public boolean result() {
        return kind != Kind.FINANCE;
    }

    public String key() {
        return "data_center_addon.ledger.item." + name().toLowerCase(Locale.ROOT);
    }
}
