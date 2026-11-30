package de.f4ked.data_center_addon.hosting.company;

import de.f4ked.data_center_addon.hosting.contract.ContractRarity;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Each account's company ({@link CompanyService}): level, experience, research, the month's goals and the
 * large customer project. Stored with the overworld.
 */
public final class CompanyBook extends SavedData {
    private static final String NAME = "data_center_addon_company";
    /** Days of rack income the reference income is averaged over. */
    static final int INCOME_DAYS = 7;

    private final Map<UUID, Account> accounts = new HashMap<>();

    public static final class Account {
        /** Whether the starting level was set (established companies start higher). */
        boolean seeded;
        int level = 1;
        /** Experience towards the next level. */
        long xp;
        int points;
        final int[] research = new int[Research.values().length];
        final List<Goal> goals = new ArrayList<>();
        /** Year * 12 + month of the goals; -1 before the first. */
        int goalMonth = -1;
        boolean setBonus;
        /** Rack income of the last days (newest last) and of the running day, in cents. */
        final List<Double> dailyIncome = new ArrayList<>();
        double todayIncome;
        /** Operations research bonus earned but not yet paid (fractions of a cent). */
        double bonusOwed;
        @Nullable
        Project offer;
        @Nullable
        Project active;
        /** Epoch day from which a new project offer can come. */
        long nextOfferDay;
        int projectsDone;
        int nextId = 1;
        /** Epoch day of the last settled in-game day; -1 before the first. */
        long lastDay = -1;
    }

    /** A goal of the month; see {@link CompanyService.GoalKind}. */
    public static final class Goal {
        final CompanyService.GoalKind kind;
        final int param;
        final long target;
        long progress;
        final long rewardCents;
        final int rewardXp;
        boolean done;

        Goal(CompanyService.GoalKind kind, int param, long target, long rewardCents, int rewardXp) {
            this.kind = kind;
            this.param = param;
            this.target = target;
            this.rewardCents = rewardCents;
            this.rewardXp = rewardXp;
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("kind", kind.name());
            t.putInt("param", param);
            t.putLong("target", target);
            t.putLong("progress", progress);
            t.putLong("reward", rewardCents);
            t.putInt("xp", rewardXp);
            t.putBoolean("done", done);
            return t;
        }

        @Nullable
        static Goal load(CompoundTag t) {
            CompanyService.GoalKind kind = CompanyService.GoalKind.byName(t.getString("kind"));
            if (kind == null) {
                return null;
            }
            Goal g = new Goal(kind, t.getInt("param"), t.getLong("target"), t.getLong("reward"), t.getInt("xp"));
            g.progress = t.getLong("progress");
            g.done = t.getBoolean("done");
            return g;
        }
    }

    /** A large customer project: offered, then its stages one after the other. */
    public static final class Project {
        final int id;
        final int kind;
        final int client;
        final ContractRarity rarity;
        final List<Stage> stages;
        int current;
        final long finalCents;
        final int renown;
        final int xp;
        final int points;
        /** Offer: last epoch day it can be accepted. */
        final long expiresDay;

        Project(int id, int kind, int client, ContractRarity rarity, List<Stage> stages, long finalCents, int renown, int xp,
                int points, long expiresDay) {
            this.id = id;
            this.kind = kind;
            this.client = client;
            this.rarity = rarity;
            this.stages = stages;
            this.finalCents = finalCents;
            this.renown = renown;
            this.xp = xp;
            this.points = points;
            this.expiresDay = expiresDay;
        }

        @Nullable
        Stage stage() {
            return current < stages.size() ? stages.get(current) : null;
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("id", id);
            t.putInt("kind", kind);
            t.putInt("client", client);
            t.putInt("rarity", rarity.ordinal());
            ListTag list = new ListTag();
            for (Stage s : stages) {
                list.add(s.save());
            }
            t.put("stages", list);
            t.putInt("current", current);
            t.putLong("final", finalCents);
            t.putInt("renown", renown);
            t.putInt("xp", xp);
            t.putInt("points", points);
            t.putLong("expires", expiresDay);
            return t;
        }

        @Nullable
        static Project load(CompoundTag t) {
            List<Stage> stages = new ArrayList<>();
            for (Tag raw : t.getList("stages", Tag.TAG_COMPOUND)) {
                Stage s = Stage.load((CompoundTag) raw);
                if (s == null) {
                    return null;
                }
                stages.add(s);
            }
            if (stages.isEmpty()) {
                return null;
            }
            Project p = new Project(t.getInt("id"), t.getInt("kind"), t.getInt("client"), ContractRarity.of(t.getInt("rarity")),
                    stages, t.getLong("final"), t.getInt("renown"), t.getInt("xp"), t.getInt("points"), t.getLong("expires"));
            p.current = t.getInt("current");
            return p;
        }
    }

