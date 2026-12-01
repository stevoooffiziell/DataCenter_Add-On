package de.f4ked.data_center_addon.core;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * One company: a player, or a team that shares a wallet. The four figures of 2.0 meet here: the money is
 * the owner's Data Center wallet, the rest is kept by the add-on.
 * <ul>
 *   <li><b>Ruf</b> (0 to 100): how customers see the company. Kept contracts and uptime raise it.</li>
 *   <li><b>Experience</b>: every finished contract, AI job or factory order adds to it; research is paid in it.</li>
 *   <li><b>Stage</b> (1 to 5): the expansion stage, from garage to hyperscaler.</li>
 * </ul>
 */
public final class Account {
    public static final double START_RUF = 50;
    public static final int FIRST_STAGE = 1, LAST_STAGE = 5;
    /** Notices kept per account; older ones drop out. */
    static final int MAX_NOTICES = 50;

    double ruf = START_RUF;
    long experience;
    int stage = FIRST_STAGE;
    /** Newest first. */
    final Deque<Notice> notices = new ArrayDeque<>();
    /** Whether the owner has been told that this world's 1.x company was not carried over. */
    boolean told1x;

    public double ruf() {
        return ruf;
    }

    public long experience() {
        return experience;
    }

    public int stage() {
        return stage;
    }

    /** The notices, newest first. */
    public List<Notice> notices() {
        return List.copyOf(notices);
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("ruf", ruf);
        tag.putLong("experience", experience);
        tag.putInt("stage", stage);
        tag.putBoolean("told1x", told1x);
        ListTag list = new ListTag();
        for (Notice notice : notices) {
            list.add(notice.save());
        }
        tag.put("notices", list);
        return tag;
    }

    static Account load(CompoundTag tag) {
        Account account = new Account();
        account.ruf = Math.max(0, Math.min(100, tag.getDouble("ruf")));
        account.experience = Math.max(0, tag.getLong("experience"));
        account.stage = Math.max(FIRST_STAGE, Math.min(LAST_STAGE, tag.getInt("stage")));
        account.told1x = tag.getBoolean("told1x");
        for (Tag notice : tag.getList("notices", Tag.TAG_COMPOUND)) {
            if (account.notices.size() < MAX_NOTICES) {
                account.notices.addLast(Notice.load((CompoundTag) notice));
            }
        }
        return account;
    }
}
