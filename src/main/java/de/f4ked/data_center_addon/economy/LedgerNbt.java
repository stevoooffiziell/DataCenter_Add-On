package de.f4ked.data_center_addon.economy;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.Locale;

/** Saves the books with the account. Lines are saved by name, so lines can be added later. */
public final class LedgerNbt {
    private LedgerNbt() {
    }

    public static CompoundTag save(Ledger ledger) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("started", ledger.started);
        tag.putInt("year", ledger.year);
        tag.putInt("month", ledger.month);
        tag.put("open", lines(ledger.open));
        tag.putLong("openingBalance", ledger.openingBalance);
        tag.putLong("openingDebt", ledger.openingDebt);
        tag.putLong("openingInterest", ledger.openingInterest);
        ListTag history = new ListTag();
        for (Statement s : ledger.history) {
            CompoundTag st = new CompoundTag();
            st.putInt("year", s.year());
            st.putInt("month", s.month());
            st.put("lines", lines(s.cents()));
            st.putLong("balance", s.balance());
            st.putLong("debt", s.debt());
            history.add(st);
        }
        tag.put("history", history);
        return tag;
    }

    public static Ledger load(CompoundTag tag) {
        Ledger ledger = new Ledger();
        ledger.started = tag.getBoolean("started");
        ledger.year = tag.getInt("year");
        ledger.month = Math.max(1, Math.min(12, tag.getInt("month")));
        long[] open = lines(tag.getCompound("open"));
        System.arraycopy(open, 0, ledger.open, 0, Item.COUNT);
        ledger.openingBalance = tag.getLong("openingBalance");
        ledger.openingDebt = tag.getLong("openingDebt");
        ledger.openingInterest = tag.getLong("openingInterest");
        for (Tag t : tag.getList("history", Tag.TAG_COMPOUND)) {
            CompoundTag st = (CompoundTag) t;
            ledger.restore(new Statement(st.getInt("year"), Math.max(1, Math.min(12, st.getInt("month"))),
                    lines(st.getCompound("lines")), st.getLong("balance"), st.getLong("debt")));
        }
        return ledger;
    }

    private static CompoundTag lines(long[] cents) {
        CompoundTag tag = new CompoundTag();
        for (Item item : Item.values()) {
            if (cents[item.ordinal()] != 0) {
                tag.putLong(item.name().toLowerCase(Locale.ROOT), cents[item.ordinal()]);
            }
        }
        return tag;
    }

    private static long[] lines(CompoundTag tag) {
        long[] cents = new long[Item.COUNT];
        for (Item item : Item.values()) {
            cents[item.ordinal()] = tag.getLong(item.name().toLowerCase(Locale.ROOT));
        }
        return cents;
    }
}
