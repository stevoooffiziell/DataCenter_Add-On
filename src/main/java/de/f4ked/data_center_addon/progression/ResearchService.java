package de.f4ked.data_center_addon.progression;

import de.f4ked.data_center_addon.economy.Bookkeeping;
import de.f4ked.data_center_addon.economy.Item;
import com.example.datacenter.api.DataCenterApi;
import com.example.datacenter.wallet.OwnerMessages;
import de.f4ked.data_center_addon.Config;
import de.f4ked.data_center_addon.core.Account;
import de.f4ked.data_center_addon.core.Accounts;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Buying research and reading its levels. */
public final class ResearchService {
    /** How long a machine keeps its owner's research level before asking again, in game ticks. */
    private static final long CACHE_TICKS = 100;
    private static final Map<String, long[]> CACHE = new ConcurrentHashMap<>();

    private ResearchService() {
    }

    /** Why a purchase did or did not happen. */
    public enum Result {
        DONE, MAXED, STAGE, EXPERIENCE, MONEY;

        public String key() {
            return "data_center_addon.research.result." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static int level(MinecraftServer server, @Nullable UUID owner, Research node) {
        return owner == null ? 0 : Accounts.get(server, owner).research(node.name());
    }

    /**
     * The research level of the company that owns the block at {@code pos}, for machines that ask every
     * tick: cached for a few seconds per block and node.
     */
    public static int levelAt(Level level, BlockPos pos, Research node) {
        if (!(level instanceof ServerLevel server)) {
            return 0;
        }
        String key = level.dimension().location() + "|" + pos.asLong() + "|" + node.ordinal();
        long now = level.getGameTime();
        long[] cached = CACHE.get(key);
        if (cached != null && now < cached[1]) {
            return (int) cached[0];
        }
        UUID owner = DataCenterApi.accountAt(server, pos);
        int value = level(server.getServer(), owner, node);
        CACHE.put(key, new long[] {value, now + CACHE_TICKS});
        if (CACHE.size() > 50_000) {
            CACHE.clear();
        }
        return value;
    }

    /** Money the next level costs, in cents. */
    public static long cents(Research node, int nextLevel) {
        return Math.round(node.baseCents(nextLevel) * Config.researchCost());
    }

    /** What stops the owner from buying the next level, or {@link Result#DONE} if nothing does. */
    public static Result check(ServerLevel level, UUID owner, Research node) {
        Account account = Accounts.get(level.getServer(), owner);
        int next = account.research(node.name()) + 1;
        if (next > node.max) {
            return Result.MAXED;
        }
        if (account.stage() < node.stage) {
            return Result.STAGE;
        }
        if (account.experience() < node.experience(next)) {
            return Result.EXPERIENCE;
        }
        if (DataCenterApi.balanceCents(level, owner) < cents(node, next)) {
            return Result.MONEY;
        }
        return Result.DONE;
    }

    /** Buys the next level of {@code node} for the owner, and tells them how it went. */
    public static Result buy(ServerLevel level, UUID owner, Research node) {
        MinecraftServer server = level.getServer();
        Result result = check(level, owner, node);
        int next = level(server, owner, node) + 1;
        if (result == Result.DONE) {
            long cost = cents(node, next);
            long experience = node.experience(next);
            if (!DataCenterApi.withdraw(level, owner, cost)) {
                result = Result.MONEY;
            } else if (!Accounts.spendExperience(server, owner, experience)) {
                DataCenterApi.deposit(level, owner, cost);
                result = Result.EXPERIENCE;
            } else {
                Bookkeeping.record(level, owner, Item.RESEARCH, -cost);
                Accounts.setResearch(server, owner, node.name(), next);
                CACHE.clear();
                Accounts.notify(server, owner, "data_center_addon.research.msg.done", node.key(), next);
                OwnerMessages.toOwner(server, owner, Component.translatable("data_center_addon.research.msg.done",
                        Component.translatable(node.key()), next).withStyle(ChatFormatting.AQUA));
                return Result.DONE;
            }
        }
        OwnerMessages.toOwner(server, owner, Component.translatable(result.key(), Component.translatable(node.key()),
                node.stage, node.experience(Math.min(next, node.max))).withStyle(ChatFormatting.RED));
        return result;
    }
}
