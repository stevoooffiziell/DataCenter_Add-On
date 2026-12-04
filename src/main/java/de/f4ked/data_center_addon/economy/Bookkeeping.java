package de.f4ked.data_center_addon.economy;

import com.example.datacenter.api.DataCenterApi;
import com.example.datacenter.bank.Bank;
import com.example.datacenter.wallet.OwnerMessages;
import com.mojang.logging.LogUtils;
import de.f4ked.data_center_addon.Config;
import de.f4ked.data_center_addon.Data_center_addon;
import de.f4ked.data_center_addon.core.Account;
import de.f4ked.data_center_addon.core.Accounts;
import de.f4ked.data_center_addon.core.Money;
import de.f4ked.data_center_addon.progression.SiteCensus;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The monthly close. Money flows are booked on the {@link Ledger} of their company as they happen; when the
 * in-world calendar reaches a new month, every company's month is closed:
 * <ol>
 *   <li>the running costs of the stage ({@link RunningCosts}) are paid from the wallet, and what it cannot
 *       cover from Data Center's bank as far as the credit line reaches; costs that cannot be paid at all cost
 *       {@link #UNPAID_RUF} Ruf;</li>
 *   <li>the bank's interest and loans and the rest of the wallet's change are read;</li>
 *   <li>the statement is kept (two years of them), filed as a notice, and the owner gets one line in chat.</li>
 * </ol>
 */
@EventBusSubscriber(modid = Data_center_addon.MODID)
public final class Bookkeeping {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int CHECK_TICKS = 100;
    /** Months of running costs charged at most at one close, after a long sleep. */
    static final int MAX_MONTHS = 12;
    /** Ruf lost at a close whose running costs could not be paid in full. */
    public static final double UNPAID_RUF = 3;

    private Bookkeeping() {
    }

    /** Books a money flow of a company on the running month. */
    public static void record(MinecraftServer server, @Nullable UUID owner, Item item, long cents) {
        if (owner == null || cents == 0) {
            return;
        }
        Ledger ledger = ledger(server, owner);
        ledger.add(item, cents);
        Accounts.changed(server);
    }

    public static void record(ServerLevel level, @Nullable UUID owner, Item item, long cents) {
        record(level.getServer(), owner, item, cents);
    }

    /** The company's books, opened in the current month if they were not yet. */
    static Ledger ledger(MinecraftServer server, UUID owner) {
        Ledger ledger = Accounts.get(server, owner).ledger();
        if (!ledger.started()) {
            restart(server, owner, ledger, DataCenterApi.currentDate(server.overworld()));
        }
        return ledger;
    }

    /** The running month as it would close now. */
    public static Statement preview(MinecraftServer server, UUID owner) {
        ServerLevel level = server.overworld();
        long[] bank = bank(level, owner);
        return ledger(server, owner).preview(DataCenterApi.balanceCents(level, owner), bank[0], bank[1]);
    }

    /** Running costs of a month at the company's stage and machines now: staff, space, in cents. */
    public static long[] runningCosts(MinecraftServer server, UUID owner) {
        Account account = Accounts.get(server, owner);
        int running = SiteCensus.counts(owner, server.overworld().getGameTime()).running();
        double factor = Config.runningCosts();
        return new long[] {RunningCosts.staffCents(account.stage(), running, factor), RunningCosts.spaceCents(account.stage(), factor)};
    }

    /** Debt and lifetime interest at Data Center's bank. */
    private static long[] bank(ServerLevel level, UUID owner) {
        try {
            Bank.Account account = Bank.account(level, owner);
            return new long[] {account.getPrincipalCents(), account.getLifetimeInterestCents()};
        } catch (RuntimeException e) {
            return new long[] {0, 0};
        }
    }

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ledger(player.server, Accounts.owner(player));
        }
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % CHECK_TICKS != 0) {
            return;
        }
        LocalDate today = DataCenterApi.currentDate(server.overworld());
        int index = today.getYear() * 12 + today.getMonthValue() - 1;
        for (UUID owner : List.copyOf(Accounts.all(server).keySet())) {
            Ledger ledger = ledger(server, owner);
            if (ledger.index() < index) {
                try {
                    close(server, owner, ledger, today, index - ledger.index());
                } catch (RuntimeException e) {
                    LOGGER.error("Monthly close of {} failed", owner, e);
                    restart(server, owner, ledger, today);
                }
            } else if (ledger.index() > index) {
                // the calendar was set back: start the books again from today
                restart(server, owner, ledger, today);
            }
        }
    }

    /** Opens the running month afresh from the wallet and bank as they are now. */
    private static void restart(MinecraftServer server, UUID owner, Ledger ledger, LocalDate today) {
        ServerLevel level = server.overworld();
        long[] bank = bank(level, owner);
        ledger.start(today.getYear(), today.getMonthValue(), DataCenterApi.balanceCents(level, owner), bank[0], bank[1]);
        Accounts.changed(server);
    }

    private static void close(MinecraftServer server, UUID owner, Ledger ledger, LocalDate today, int months) {
        ServerLevel level = server.overworld();
        long[] costs = runningCosts(server, owner);
        int charged = Math.min(MAX_MONTHS, months);
        long staff = costs[0] * charged, space = costs[1] * charged;
        long due = staff + space;
        long paid = 0;
        if (due > 0) {
            long balance = DataCenterApi.balanceCents(level, owner);
            if (balance < due) {
                try {
                    Bank.account(level, owner).borrow(level, due - Math.max(0, balance));
                } catch (RuntimeException ignored) {
                    // no credit: what the wallet holds is paid
                }
                balance = DataCenterApi.balanceCents(level, owner);
            }
            paid = Math.max(0, Math.min(due, balance));
            if (paid > 0 && !DataCenterApi.withdraw(level, owner, paid)) {
                paid = 0;
            }
            long staffPaid = Math.min(staff, paid);
            ledger.add(Item.STAFF, -staffPaid);
            ledger.add(Item.SPACE, -(paid - staffPaid));
        }
        long[] bank = bank(level, owner);
        Statement s = ledger.close(DataCenterApi.balanceCents(level, owner), bank[0], bank[1],
                today.getYear(), today.getMonthValue());
        Accounts.changed(server);

        String month = String.format(Locale.ROOT, "%02d/%04d", s.month(), s.year());
        Accounts.notify(server, owner, "data_center_addon.ledger.msg.closed", month, Money.usd(s.income()),
                Money.usd(s.costs()), Money.usd(s.result()));
        OwnerMessages.toOwner(server, owner, Component.translatable("data_center_addon.ledger.msg.closed", month,
                        Money.usd(s.income()), Money.usd(s.costs()), Money.usd(s.result()))
                .withStyle(s.result() >= 0 ? ChatFormatting.GREEN : ChatFormatting.GOLD)
                .append(Component.literal(" "))
                .append(Component.translatable("data_center_addon.ledger.msg.hint",
                        Component.keybind("key.data_center_addon.ledger")).withStyle(ChatFormatting.GRAY)));
        if (paid < due) {
            Accounts.addRuf(server, owner, -UNPAID_RUF);
            Accounts.notify(server, owner, "data_center_addon.ledger.msg.unpaid", Money.usd(due - paid), Math.round(UNPAID_RUF));
            OwnerMessages.toOwner(server, owner, Component.translatable("data_center_addon.ledger.msg.unpaid",
                    Money.usd(due - paid), Math.round(UNPAID_RUF)).withStyle(ChatFormatting.RED));
        }
    }
}
