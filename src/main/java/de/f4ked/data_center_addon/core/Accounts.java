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
import java.util.List;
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
        AccountBook.get(server).setDirty();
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