    /** One stage of a project; see {@link CompanyService.StageKind}. */
    public static final class Stage {
        final CompanyService.StageKind kind;
        /** Reservation: {@code HostingProduct} ordinal, -1 before the stage starts. */
        int product = -1;
        long target;
        long progress;
        /** Reservation: days the places must be kept free. */
        final int need;
        final int deadline;
        int daysUsed;
        final long payCents;
        /** Today's samples of a reservation. */
        int samples;
        int samplesMet;
        /** Whether the last measured day was met; days skipped by sleeping end the same way. Not saved. */
        boolean lastMet = true;

        Stage(CompanyService.StageKind kind, int need, int deadline, long payCents) {
            this.kind = kind;
            this.need = need;
            this.deadline = deadline;
            this.payCents = payCents;
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("kind", kind.name());
            t.putInt("product", product);
            t.putLong("target", target);
            t.putLong("progress", progress);
            t.putInt("need", need);
            t.putInt("deadline", deadline);
            t.putInt("used", daysUsed);
            t.putLong("pay", payCents);
            t.putInt("samples", samples);
            t.putInt("met", samplesMet);
            return t;
        }

        @Nullable
        static Stage load(CompoundTag t) {
            CompanyService.StageKind kind = CompanyService.StageKind.byName(t.getString("kind"));
            if (kind == null) {
                return null;
            }
            Stage s = new Stage(kind, t.getInt("need"), t.getInt("deadline"), t.getLong("pay"));
            s.product = t.getInt("product");
            s.target = t.getLong("target");
            s.progress = t.getLong("progress");
            s.daysUsed = t.getInt("used");
            s.samples = t.getInt("samples");
            s.samplesMet = t.getInt("met");
            return s;
        }
    }

    public static CompanyBook get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(CompanyBook::new, CompanyBook::load, null), NAME);
    }

    public Account account(UUID account) {
        return accounts.computeIfAbsent(account, a -> {
            setDirty();
            return new Account();
        });
    }

    Map<UUID, Account> accounts() {
        return accounts;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Account> entry : accounts.entrySet()) {
            Account a = entry.getValue();
            CompoundTag t = new CompoundTag();
            t.putUUID("account", entry.getKey());
            t.putBoolean("seeded", a.seeded);
            t.putInt("level", a.level);
            t.putLong("xp", a.xp);
            t.putInt("points", a.points);
            CompoundTag research = new CompoundTag();
            for (Research r : Research.values()) {
                research.putInt(r.name(), a.research[r.ordinal()]);
            }
            t.put("research", research);
            ListTag goals = new ListTag();
            for (Goal g : a.goals) {
                goals.add(g.save());
            }
            t.put("goals", goals);
            t.putInt("goalMonth", a.goalMonth);
            t.putBoolean("setBonus", a.setBonus);
            ListTag income = new ListTag();
            for (double d : a.dailyIncome) {
                CompoundTag it = new CompoundTag();
                it.putDouble("n", d);
                income.add(it);
            }
            t.put("income", income);
            t.putDouble("todayIncome", a.todayIncome);
            t.putDouble("bonusOwed", a.bonusOwed);
            if (a.offer != null) {
                t.put("offer", a.offer.save());
            }
            if (a.active != null) {
                t.put("active", a.active.save());
            }
            t.putLong("nextOfferDay", a.nextOfferDay);
            t.putInt("projectsDone", a.projectsDone);
            t.putInt("nextId", a.nextId);
            t.putLong("lastDay", a.lastDay);
            list.add(t);
        }
        tag.put("accounts", list);
        return tag;
    }

    static CompanyBook load(CompoundTag tag, HolderLookup.Provider registries) {
        CompanyBook book = new CompanyBook();
        for (Tag raw : tag.getList("accounts", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) raw;
            Account a = new Account();
            a.seeded = t.getBoolean("seeded");
            a.level = Math.max(1, t.getInt("level"));
            a.xp = t.getLong("xp");
            a.points = t.getInt("points");
            CompoundTag research = t.getCompound("research");
            for (Research r : Research.values()) {
                a.research[r.ordinal()] = Math.max(0, Math.min(r.max, research.getInt(r.name())));
            }
            for (Tag gt : t.getList("goals", Tag.TAG_COMPOUND)) {
                Goal g = Goal.load((CompoundTag) gt);
                if (g != null) {
                    a.goals.add(g);
                }
            }
            a.goalMonth = t.contains("goalMonth") ? t.getInt("goalMonth") : -1;
            a.setBonus = t.getBoolean("setBonus");
            for (Tag it : t.getList("income", Tag.TAG_COMPOUND)) {
                a.dailyIncome.add(((CompoundTag) it).getDouble("n"));
            }
            a.todayIncome = t.getDouble("todayIncome");
            a.bonusOwed = t.getDouble("bonusOwed");
            if (t.contains("offer")) {
                a.offer = Project.load(t.getCompound("offer"));
            }
            if (t.contains("active")) {
                a.active = Project.load(t.getCompound("active"));
            }
            a.nextOfferDay = t.getLong("nextOfferDay");
            a.projectsDone = t.getInt("projectsDone");
            a.nextId = Math.max(1, t.getInt("nextId"));
            a.lastDay = t.contains("lastDay") ? t.getLong("lastDay") : -1;
            book.accounts.put(t.getUUID("account"), a);
        }
        return book;
    }
}
