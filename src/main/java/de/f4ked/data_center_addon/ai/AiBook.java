package de.f4ked.data_center_addon.ai;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The AI jobs of every account: offers and running jobs. Saved with the world. */
public final class AiBook extends SavedData {
    private static final String NAME = "data_center_addon_ai";

    final Map<UUID, Account> accounts = new HashMap<>();

    public static AiBook get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(AiBook::new, AiBook::load, null), NAME);
    }

    Account account(UUID id) {
        return accounts.computeIfAbsent(id, k -> new Account());
    }

    static final class Account {
        final List<Job> offers = new ArrayList<>();
        final List<Job> active = new ArrayList<>();
        int nextId = 1;
        /** Last epoch day settled; -1 before the first. */
        long lastDay = -1;
    }

    static final class Job {
        final int id;
        final AiJobKind kind;
        /** Accelerator cards of the day it keeps busy. */
        final int cards;
        /** Training: compute ticks needed in all. Inference: compute per tick needed. */
        final double need;
        /** Training: days until the deadline. Inference: days it runs. */
        final int days;
        /** Training: paid at the end. Inference: paid per day met. */
        final long payCents;
        final long penaltyCents;
        /** Offer: last epoch day it can be taken. */
        long expiresDay;
        /** Running: epoch day it was accepted. */
        long startDay;
        /** Training: compute ticks done. */
        double progress;
        /** Inference: days met, missed days towards the next strike, strikes, today's samples. */
        int daysDone;
        int missedDays;
        int strikes;
        int samples;
        int samplesMet;
        /** Compute per tick it got in the last tick, for the screen. Not saved. */
        long lastCompute;

        Job(int id, AiJobKind kind, int cards, double need, int days, long payCents, long penaltyCents, long expiresDay) {
            this.id = id;
            this.kind = kind;
            this.cards = cards;
            this.need = need;
            this.days = days;
            this.payCents = payCents;
            this.penaltyCents = penaltyCents;
            this.expiresDay = expiresDay;
        }

        boolean training() {
            return kind.training;
        }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putInt("id", id);
            tag.putInt("kind", kind.ordinal());
            tag.putInt("cards", cards);
            tag.putDouble("need", need);
            tag.putInt("days", days);
            tag.putLong("pay", payCents);
            tag.putLong("penalty", penaltyCents);
            tag.putLong("expires", expiresDay);
            tag.putLong("start", startDay);
            tag.putDouble("progress", progress);
            tag.putInt("done", daysDone);
            tag.putInt("missed", missedDays);
            tag.putInt("strikes", strikes);
            tag.putInt("samples", samples);
            tag.putInt("met", samplesMet);
            return tag;
        }

        static Job load(CompoundTag tag) {
            Job job = new Job(tag.getInt("id"), AiJobKind.of(tag.getInt("kind")), tag.getInt("cards"), tag.getDouble("need"),
                    tag.getInt("days"), tag.getLong("pay"), tag.getLong("penalty"), tag.getLong("expires"));
            job.startDay = tag.getLong("start");
            job.progress = tag.getDouble("progress");
            job.daysDone = tag.getInt("done");
            job.missedDays = tag.getInt("missed");
            job.strikes = tag.getInt("strikes");
            job.samples = tag.getInt("samples");
            job.samplesMet = tag.getInt("met");
            return job;
        }
    }

    private static AiBook load(CompoundTag tag, HolderLookup.Provider registries) {
        AiBook book = new AiBook();
        for (Tag t : tag.getList("accounts", Tag.TAG_COMPOUND)) {
            CompoundTag a = (CompoundTag) t;
            if (!a.hasUUID("id")) {
                continue;
            }
            Account account = new Account();
            account.nextId = Math.max(1, a.getInt("nextId"));
            account.lastDay = a.contains("lastDay") ? a.getLong("lastDay") : -1;
            for (Tag o : a.getList("offers", Tag.TAG_COMPOUND)) {
                account.offers.add(Job.load((CompoundTag) o));
            }
            for (Tag o : a.getList("active", Tag.TAG_COMPOUND)) {
                account.active.add(Job.load((CompoundTag) o));
            }
            book.accounts.put(a.getUUID("id"), account);
        }
        return book;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        accounts.forEach((id, account) -> {
            CompoundTag a = new CompoundTag();
            a.putUUID("id", id);
            a.putInt("nextId", account.nextId);
            a.putLong("lastDay", account.lastDay);
            ListTag offers = new ListTag();
            account.offers.forEach(j -> offers.add(j.save()));
            a.put("offers", offers);
            ListTag active = new ListTag();
            account.active.forEach(j -> active.add(j.save()));
            a.put("active", active);
            list.add(a);
        });
        tag.put("accounts", list);
        return tag;
    }
}
