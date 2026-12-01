package de.f4ked.data_center_addon.ai;

import de.f4ked.data_center_addon.progression.Research;
import de.f4ked.data_center_addon.progression.ResearchService;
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

/** The AI side of every account: job offers and running jobs and own models. Saved with the world. */
public final class AiBook extends SavedData {
    private static final String NAME = "data_center_addon_ai";

    final Map<UUID, Account> accounts = new HashMap<>();

    /** The server the book belongs to; set on every {@link #get}, for the accounts' research levels. */
    private MinecraftServer server;

    public static AiBook get(MinecraftServer server) {
        AiBook book = server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(AiBook::new, AiBook::load, null), NAME);
        if (book.server != server) {
            book.server = server;
            book.accounts.forEach((id, account) -> account.attach(server, id));
        }
        return book;
    }

    Account account(UUID id) {
        Account account = accounts.computeIfAbsent(id, k -> new Account());
        account.attach(server, id);
        return account;
    }

    static final class Account {
        final List<Job> offers = new ArrayList<>();
        final List<Job> active = new ArrayList<>();
        final List<Model> models = new ArrayList<>();
        int nextId = 1;
        int nextModelId = 1;
        /** AI jobs finished. */
        int jobsDone;
        /** Last epoch day settled; -1 before the first. */
        long lastDay = -1;

        /** The company the account belongs to, for its research levels; not saved. */
        private MinecraftServer server;
        private UUID owner;

        void attach(MinecraftServer server, UUID owner) {
            this.server = server;
            this.owner = owner;
        }

        /** The company's level of an AI research node (the one research tree, {@link Research}). */
        int research(Research r) {
            return server == null ? 0 : ResearchService.level(server, owner, r);
        }

        /** The model in training, or null. */
        Model training() {
            for (Model m : models) {
                if (!m.done) {
                    return m;
                }
            }
            return null;
        }
    }

    /**
     * An own model: first it trains on the compute left over by the jobs, then it is sold as an API that needs
     * a steady rate of compute and pays every day for the share of the day it was served.
     */
    static final class Model {
        final int id;
        final AiModelSize size;
        /** The era it was trained in; it loses value with every newer one. */
        final AiJobKind.Era era;
        /** Compute ticks the training needs in all, and compute per tick it takes at most. */
        final double need;
        final double rate;
        /** Training data wanted, in GB. */
        final double dataGb;
        double progress;
        /** Sum of the data share over the training ticks, and those ticks: the quality comes from the average. */
        double dataSum;
        long dataTicks;
        boolean done;
        /** Set when the training is done: quality 0..1, compute per tick the API needs, pay per full day. */
        float quality;
        double serveNeed;
        long payCents;
        long finishedDay;
        long earnedCents;
        /** Today's samples of the API being served (the share of compute it got). */
        int samples;
        double servedSum;
        /** Share of the last measured day the API was served; a skipped day is paid like it. */
        float share = 1;
        /** Compute per tick it got in the last tick, for the screen. Not saved. */
        long lastCompute;

        Model(int id, AiModelSize size, AiJobKind.Era era, double need, double rate, double dataGb) {
            this.id = id;
            this.size = size;
            this.era = era;
            this.need = need;
            this.rate = rate;
            this.dataGb = dataGb;
        }

        double dataShare() {
            return dataTicks == 0 ? 0 : dataSum / dataTicks;
        }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putInt("id", id);
            tag.putInt("size", size.ordinal());
            tag.putInt("era", era.ordinal());
            tag.putDouble("need", need);
            tag.putDouble("rate", rate);
            tag.putDouble("data", dataGb);
            tag.putDouble("progress", progress);
            tag.putDouble("dataSum", dataSum);
            tag.putLong("dataTicks", dataTicks);
            tag.putBoolean("done", done);
            tag.putFloat("quality", quality);
            tag.putDouble("serve", serveNeed);
            tag.putLong("pay", payCents);
            tag.putLong("finished", finishedDay);
            tag.putLong("earned", earnedCents);
            tag.putInt("samples", samples);
            tag.putDouble("served", servedSum);
            tag.putFloat("share", share);
            return tag;
        }

        static Model load(CompoundTag tag) {
            AiJobKind.Era[] eras = AiJobKind.Era.values();
            Model m = new Model(tag.getInt("id"), AiModelSize.of(tag.getInt("size")),
                    eras[Math.max(0, Math.min(eras.length - 1, tag.getInt("era")))],
                    tag.getDouble("need"), tag.getDouble("rate"), tag.getDouble("data"));
            m.progress = tag.getDouble("progress");
            m.dataSum = tag.getDouble("dataSum");
            m.dataTicks = tag.getLong("dataTicks");
            m.done = tag.getBoolean("done");
            m.quality = tag.getFloat("quality");
            m.serveNeed = tag.getDouble("serve");
            m.payCents = tag.getLong("pay");
            m.finishedDay = tag.getLong("finished");
            m.earnedCents = tag.getLong("earned");
            m.samples = tag.getInt("samples");
            m.servedSum = tag.getDouble("served");
            m.share = tag.contains("share") ? tag.getFloat("share") : 1;
            return m;
        }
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
            account.nextModelId = Math.max(1, a.getInt("nextModelId"));
            account.jobsDone = a.getInt("jobsDone");
            for (Tag o : a.getList("models", Tag.TAG_COMPOUND)) {
                account.models.add(Model.load((CompoundTag) o));
            }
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
            a.putInt("nextModelId", account.nextModelId);
            a.putInt("jobsDone", account.jobsDone);
            ListTag models = new ListTag();
            account.models.forEach(m -> models.add(m.save()));
            a.put("models", models);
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
