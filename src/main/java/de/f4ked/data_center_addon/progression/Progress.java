package de.f4ked.data_center_addon.progression;

import com.example.datacenter.api.DataCenterApi;
import com.example.datacenter.hosting.HostingCustomers;
import com.example.datacenter.hosting.HostingProduct;
import com.example.datacenter.power.SitePower;
import com.example.datacenter.wallet.OwnerMessages;
import de.f4ked.data_center_addon.Data_center_addon;
import de.f4ked.data_center_addon.core.Account;
import de.f4ked.data_center_addon.core.Accounts;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The expansion stages at work: every few seconds each company's goals are checked, and a company that meets
 * all goals of its stage moves up (with a notice and {@link #STAGE_EXPERIENCE} experience per new stage). Once
 * per in-world day the Ruf follows the uptime ({@link RufService#daily}) and running customers bring experience.
 */
@EventBusSubscriber(modid = Data_center_addon.MODID)
public final class Progress {
    private static final int CHECK_TICKS = 100;
    /** Experience for reaching a stage, times the stage's number. */
    static final long STAGE_EXPERIENCE = 50;
    /** Experience per in-world day: this times the square root of the company's hosting customers. */
    static final double CUSTOMER_EXPERIENCE = 0.5;
    /** Days caught up at most after a long sleep. */
    private static final int MAX_CATCH_UP_DAYS = 90;

    private Progress() {
    }

    /** One goal with the company's current value. */
    public record GoalStatus(Goal goal, double value) {
        public boolean met() {
            return goal.met(value);
        }
    }

    /** The goals of the company's current stage, with where it stands; empty at the last stage. */
    public static List<GoalStatus> status(MinecraftServer server, UUID owner) {
        Account account = Accounts.get(server, owner);
        Stage stage = Stage.of(account.stage());
        SiteCensus.Counts counts = SiteCensus.counts(owner, server.overworld().getGameTime());
        List<GoalStatus> list = new ArrayList<>();
        for (Goal goal : stage.goals) {
            list.add(new GoalStatus(goal, value(server, owner, account, counts, goal.kind())));
        }
        return list;
    }

    private static double value(MinecraftServer server, UUID owner, Account account, SiteCensus.Counts counts, Goal.Kind kind) {
        return switch (kind) {
            case RUNNING -> counts.running();
            case CUSTOMERS -> customers(server.overworld(), owner);
            case RUF -> account.ruf();
            case ROOM -> counts.bestRoom().level;
            case UPS -> counts.ups();
            case GREEN -> SitePower.greenShare(server.overworld()) * 100;
            case COLD_PLATES -> counts.coldPlates();
            case AI_PODS -> counts.aiPods();
        };
    }

    /** Hosting customers of every product. */
    public static double customers(ServerLevel level, UUID owner) {
        HostingCustomers book = HostingCustomers.get(level);
        double total = 0;
        for (HostingProduct product : HostingProduct.values()) {
            total += book.total(owner, product);
        }
        return total;
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % CHECK_TICKS != 0) {
            return;
        }
        long today = DataCenterApi.currentDate(server.overworld()).toEpochDay();
        long last = Accounts.lastDay(server);
        if (last < 0) {
            Accounts.setLastDay(server, today);
        } else if (today > last) {
            int days = (int) Math.min(MAX_CATCH_UP_DAYS, today - last);
            Accounts.setLastDay(server, today);
            RufService.daily(server, days);
            customerExperience(server, days);
        }
        for (UUID owner : List.copyOf(Accounts.all(server).keySet())) {
            checkStage(server, owner);
        }
        RufService.syncReputation(server);
    }

    private static void customerExperience(MinecraftServer server, int days) {
        ServerLevel overworld = server.overworld();
        for (UUID owner : List.copyOf(Accounts.all(server).keySet())) {
            double customers = customers(overworld, owner);
            if (customers > 0) {
                Accounts.addExperience(server, owner, CUSTOMER_EXPERIENCE * Math.sqrt(customers) * days);
            }
        }
    }

    /** Moves the company up one stage when it meets every goal of its stage. */
    static void checkStage(MinecraftServer server, UUID owner) {
        Account account = Accounts.get(server, owner);
        Stage stage = Stage.of(account.stage());
        if (stage.last()) {
            return;
        }
        List<GoalStatus> status = status(server, owner);
        if (status.isEmpty() || !status.stream().allMatch(GoalStatus::met)) {
            return;
        }
        Stage next = Stage.of(stage.number() + 1);
        Accounts.setStage(server, owner, next.number());
        long experience = STAGE_EXPERIENCE * next.number();
        Accounts.addExperience(server, owner, experience);
        Accounts.notify(server, owner, "data_center_addon.stage.msg.up", next.number(), next.key(), experience);
        OwnerMessages.toOwner(server, owner, Component.translatable("data_center_addon.stage.msg.up", next.number(),
                Component.translatable(next.key()), experience).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
    }

    @SubscribeEvent
    static void onServerStopped(ServerStoppedEvent event) {
        SiteCensus.clear();
        RufService.clear();
    }
}
