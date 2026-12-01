package de.f4ked.data_center_addon.economy;

import java.util.Arrays;

/**
 * The statement of one in-world month: every {@link Item} with its signed amount in cents.
 *
 * @param year    the month's year
 * @param month   1 to 12
 * @param cents   amount per {@link Item} ordinal; income positive, costs negative
 * @param balance the wallet after the close, in cents
 * @param debt    what was owed to Data Center's bank after the close, in cents
 */
public record Statement(int year, int month, long[] cents, long balance, long debt) {
    public Statement {
        cents = Arrays.copyOf(cents, Item.COUNT);
    }

    public long get(Item item) {
        return cents[item.ordinal()];
    }

    /** Everything that came in and counts towards the result. */
    public long income() {
        long sum = 0;
        for (Item item : Item.values()) {
            if (item.result() && cents[item.ordinal()] > 0) {
                sum += cents[item.ordinal()];
            }
        }
        return sum;
    }

    /** Everything that went out and counts towards the result, as a positive number. */
    public long costs() {
        long sum = 0;
        for (Item item : Item.values()) {
            if (item.result() && cents[item.ordinal()] < 0) {
                sum -= cents[item.ordinal()];
            }
        }
        return sum;
    }

    /** Income less costs. */
    public long result() {
        return income() - costs();
    }

    /** Months since year 0, to compare and count months. */
    public int index() {
        return year * 12 + month - 1;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Statement s && s.year == year && s.month == month && s.balance == balance
                && s.debt == debt && Arrays.equals(s.cents, cents);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * index() + Long.hashCode(balance)) + Arrays.hashCode(cents);
    }

    @Override
    public String toString() {
        return String.format("Statement[%04d-%02d, result=%d, balance=%d]", year, month, result(), balance);
    }
}
