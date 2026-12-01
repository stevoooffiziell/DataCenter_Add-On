package de.f4ked.data_center_addon.progression;

import com.example.datacenter.hosting.HostingReputation;
import com.example.datacenter.wallet.OwnerMessages;
import de.f4ked.data_center_addon.core.Account;
import de.f4ked.data_center_addon.core.Accounts;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The one Ruf (0 to 100), and how it reaches Data Center.
 * <ul>
 *   <li><b>Uptime:</b> the Hosting Racks report every tick how many places served and how many were down. Once a
 *       day the Ruf moves {@link Rates#RUF_DAILY_RATE} of the way towards what the day's uptime is worth: 100 at full
 *       uptime, 90 at 99 %, 0 at 90 % and less ({@link #target}). A day without hosting leaves it as it is.</li>
 *   <li><b>Events:</b> AI jobs (and later contracts) add or take points directly; a crash from heat takes
 *       {@link Rates#RUF_CRASH}.</li>
 *   <li><b>Customer classes:</b> Data Center's hosting reputation (0 to 1000 points) decides which customers come
 *       and what they pay. It is set from the Ruf (ten points per Ruf point), capped by the expansion stage
 *       ({@link Stage#reputationCap}). Data Center's own gains and losses no longer apply.</li>
 * </ul>
 */
public final class RufService {

    /** Per owner: places served and places down since the last daily step. */
    private static final Map<UUID, double[]> LEDGER = new ConcurrentHashMap<>();

    private RufService() {
    }

    /** A Hosting Rack's service of one tick. */
    public static void service(@Nullable UUID owner, double served, double down) {
        if (owner == null || served + down <= 0) {
            return;
        }
        double[] day = LEDGER.computeIfAbsent(owner, k -> new double[2]);
        synchronized (day) {
            day[0] += served;
            day[1] += down;
        }
    }

    /** A rack crashed from heat. */
    public static void crash(ServerLevel level, BlockPos pos, @Nullable UUID owner) {
        if (owner == null) {
            return;
        }
        MinecraftServer server = level.getServer();
        Accounts.addRuf(server, owner, -Rates.RUF_CRASH);
        String where = pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
        Accounts.notify(server, owner, "data_center_addon.ruf.msg.crash", Math.round(Rates.RUF_CRASH), where);
        OwnerMessages.toOwner(server, owner, Component.translatable("data_center_addon.ruf.msg.crash",
                Math.round(Rates.RUF_CRASH), where).withStyle(ChatFormatting.RED));
    }

    /** What a day at this uptime is worth, 0 to 100. */
    static double target(double uptime) {
        return Rates.rufTarget(uptime);
    }

    /**
     * The daily step for {@code days} in-world days (more than one after sleeping): the Ruf follows the uptime
     * since the last step, faster with the Service Quality research.
     */
    static void daily(MinecraftServer server, int days) {
        for (Map.Entry<UUID, double[]> e : LEDGER.entrySet()) {
            double served, down;
            double[] day = e.getValue();
            synchronized (day) {
                served = day[0];
                down = day[1];
                day[0] = day[1] = 0;
            }
            if (served + down <= 0) {
                continue;
            }
            UUID owner = e.getKey();
            Account account = Accounts.get(server, owner);
            double factor = Research.SERVICE_QUALITY.factor(account.research(Research.SERVICE_QUALITY.name()));
            double next = Rates.rufAfter(account.ruf(), target(served / (served + down)), days, factor);
            Accounts.addRuf(server, owner, next - account.ruf());
        }
    }

    /** Sets Data Center's hosting reputation of every company from its Ruf and stage. */
    static void syncReputation(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        for (Map.Entry<UUID, Account> e : Accounts.all(server).entrySet()) {
            Account account = e.getValue();
            double target = Math.min(account.ruf() * 10, Stage.of(account.stage()).reputationCap);
            HostingReputation reputation = HostingReputation.get(overworld, e.getKey());
            double delta = target - reputation.getPoints();
            if (Math.abs(delta) >= 0.5) {
                reputation.change(server, delta);
            }
        }
    }

    static void clear() {
        LEDGER.clear();
    }
}
