package de.f4ked.data_center_addon.core;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Every account of the world, in the add-on's one save ({@code data/data_center_addon_accounts.dat}). It
 * carries a format version: a later change of the format converts it on loading instead of adding
 * another save.
 */
public final class AccountBook extends SavedData {
    private static final String NAME = "data_center_addon_accounts";
    /** The format this code writes. */
    static final int FORMAT = 1;

    final Map<UUID, Account> accounts = new HashMap<>();
    /** Whether the world had a 1.x company save when 2.0 first ran, which was not carried over. */
    boolean had1x;
    /** The last in-world day (epoch day) the daily step ran for; -1 before the first. */
    long lastDay = -1;

    static AccountBook get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(AccountBook::new, AccountBook::load, null), NAME);
    }

    private static AccountBook load(CompoundTag tag, HolderLookup.Provider registries) {
        AccountBook book = new AccountBook();
        book.had1x = tag.getBoolean("had1x");
        book.lastDay = tag.contains("lastDay") ? tag.getLong("lastDay") : -1;
        // a newer format than this code knows is read as far as it goes; older ones convert here
        CompoundTag accounts = tag.getCompound("accounts");
        for (String key : accounts.getAllKeys()) {
            try {
                book.accounts.put(UUID.fromString(key), Account.load(accounts.getCompound(key)));
            } catch (IllegalArgumentException ignored) {
                // not an account id
            }
        }
        return book;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("format", FORMAT);
        tag.putBoolean("had1x", had1x);
        tag.putLong("lastDay", lastDay);
        CompoundTag accounts = new CompoundTag();
        this.accounts.forEach((id, account) -> accounts.put(id.toString(), account.save()));
        tag.put("accounts", accounts);
        return tag;
    }
}
