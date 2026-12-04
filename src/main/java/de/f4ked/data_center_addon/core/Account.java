package de.f4ked.data_center_addon.core;

import de.f4ked.data_center_addon.economy.Ledger;
import de.f4ked.data_center_addon.economy.LedgerNbt;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One company: a player, or a team that shares a wallet. The four figures of 2.0 meet here: the money is
 * the owner's Data Center wallet, the rest is kept by the add-on.
 * <ul>
 *   <li><b>Ruf</b> (0 to 100): how customers see the company. It follows the uptime of its hosting and the
 *       contracts it keeps.</li>
 *   <li><b>Experience</b>: running customers, finished AI jobs and factory orders add to it; research is paid in it.</li>
 *   <li><b>Stage</b> (1 to 5): the expansion stage, from garage to hyperscaler.</li>
 * </ul>
 * Changed only through {@link Accounts}, which marks the save dirty.
 */
public final class Account {
    /** A new company is unknown. */
    public static final double START_RUF = 10;
    public static final int FIRST_STAGE = 1, LAST_STAGE = 5;
    /** Notices kept per account; older ones drop out. */
    static final int MAX_NOTICES = 50;

    double ruf = START_RUF;
    long experience;
    /** Experience earned but not yet whole, so small daily amounts are not lost to rounding. */
    double experienceFraction;
    int stage = FIRST_STAGE;
    /** Research levels by node name; saved by name, so nodes can be added and reordered. */
    final Map<String, Integer> research = new HashMap<>();
    /** Newest first. */
    final Deque<Notice> notices = new ArrayDeque<>();
    /** How many of the newest notices the owner has not looked at in the Control Center yet. */
    int unread;
    /** Whether the owner has been told that this world's 1.x company was not carried over. */
    boolean told1x;
    /** The books: the running month and the statements of the last two years. */
    Ledger ledger = new Ledger();

    public double ruf() {
        return ruf;
    }

    public long experience() {
        return experience;
    }

    public int stage() {
        return stage;
    }

    /** The level of a research node (0 = not researched). */
    public int research(String node) {
        return research.getOrDefault(node, 0);
    }

    /** The books; changed only through {@link Accounts}. */
    public Ledger ledger() {
        return ledger;
    }

    /** Notices filed since the owner last opened the notices in the Control Center. */
    public int unread() {
        return Math.min(unread, notices.size());
    }

    /** The notices, newest first. */
    public List<Notice> notices() {
        return List.copyOf(notices);
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("ruf", ruf);
        tag.putLong("experience", experience);
        tag.putDouble("experienceFraction", experienceFraction);
        tag.putInt("stage", stage);
        tag.putBoolean("told1x", told1x);
        tag.putInt("unread", unread);
        CompoundTag levels = new CompoundTag();
        research.forEach((node, level) -> {
            if (level > 0) {
                levels.putInt(node, level);
            }
        });
        tag.put("research", levels);
        ListTag list = new ListTag();
        for (Notice notice : notices) {
            list.add(notice.save());
        }
        tag.put("notices", list);
        tag.put("ledger", LedgerNbt.save(ledger));
        return tag;
    }

    static Account load(CompoundTag tag) {
        Account account = new Account();
        account.ruf = Math.max(0, Math.min(100, tag.getDouble("ruf")));
        account.experience = Math.max(0, tag.getLong("experience"));
        account.experienceFraction = Math.max(0, Math.min(1, tag.getDouble("experienceFraction")));
        account.stage = Math.max(FIRST_STAGE, Math.min(LAST_STAGE, tag.getInt("stage")));
        account.told1x = tag.getBoolean("told1x");
        account.unread = Math.max(0, tag.getInt("unread"));
        CompoundTag levels = tag.getCompound("research");
        for (String node : levels.getAllKeys()) {
            account.research.put(node, Math.max(0, levels.getInt(node)));
        }
        for (Tag notice : tag.getList("notices", Tag.TAG_COMPOUND)) {
            if (account.notices.size() < MAX_NOTICES) {
                account.notices.addLast(Notice.load((CompoundTag) notice));
            }
        }
        account.ledger = LedgerNbt.load(tag.getCompound("ledger"));
        return account;
    }
}
