package de.f4ked.data_center_addon.center;

import de.f4ked.data_center_addon.core.Account;
import de.f4ked.data_center_addon.core.Accounts;
import de.f4ked.data_center_addon.core.Notice;
import de.f4ked.data_center_addon.economy.LedgerPayloads;
import de.f4ked.data_center_addon.progression.Goal;
import de.f4ked.data_center_addon.progression.Progress;
import de.f4ked.data_center_addon.progression.Research;
import de.f4ked.data_center_addon.progression.ResearchService;
import de.f4ked.data_center_addon.bridge.HookReport;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Everything the Control Center shows of one company, as the server sends it. The screen only reads it; every
 * change goes back as a {@link CenterPayloads.Act}.
 *
 * @param stage         expansion stage, 1 to 5
 * @param ruf           0 to 100
 * @param experience    experience to spend on research
 * @param goals         the goals of the current stage with where the company stands; empty at the last stage
 * @param research      level per {@link Research} ordinal
 * @param researchCents money the next level of each node costs, in cents (0 when maxed)
 * @param notices       newest first
 * @param unread        how many of the newest notices are new
 * @param ledger        the running month and the closed ones
 * @param hooks         hooks into Data Center that did not take; only sent to operators
 */
public record CenterView(int stage, double ruf, long experience, List<Progress.GoalStatus> goals, int[] research,
                         long[] researchCents, List<Notice> notices, int unread, LedgerPayloads.View ledger,
                         List<String> hooks) {
    public static final CenterView EMPTY = new CenterView(Account.FIRST_STAGE, Account.START_RUF, 0, List.of(),
            new int[Research.values().length], new long[Research.values().length], List.of(), 0,
            LedgerPayloads.View.EMPTY, List.of());

    public CenterView {
        research = Arrays.copyOf(research, Research.values().length);
        researchCents = Arrays.copyOf(researchCents, Research.values().length);
    }

    public int level(Research node) {
        return research[node.ordinal()];
    }

    public long cents(Research node) {
        return researchCents[node.ordinal()];
    }

    /** The company's view for {@code player}. */
    static CenterView of(ServerPlayer player) {
        var server = player.server;
        UUID owner = Accounts.owner(player);
        Account account = Accounts.get(server, owner);
        Research[] nodes = Research.values();
        int[] levels = new int[nodes.length];
        long[] cents = new long[nodes.length];
        for (Research node : nodes) {
            int level = account.research(node.name());
            levels[node.ordinal()] = level;
            cents[node.ordinal()] = level < node.max ? ResearchService.cents(node, level + 1) : 0;
        }
        List<String> hooks = player.hasPermissions(2) ? HookReport.problems() : List.of();
        return new CenterView(account.stage(), account.ruf(), account.experience(), Progress.status(server, owner),
                levels, cents, account.notices(), account.unread(), LedgerPayloads.view(server, owner), hooks);
    }

    void write(FriendlyByteBuf buf) {
        buf.writeByte(stage);
        buf.writeDouble(ruf);
        buf.writeVarLong(experience);
        buf.writeVarInt(goals.size());
        for (Progress.GoalStatus goal : goals) {
            buf.writeVarInt(goal.goal().kind().ordinal());
            buf.writeDouble(goal.goal().target());
            buf.writeDouble(goal.value());
        }
        buf.writeVarInt(research.length);
        for (int i = 0; i < research.length; i++) {
            buf.writeVarInt(research[i]);
            buf.writeVarLong(researchCents[i]);
        }
        buf.writeVarInt(notices.size());
        for (Notice notice : notices) {
            buf.writeVarLong(notice.day());
            buf.writeUtf(notice.key());
            buf.writeVarInt(notice.args().size());
            notice.args().forEach(buf::writeUtf);
        }
        buf.writeVarInt(unread);
        LedgerPayloads.writeView(buf, ledger);
        buf.writeVarInt(hooks.size());
        hooks.forEach(buf::writeUtf);
    }

    static CenterView read(FriendlyByteBuf buf) {
        int stage = buf.readByte();
        double ruf = buf.readDouble();
        long experience = buf.readVarLong();
        int n = buf.readVarInt();
        Goal.Kind[] kinds = Goal.Kind.values();
        List<Progress.GoalStatus> goals = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int kind = buf.readVarInt();
            double target = buf.readDouble();
            double value = buf.readDouble();
            if (kind >= 0 && kind < kinds.length) {
                goals.add(new Progress.GoalStatus(new Goal(kinds[kind], target), value));
            }
        }
        int nodes = buf.readVarInt();
        int[] levels = new int[Research.values().length];
        long[] cents = new long[Research.values().length];
        for (int i = 0; i < nodes; i++) {
            int level = buf.readVarInt();
            long c = buf.readVarLong();
            if (i < levels.length) {
                levels[i] = level;
                cents[i] = c;
            }
        }
        n = buf.readVarInt();
        List<Notice> notices = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            long day = buf.readVarLong();
            String key = buf.readUtf();
            int args = buf.readVarInt();
            List<String> list = new ArrayList<>(args);
            for (int a = 0; a < args; a++) {
                list.add(buf.readUtf());
            }
            notices.add(new Notice(day, key, List.copyOf(list)));
        }
        int unread = buf.readVarInt();
        LedgerPayloads.View ledger = LedgerPayloads.readView(buf);
        n = buf.readVarInt();
        List<String> hooks = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            hooks.add(buf.readUtf());
        }
        return new CenterView(stage, ruf, experience, List.copyOf(goals), levels, cents, List.copyOf(notices),
                unread, ledger, List.copyOf(hooks));
    }
}
