package de.f4ked.data_center_addon.economy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LedgerTest {
    private static Ledger started(long balance) {
        Ledger ledger = new Ledger();
        ledger.start(2001, 3, balance, 0, 0);
        return ledger;
    }

    @Test
    void linesAddUpToTheChangeOfTheBalance() {
        Ledger ledger = started(10_000);
        ledger.add(Item.HOSTING, 5_000);
        ledger.add(Item.POWER, -1_200);
        // the wallet also paid 2,000 in the Shop, which no line saw
        Statement s = ledger.preview(10_000 + 5_000 - 1_200 - 2_000, 0, 0);
        assertEquals(-2_000, s.get(Item.OTHER));
        long sum = 0;
        for (Item item : Item.values()) {
            if (item.cash()) {
                sum += s.get(item);
            }
        }
        assertEquals(s.balance() - 10_000, sum);
    }

    @Test
    void interestCountsAsCostButNotAsCash() {
        Ledger ledger = new Ledger();
        ledger.start(2001, 3, 0, 50_000, 1_000);
        // 400 interest added to the debt, nothing borrowed, the wallet unchanged
        Statement s = ledger.preview(0, 50_400, 1_400);
        assertEquals(-400, s.get(Item.INTEREST));
        assertEquals(0, s.get(Item.LOAN));
        assertEquals(0, s.get(Item.OTHER));
        assertEquals(-400, s.result());
    }

    @Test
    void aLoanIsCashButNotResult() {
        Ledger ledger = started(0);
        Statement s = ledger.preview(20_000, 20_000, 0);
        assertEquals(20_000, s.get(Item.LOAN));
        assertEquals(0, s.get(Item.OTHER));
        assertEquals(0, s.result());
        assertFalse(Item.LOAN.result());
    }

    @Test
    void closeKeepsTwoYearsNewestFirstAndOpensTheNextMonth() {
        Ledger ledger = started(0);
        long balance = 0;
        int year = 2001, month = 3;
        for (int i = 0; i < 30; i++) {
            ledger.add(Item.HOSTING, 100);
            balance += 100;
            month++;
            if (month > 12) {
                month = 1;
                year++;
            }
            Statement closed = ledger.close(balance, 0, 0, year, month);
            assertEquals(100, closed.result());
            assertEquals(0, ledger.booked(Item.HOSTING));
        }
        assertEquals(Ledger.HISTORY, ledger.history().size());
        assertTrue(ledger.history().get(0).index() > ledger.history().get(1).index());
        assertEquals(year * 12 + month - 1, ledger.index());
    }

    @Test
    void otherIsWorkedOutNotBooked() {
        Ledger ledger = started(0);
        ledger.add(Item.OTHER, 999);
        assertEquals(0, ledger.booked(Item.OTHER));
    }

    @Test
    void statementSplitsIncomeAndCosts() {
        long[] cents = new long[Item.COUNT];
        cents[Item.HOSTING.ordinal()] = 3_000;
        cents[Item.STAFF.ordinal()] = -1_000;
        cents[Item.LOAN.ordinal()] = 50_000;
        cents[Item.OTHER.ordinal()] = -500;
        Statement s = new Statement(2002, 1, cents, 0, 0);
        assertEquals(3_000, s.income());
        assertEquals(1_500, s.costs());
        assertEquals(1_500, s.result());
    }
}
