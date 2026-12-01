package de.f4ked.data_center_addon.economy;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * The books of one company: what the running month brought in and cost so far, line by line, and the statements
 * of the last {@link #HISTORY} months.
 * <p>
 * Most money moves when it happens (Data Center pays rent and bills power every tick); the books only collect it.
 * At the close the bank's figures are read ({@link Item#INTEREST}, {@link Item#LOAN}) and whatever the wallet saw
 * that no line explains becomes {@link Item#OTHER}, so the lines always add up to the change of the balance.
 * <p>
 * No Minecraft classes, so it can be tested and simulated on its own.
 */
public final class Ledger {
    /** Statements kept: two years. */
    public static final int HISTORY = 24;

    boolean started;
    int year, month;
    final long[] open = new long[Item.COUNT];
    long openingBalance, openingDebt, openingInterest;
    /** Newest first. */
    final Deque<Statement> history = new ArrayDeque<>();

    public boolean started() {
        return started;
    }

    public int year() {
        return year;
    }

    public int month() {
        return month;
    }

    /** Months since year 0 of the running month. */
    public int index() {
        return year * 12 + month - 1;
    }

    /** The statements, newest first. */
    public List<Statement> history() {
        return List.copyOf(history);
    }

    /**
     * Opens the books in the given month.
     *
     * @param interest the bank's lifetime interest of the company so far
     */
    public void start(int year, int month, long balance, long debt, long interest) {
        this.started = true;
        this.year = year;
        this.month = month;
        java.util.Arrays.fill(open, 0);
        this.openingBalance = balance;
        this.openingDebt = debt;
        this.openingInterest = interest;
    }

    /** Books {@code cents} (signed) on a line of the running month. {@link Item#OTHER} is worked out, not booked. */
    public void add(Item item, long cents) {
        if (item != Item.OTHER) {
            open[item.ordinal()] += cents;
        }
    }

    /** What has been booked on a line of the running month so far. */
    public long booked(Item item) {
        return open[item.ordinal()];
    }

    /**
     * The running month as it would close now: the booked lines, the bank's lines and the rest.
     *
     * @param balance  the wallet now
     * @param debt     what is owed to the bank now
     * @param interest the bank's lifetime interest now
     */
    public Statement preview(long balance, long debt, long interest) {
        long[] cents = open.clone();
        long newInterest = Math.max(0, interest - openingInterest);
        cents[Item.INTEREST.ordinal()] -= newInterest;
        cents[Item.LOAN.ordinal()] += (debt - openingDebt) - newInterest;
        long explained = 0;
        for (Item item : Item.values()) {
            if (item.cash() && item != Item.OTHER) {
                explained += cents[item.ordinal()];
            }
        }
        cents[Item.OTHER.ordinal()] = (balance - openingBalance) - explained;
        return new Statement(year, month, cents, balance, debt);
    }

    /**
     * Closes the running month and opens {@code nextYear}/{@code nextMonth}. Costs booked at the close (staff,
     * space) have to be booked and paid before.
     *
     * @return the statement of the month that closed
     */
    public Statement close(long balance, long debt, long interest, int nextYear, int nextMonth) {
        Statement statement = preview(balance, debt, interest);
        history.addFirst(statement);
        while (history.size() > HISTORY) {
            history.removeLast();
        }
        start(nextYear, nextMonth, balance, debt, Math.max(interest, openingInterest));
        return statement;
    }

    /** Puts a statement back when the books are loaded, keeping newest first. */
    void restore(Statement statement) {
        if (history.size() < HISTORY) {
            history.addLast(statement);
        }
    }
}
