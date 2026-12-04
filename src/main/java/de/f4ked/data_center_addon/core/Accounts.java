package de.f4ked.data_center_addon.core;

import com.example.datacenter.api.DataCenterApi;
import com.mojang.logging.LogUtils;
import com.example.datacenter.wallet.OwnerMessages;
import de.f4ked.data_center_addon.Data_center_addon;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The accounts of the world: one per wallet owner (a player, or a team sharing a wallet). Every branch of the
 * add-on reads and changes ruf, experience and stage through here.
 */
@EventBusSubscriber(modid = Data_center_addon.MODID)
public final class Accounts {
    private static final Logger LOGGER = LogUtils.getLogger();
    /** The saves of 1.x that 2.0 no longer reads. */
    private static final List<String> OLD_SAVES = List.of(
            "data_center_addon_company", "data_center_addon_contracts", "data_center_addon_market",
            "data_center_addon_reputation", "data_center_addon_startup");

    private Accounts() {
    }

    /** The account of a wallet owner, made on first use. */
    public static Account get(MinecraftServer server, UUID owner) {
        AccountBook book = AccountBook.get(server);
        Account account = book.accounts.get(owner);
        if (account == null) {
            account = new Account();
            book.accounts.put(owner, account);
            book.setDirty();
        }
        return account;
    }

    /** The account a player plays for: their team's, or their own. */
    public static Account of(ServerPlayer player) {
        return get(player.server, owner(player));
    }

    public static UUID owner(ServerPlayer player) {
        return DataCenterApi.accountOf(player.serverLevel(), player.getUUID());
    }

    public static void addExperience(MinecraftServer server, @Nullable UUID owner, long amount) {
        if (owner == null || amount == 0) {
            return;
        }
        Account account = get(server, owner);
        account.experience = Math.max(0, account.experience + amount);
        AccountBook.get(server).setDirty();
    }

    /** Adds a share of experience; whole points are credited as they add up. */
    public static void addExperience(MinecraftServer server, @Nullable UUID owner, double amount) {
        if (owner == null || amount <= 0) {
            return;
        }
        Account account = get(server, owner);
        double total = account.experienceFraction + amount;
        long whole = (long) Math.floor(total);
        account.experience += whole;
        account.experienceFraction = total - whole;
        AccountBook.get(server).setDirty();
    }

    /** Takes experience if the account has that much; false (and nothing taken) otherwise. */
    public static boolean spendExperience(MinecraftServer server, UUID owner, long amount) {
        Account account = get(server, owner);
        if (account.experience < amount) {
            return false;
        }
        account.experience -= amount;
        AccountBook.get(server).setDirty();
        return true;
    }

    public static void setStage(MinecraftServer server, UUID owner, int stage) {
        get(server, owner).stage = Math.max(Account.FIRST_STAGE, Math.min(Account.LAST_STAGE, stage));
        AccountBook.get(server).setDirty();
    }

    public static void setResearch(MinecraftServer server, UUID owner, String node, int level) {
        get(server, owner).research.put(node, Math.max(0, level));
        AccountBook.get(server).setDirty();
    }

    /** Marks the save dirty after a change through {@link Account#ledger()}. */
    public static void changed(MinecraftServer server) {
        AccountBook.get(server).setDirty();
    }

    /** The last in-world day the daily step ran for (epoch day), or -1. */
    public static long lastDay(MinecraftServer server) {
        return AccountBook.get(server).lastDay;
    }

    public static void setLastDay(MinecraftServer server, long day) {
        AccountBook book = AccountBook.get(server);
        book.lastDay = day;
        book.setDirty();
    }

    /** Every account of the world, by owner. Read only. */
    public static Map<UUID, Account> all(MinecraftServer server) {
        return Collections.unmodifiableMap(AccountBook.get(server).accounts);
    }

    /** Changes the Ruf by {@code delta} points, kept between 0 and 100. */
    public static void addRuf(MinecraftServer server, @Nullable UUID owner, double delta) {
        if (owner == null || delta == 0) {
            return;
        }
        Account account = get(server, owner);
        account.ruf = Math.max(0, Math.min(100, account.ruf + delta));
        AccountBook.get(server).setDirty();
    }

    /** Files a notice with the account, dated today in the in-world calendar. */
    public static void notify(MinecraftServer server, @Nullable UUID owner, String key, Object... args) {
        if (owner == null) {
            return;
        }
        Account account = get(server, owner);
        long day = DataCenterApi.currentDate(server.overworld()).toEpochDay();
        account.notices.addFirst(new Notice(day, key, Arrays.stream(args).map(String::valueOf).toList()));
        while (account.notices.size() > Account.MAX_NOTICES) {
            account.notices.removeLast();
        }
        account.unread = Math.min(Account.MAX_NOTICES, account.unread + 1);
        AccountBook.get(server).setDirty();
    }

    /** The owner has seen every notice (they opened the notices in the Control Center). */
    public static void markRead(MinecraftServer server, UUID owner) {
        Account account = get(server, owner);
        if (account.unread != 0) {
            account.unread = 0;
            AccountBook.get(server).setDirty();
        }
    }

    /** Notes whether the world still holds a 1.x company, which 2.0 starts over from. */
    @SubscribeEvent
    static void onServerStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        Path data = server.getWorldPath(LevelResource.ROOT).resolve("data");
        boolean found = OLD_SAVES.stream().anyMatch(name -> Files.exists(data.resolve(name + ".dat")));
        AccountBook book = AccountBook.get(server);
        if (found && !book.had1x) {
            book.had1x = true;
            book.setDirty();
            LOGGER.info("This world has a company from Data Center AddOn 1.x. 2.0 starts companies over; "
                    + "money, hardware and blocks stay. The old saves are left in place but no longer read.");
        }
    }

    /** Tells each owner once that their 1.x company was not carried over. */
    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        AccountBook book = AccountBook.get(player.server);
        UUID owner = owner(player);
        Account account = get(player.server, owner);
        if (book.had1x && !account.told1x) {
            account.told1x = true;
            book.setDirty();
            OwnerMessages.toOwner(player.server, owner,
                    Component.translatable("data_center_addon.account.fresh_start").withStyle(ChatFormatting.GOLD));
        }
    }
}
