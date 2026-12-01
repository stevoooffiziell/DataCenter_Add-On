package de.f4ked.data_center_addon.hosting.company;

import de.f4ked.data_center_addon.hosting.GamePace;
import com.example.datacenter.api.DataCenterApi;
import com.example.datacenter.hosting.HostingCustomers;
import com.example.datacenter.hosting.HostingProduct;
import com.example.datacenter.wallet.OwnerMessages;
import de.f4ked.data_center_addon.Config;
import de.f4ked.data_center_addon.Data_center_addon;
import de.f4ked.data_center_addon.hosting.Money;
import de.f4ked.data_center_addon.hosting.contract.ContractRarity;
import de.f4ked.data_center_addon.hosting.contract.ContractService;
import de.f4ked.data_center_addon.hosting.reputation.ClassRules;
import de.f4ked.data_center_addon.hosting.reputation.CustomerTier;
import de.f4ked.data_center_addon.hosting.reputation.Renown;
import de.f4ked.data_center_addon.hosting.reputation.ReputationService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The company behind the hosting business: what keeps a running data center busy once the racks work.
 * <ul>
 *   <li><b>Level and experience</b>: finished contracts, goals, project stages, milestones and every day with
 *       rack income bring experience; every level brings a research point.</li>
 *   <li><b>Monthly goals</b>: three goals per calendar month (revenue, contracts, a rare contract, customers,
 *       Ruf, a project stage), each paying money and experience; all three bring an extra research point.
 *       The targets follow the company's own figures, so they stay a stretch at every size.</li>
 *   <li><b>Research</b> ({@link Research}): spends research points and money on lasting upgrades.</li>
 *   <li><b>Large customer projects</b> (from level {@link #PROJECT_LEVEL}): an offer now and then; once
 *       accepted, three to five stages one after the other, each with a deadline: keep places free, win
 *       customers, earn revenue, finish contracts. Every stage pays; the last one a big bonus, renown and a
 *       research point. A missed deadline ends the project and costs renown.</li>
 * </ul>
 * Runs once a second and once per in-game day; the racks report their income through {@code StartupService}.
 */
@EventBusSubscriber(modid = Data_center_addon.MODID)
public final class CompanyService {
    public static final int MAX_LEVEL = 30;
    /** Company level from which large customer projects are offered. */
    public static final int PROJECT_LEVEL = 3;
    private static final int SAMPLE_TICKS = 20;
    /** Minecraft days a large project offer stays open. */
    private static final double OFFER_MC_DAYS = 1.0;
    /** Days after a project ends before the next offer can come (twice as long after a failure). */
    private static final int PROJECT_COOLDOWN = 5;
    /** Chance per day of a new offer once one may come. */
    private static final float OFFER_CHANCE = 0.35f;
    /** Project names: lang keys company.project.kind.N. */
    public static final int PROJECT_KINDS = 8;
    private static final double DAY_SHARE = 0.8;
    /** Experience for a day with rack income. */
    private static final int DAY_XP = 3;
    /** How steeply the experience per level grows (150 * level^x). */
    private static final double XP_EXPONENT = 1.3;
    /** Rack income per day assumed while a company has none yet, in cents (for the revenue targets). */
    private static final double MIN_DAILY_INCOME = 20_00;
    /** Monthly revenue goal: this much more than the average income of the last days. */
    private static final double REVENUE_GROWTH = 1.05;
    /** Monthly customer goal: this much more than today (at least five customers more). */
    private static final double CUSTOMER_GROWTH = 1.08;
    /** A goal pays this many days of reference income. */
    private static final double GOAL_REWARD_DAYS = 2.0;

    /** Rack income per account since the last sample, in cents; reported by {@code StartupService}. */
    private static final Map<UUID, Double> INCOME = new HashMap<>();

    public enum Action { RESEARCH, ACCEPT_PROJECT, ABANDON_PROJECT }

    /** What a goal of the month asks for. */
    public enum GoalKind {
        /** Earn this much rack income (cents) in the month. */
        REVENUE,
        /** Finish this many contracts. */
        CONTRACTS,
        /** Accept a contract of at least this rarity ({@code param}). */
        RARE_CONTRACT,
        /** Have this many customers. */
        CUSTOMERS,
        /** Reach this Ruf (per mille). */
        RUF,
        /** Finish a stage of a large customer project. */
        PROJECT_STAGE;

        @Nullable
        static GoalKind byName(String name) {
            for (GoalKind k : values()) {
                if (k.name().equals(name)) {
                    return k;
                }
            }
            return null;
        }

        public String key() {
            return "data_center_addon.company.goal." + name().toLowerCase(Locale.ROOT);
        }
    }

    /** What a project stage asks for. */
    public enum StageKind {
        /** Keep places of one product free for a number of days (on top of the running contracts). */
        RESERVE,
        /** Have this many customers. */
        CUSTOMERS,
        /** Earn this much rack income during the stage. */
        REVENUE,
        /** Finish this many contracts during the stage. */
        CONTRACTS;

        @Nullable
        static StageKind byName(String name) {
            for (StageKind k : values()) {
                if (k.name().equals(name)) {
                    return k;
                }
            }
            return null;
        }

        public String key() {
            return "data_center_addon.company.stage." + name().toLowerCase(Locale.ROOT);
        }
    }

    private CompanyService() {
    }

    // ------------------------------------------------------------------ figures

    /** Experience level {@code level} needs to reach the next one. */
    public static long xpForNext(int level) {
        return level >= MAX_LEVEL ? 0 : Math.round(150 * Math.pow(level, XP_EXPONENT));
    }

    /** Level of a research of the account (0 with company progression off). */
    public static int research(MinecraftServer server, @Nullable UUID account, Research research) {
        if (account == null || !Config.companyProgression()) {
            return 0;
        }
        CompanyBook.Account a = CompanyBook.get(server).accounts().get(account);
        return a == null ? 0 : a.research[research.ordinal()];
    }

    /** Customer classes the rarity chances are shifted by (Scouting research). */
    public static double scoutingClasses(MinecraftServer server, @Nullable UUID account) {
        return Research.SCOUTING.effect(research(server, account, Research.SCOUTING));
    }

    /** Places a running project stage keeps free, by product; empty without one. */
    public static Map<HostingProduct, Integer> reserved(MinecraftServer server, UUID account) {
        if (!Config.projects()) {
            return Map.of();
        }
        CompanyBook.Account a = CompanyBook.get(server).accounts().get(account);
        CompanyBook.Stage s = a == null || a.active == null ? null : a.active.stage();
        if (s == null || s.kind != StageKind.RESERVE || s.product < 0) {
            return Map.of();
        }
        Map<HostingProduct, Integer> map = new EnumMap<>(HostingProduct.class);
        map.put(HostingProduct.values()[s.product], (int) s.target);
        return map;
    }

    /** Money the next level of a research costs, in cents. */
    static long researchCents(Research r, int nextLevel) {
        return Math.round(r.baseCents(nextLevel) * Config.researchCost());
    }

    /** Average rack income per day of the last days, in cents (0 before the first day). */
    private static double averageIncome(CompanyBook.Account a) {
        if (a.dailyIncome.isEmpty()) {
            return a.todayIncome;
        }
        double sum = 0;
        for (double d : a.dailyIncome) {
            sum += d;
        }
        return sum / a.dailyIncome.size();
    }

    /** The income rewards are measured against: the average, but at least a floor for the customer class. */
    private static double referenceIncome(CompanyBook.Account a, CustomerTier tier) {
        return Math.max(averageIncome(a), 300_00 * tier.income);
    }

    private static double totalCustomers(ServerLevel level, UUID id) {
        HostingCustomers customers = HostingCustomers.get(level);
        double total = 0;
        for (HostingProduct p : HostingProduct.values()) {
            total += customers.total(id, p);
        }
        return total;
    }

    private static int monthKey(LocalDate date) {
        return date.getYear() * 12 + date.getMonthValue() - 1;
    }

    /** 1..20 as they are, then to 5s, then to 10s, 50s, 100s ... (two significant digits above 100). */
    static long nice(double n) {
        long v = Math.max(1, Math.round(n));
        if (v <= 20) {
            return v;
        }
        if (v <= 100) {
            return Math.round(v / 5.0) * 5;
        }
        long step = (long) Math.pow(10, Math.floor(Math.log10(v)) - 1);
        return Math.round((double) v / step) * step;
    }

    /** Cents rounded to two significant digits of whole dollars. */
    private static long niceCents(double cents) {
        return nice(cents / 100.0) * 100;
    }

    // ------------------------------------------------------------------ hooks

    /** Rack income of one account since the last sample; called by {@code StartupService} once a second. */
    public static void income(UUID account, double cents) {
        if (cents > 0) {
            INCOME.merge(account, cents, Double::sum);
        }
    }

    /** A contract was finished: experience, goals and project stages. */
    public static void contractCompleted(ServerLevel level, UUID id, ContractRarity rarity, boolean mini) {
        if (!Config.companyProgression()) {
            return;
        }
        CompanyBook book = CompanyBook.get(level.getServer());
        CompanyBook.Account a = book.account(id);
        int tier = ClassRules.tier(level.getServer(), id).ordinal();
        addXp(level, id, a, mini ? 3 : 8 * rarity.reputation * (1 + tier * 0.3));
        for (CompanyBook.Goal g : a.goals) {
            if (g.kind == GoalKind.CONTRACTS) {
                g.progress++;
            }
        }
        CompanyBook.Stage s = a.active == null ? null : a.active.stage();
        if (s != null && s.kind == StageKind.CONTRACTS) {
            s.progress++;
        }
        checkGoals(level, id, a);
        checkStage(level, id, a, DataCenterApi.currentDate(level).toEpochDay());
        book.setDirty();
    }

    /**
     * A contract offer was accepted: the goal for a rare contract counts accepted ones, since the rare
     * contracts of the higher classes run longer than a month.
     */
    public static void contractAccepted(ServerLevel level, UUID id, ContractRarity rarity) {
        if (!Config.companyProgression()) {
            return;
        }
        CompanyBook book = CompanyBook.get(level.getServer());
        CompanyBook.Account a = book.account(id);
        for (CompanyBook.Goal g : a.goals) {
            if (g.kind == GoalKind.RARE_CONTRACT && rarity.ordinal() >= g.param) {
                g.progress++;
            }
        }
        checkGoals(level, id, a);
        book.setDirty();
    }

    /** An AI job of this many accelerator cards was finished: experience. */
    public static void aiJobCompleted(ServerLevel level, UUID id, int cards) {
        if (!Config.companyProgression()) {
            return;
        }
        CompanyBook book = CompanyBook.get(level.getServer());
        addXp(level, id, book.account(id), 4 + 2 * Math.sqrt(cards));
        book.setDirty();
    }

    /** A milestone was reached: experience. */
    public static void milestone(ServerLevel level, UUID id, int renown) {
        if (!Config.companyProgression()) {
            return;
        }
        CompanyBook book = CompanyBook.get(level.getServer());
        addXp(level, id, book.account(id), 25 + renown);
        book.setDirty();
    }

    @SubscribeEvent
    static void onServerStopped(ServerStoppedEvent event) {
        INCOME.clear();
    }

    // ------------------------------------------------------------------ experience

    /** Experience multiplier of the account: config and Training research. */
    private static double xpFactor(CompanyBook.Account a) {
        return Config.companyXp() * (1 + Research.TRAINING.effect(a.research[Research.TRAINING.ordinal()]) / 100);
    }

    private static void addXp(ServerLevel level, UUID id, CompanyBook.Account a, double base) {
        grantXp(level, id, a, Math.round(base * xpFactor(a)));
    }

    /** Adds experience as it is (already multiplied) and raises the level as far as it reaches. */
    private static void grantXp(ServerLevel level, UUID id, CompanyBook.Account a, long amount) {
        if (amount <= 0 || a.level >= MAX_LEVEL) {
            return;
        }
        a.xp += amount;
        while (a.level < MAX_LEVEL && a.xp >= xpForNext(a.level)) {
            a.xp -= xpForNext(a.level);
            a.level++;
            a.points++;
            OwnerMessages.toOwner(level.getServer(), id, Component.translatable("data_center_addon.company.msg.level", a.level)
                    .withStyle(ChatFormatting.AQUA));
            if (a.level == PROJECT_LEVEL && Config.projects()) {
                OwnerMessages.toOwner(level.getServer(), id, Component.translatable("data_center_addon.company.msg.projects_unlocked")
                        .withStyle(ChatFormatting.AQUA));
            }
        }
        if (a.level >= MAX_LEVEL) {
            a.xp = 0;
        }
    }

    /** An established company starts at a level that fits its customer class, with the research points of it. */
    private static void seed(MinecraftServer server, UUID id, CompanyBook.Account a) {
        if (a.seeded) {
            return;
        }
        a.seeded = true;
        int tier = ClassRules.tier(server, id).ordinal();
        a.level = Math.min(MAX_LEVEL, 1 + 2 * tier);
        a.points = a.level - 1;
    }

    // ------------------------------------------------------------------ tick

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % SAMPLE_TICKS != 0) {
            return;
        }
        if (!Config.companyProgression()) {
            INCOME.clear();
            return;
        }
        ServerLevel level = server.overworld();
        CompanyBook book = CompanyBook.get(server);
        LocalDate date = DataCenterApi.currentDate(level);
        long today = date.toEpochDay();

        Set<UUID> ids = new HashSet<>(book.accounts().keySet());
        ids.addAll(INCOME.keySet());
        for (UUID id : ids) {
            CompanyBook.Account a = book.account(id);
            seed(server, id, a);
            double cents = INCOME.getOrDefault(id, 0.0);
            if (cents > 0) {
                earn(a, cents);
            }
            if (a.lastDay < 0) {
                a.lastDay = today;
            } else if (today > a.lastDay) {
                int days = (int) Math.min(GamePace.catchUpDays(), today - a.lastDay);
                for (int i = 0; i < days; i++) {
                    settleDay(level, id, a, a.lastDay + i + 1);
                }
                a.lastDay = today;
            }
            if (a.goalMonth != monthKey(date)) {
                newGoals(level, id, a, date);
            }
            sample(level, id, a);
            checkGoals(level, id, a);
            checkStage(level, id, a, today);
            payBonus(level, id, a);
        }
        INCOME.clear();
        book.setDirty();
    }

    /** Rack income of one sample: the day's income, revenue goals and stages, the Operations bonus. */
    private static void earn(CompanyBook.Account a, double cents) {
        a.todayIncome += cents;
        for (CompanyBook.Goal g : a.goals) {
            if (g.kind == GoalKind.REVENUE && !g.done) {
                g.progress += Math.round(cents);
            }
        }
        CompanyBook.Stage s = a.active == null ? null : a.active.stage();
        if (s != null && s.kind == StageKind.REVENUE) {
            s.progress += Math.round(cents);
        }
        a.bonusOwed += cents * Research.OPERATIONS.effect(a.research[Research.OPERATIONS.ordinal()]) / 100;
    }

    private static void payBonus(ServerLevel level, UUID id, CompanyBook.Account a) {
        long bonus = (long) Math.floor(a.bonusOwed);
        if (bonus > 0) {
            DataCenterApi.deposit(level, id, bonus);
            a.bonusOwed -= bonus;
        }
    }

    /** Once a second: customers and Ruf for goals and stages, the reservation of a running stage. */
    private static void sample(ServerLevel level, UUID id, CompanyBook.Account a) {
        long customers = (long) Math.floor(totalCustomers(level, id));
        for (CompanyBook.Goal g : a.goals) {
            if (g.done) {
                continue;
            }
            if (g.kind == GoalKind.CUSTOMERS) {
                g.progress = customers;
            } else if (g.kind == GoalKind.RUF) {
                g.progress = Math.round(ReputationService.ruf(level.getServer(), id) * 1000);
            }
        }
        CompanyBook.Stage s = a.active == null ? null : a.active.stage();
        if (s == null) {
            return;
        }
        if (s.kind == StageKind.CUSTOMERS) {
            s.progress = customers;
        } else if (s.kind == StageKind.RESERVE && s.product >= 0) {
            HostingProduct product = HostingProduct.values()[s.product];
            double free = ContractService.freePlaces(level, id, product);
            s.samples++;
            if (free >= ContractService.contractPlaces(level.getServer(), id, product) + s.target) {
                s.samplesMet++;
            }
        }
    }

    /** Ends one in-game day: experience for income, the income history, the project's day, new offers. */
    private static void settleDay(ServerLevel level, UUID id, CompanyBook.Account a, long day) {
        if (a.todayIncome > 0) {
            addXp(level, id, a, DAY_XP);
        }
        a.dailyIncome.add(a.todayIncome);
        while (a.dailyIncome.size() > CompanyBook.INCOME_DAYS) {
            a.dailyIncome.remove(0);
        }
        a.todayIncome = 0;

        if (!Config.projects()) {
            return;
        }
        if (a.active != null) {
            CompanyBook.Stage s = a.active.stage();
            if (s != null) {
                s.daysUsed++;
                if (s.kind == StageKind.RESERVE) {
                    boolean met = s.samples == 0 ? s.lastMet : s.samplesMet >= DAY_SHARE * s.samples;
                    s.lastMet = met;
                    if (met) {
                        s.progress++;
                    }
                    s.samples = 0;
                    s.samplesMet = 0;
                }
                if (!checkStage(level, id, a, day) && s.daysUsed >= s.deadline) {
                    fail(level, id, a, day, false);
                }
            }
        }
        if (a.offer != null && a.offer.expiresDay < day) {
            a.offer = null;
            a.nextOfferDay = day + GamePace.days(2);
        }
        if (a.offer == null && a.active == null && a.level >= PROJECT_LEVEL && day >= a.nextOfferDay
                && level.getRandom().nextFloat() < OFFER_CHANCE) {
            a.offer = newProject(level, id, a, day, level.getRandom());
            OwnerMessages.toOwner(level.getServer(), id, Component.translatable("data_center_addon.company.msg.project_offer",
                    projectName(a.offer).copy().withColor(ContractService.color(a.offer.rarity)), GamePace.mcDays(OFFER_MC_DAYS))
                    .withStyle(ChatFormatting.AQUA));
        }
    }

    // ------------------------------------------------------------------ goals

    /** Three goals for the rest of the month, drawn from the kinds that make sense for the company now. */
    private static void newGoals(ServerLevel level, UUID id, CompanyBook.Account a, LocalDate date) {
        boolean first = a.goalMonth < 0;
        a.goalMonth = monthKey(date);
        a.goals.clear();
        a.setBonus = false;
        RandomSource random = level.getRandom();
        CustomerTier tier = ClassRules.tier(level.getServer(), id);
        int t = tier.ordinal();
        int daysLeft = date.lengthOfMonth() - date.getDayOfMonth() + 1;
        double reference = referenceIncome(a, tier);

        List<GoalKind> kinds = new ArrayList<>(List.of(GoalKind.REVENUE, GoalKind.CUSTOMERS));
        if (Config.contractsEnabled()) {
            kinds.add(GoalKind.CONTRACTS);
            kinds.add(GoalKind.RARE_CONTRACT);
        }
        if (Config.reputationModel() && ReputationService.ruf(level.getServer(), id) < 0.99) {
            kinds.add(GoalKind.RUF);
        }
        if (Config.projects() && a.level >= PROJECT_LEVEL && (a.active != null || a.offer != null)) {
            kinds.add(GoalKind.PROJECT_STAGE);
        }
        Collections.shuffle(kinds, new java.util.Random(random.nextLong()));
        long rewardCents = niceCents(reference * GOAL_REWARD_DAYS);
        int rewardXp = (int) Math.round((50 + 15 * a.level) * xpFactor(a));
        for (GoalKind kind : kinds.subList(0, Math.min(3, kinds.size()))) {
            long target;
            int param = 0;
            switch (kind) {
                case REVENUE -> target = niceCents(Math.max(averageIncome(a), MIN_DAILY_INCOME) * daysLeft * REVENUE_GROWTH);
                case CONTRACTS -> target = daysLeft < 15 ? 1 : Math.min(2 + t / 5, ContractService.maxActive(t));
                case RARE_CONTRACT -> {
                    target = 1;
                    param = (t < 4 ? ContractRarity.UNCOMMON : t < 9 ? ContractRarity.RARE : ContractRarity.EPIC).ordinal();
                }
                case CUSTOMERS -> {
                    double now = totalCustomers(level, id);
                    target = nice(Math.max(now + 5, now * CUSTOMER_GROWTH));
                }
                case RUF -> {
                    double ruf = ReputationService.ruf(level.getServer(), id);
                    target = Math.min(995, Math.max(800, Math.round((ruf + (1 - ruf) * 0.4) * 1000)));
                }
                default -> target = 1;
            }
            a.goals.add(new CompanyBook.Goal(kind, param, target, rewardCents, rewardXp));
        }
        if (!first) {
            OwnerMessages.toOwner(level.getServer(), id, Component.translatable("data_center_addon.company.msg.new_goals")
                    .withStyle(ChatFormatting.AQUA));
        }
    }

    private static void checkGoals(ServerLevel level, UUID id, CompanyBook.Account a) {
        if (a.goals.isEmpty()) {
            return;
        }
        boolean all = true;
        for (CompanyBook.Goal g : a.goals) {
            if (!g.done && g.progress >= g.target) {
                g.done = true;
                DataCenterApi.deposit(level, id, g.rewardCents);
                OwnerMessages.toOwner(level.getServer(), id, Component.translatable("data_center_addon.company.msg.goal",
                        goalText(g), Money.usd(g.rewardCents), g.rewardXp).withStyle(ChatFormatting.GREEN));
                grantXp(level, id, a, g.rewardXp);
            }
            all &= g.done;
        }
        if (all && !a.setBonus) {
            a.setBonus = true;
            a.points++;
            OwnerMessages.toOwner(level.getServer(), id, Component.translatable("data_center_addon.company.msg.all_goals")
                    .withStyle(ChatFormatting.AQUA));
        }
    }

    private static Component goalText(CompanyBook.Goal g) {
        return switch (g.kind) {
            case REVENUE -> Component.translatable(g.kind.key(), Money.usd(g.target));
            case RARE_CONTRACT -> Component.translatable(g.kind.key(), Component.translatable(ContractRarity.of(g.param).translationKey()));
            case RUF -> Component.translatable(g.kind.key(), String.format(Locale.ROOT, "%.1f %%", g.target / 10.0));
            default -> Component.translatable(g.kind.key(), g.target);
        };
    }

    // ------------------------------------------------------------------ projects

    private static CompanyBook.Project newProject(ServerLevel level, UUID id, CompanyBook.Account a, long day, RandomSource random) {
        MinecraftServer server = level.getServer();
        CustomerTier tier = ClassRules.tier(server, id);
        int t = tier.ordinal();
        ContractRarity rolled = ContractRarity.roll(tier, Research.SCOUTING.effect(a.research[Research.SCOUTING.ordinal()]), random);
        ContractRarity rarity = ContractRarity.of(Math.max(ContractRarity.RARE.ordinal(), rolled.ordinal()));
        int count = 3 + (rarity.ordinal() >= ContractRarity.EPIC.ordinal() ? 1 : 0) + (rarity == ContractRarity.LEGENDARY ? 1 : 0);
        int management = a.research[Research.PROJECT_MANAGEMENT.ordinal()];
        double payFactor = rarity.pay * Config.projectPayMultiplier() * (1 + Research.PROJECT_MANAGEMENT.effect(management) / 100);
        double reference = referenceIncome(a, tier);
        long stagePay = niceCents(reference * 1.2 * payFactor);

        List<StageKind> pool = new ArrayList<>(List.of(StageKind.RESERVE, StageKind.CUSTOMERS, StageKind.REVENUE));
        if (Config.contractsEnabled()) {
            pool.add(StageKind.CONTRACTS);
        }
        List<CompanyBook.Stage> stages = new ArrayList<>();
        StageKind previous = null;
        for (int i = 0; i < count; i++) {
            StageKind kind;
            if (i == count - 1) {
                kind = StageKind.RESERVE; // the go-live: the client moves in
            } else {
                do {
                    kind = pool.get(random.nextInt(pool.size()));
                } while (kind == previous || i == count - 2 && kind == StageKind.RESERVE);
            }
            previous = kind;
            int extra = 2 * management;
            CompanyBook.Stage stage = switch (kind) {
                case RESERVE -> {
                    int need = 4 + random.nextInt(4) + (i == count - 1 ? 2 : 0);
                    yield new CompanyBook.Stage(kind, need, need + 6 + extra, stagePay);
                }
                case CUSTOMERS -> new CompanyBook.Stage(kind, 0, 14 + random.nextInt(7) + extra, stagePay);
                case REVENUE -> new CompanyBook.Stage(kind, 0, 10 + random.nextInt(6) + extra, stagePay);
                case CONTRACTS -> new CompanyBook.Stage(kind, 0, 18 + 7 * tier.base.ordinal() + random.nextInt(8) + extra, stagePay);
            };
            stages.add(stage);
        }
        long finalCents = niceCents(reference * 4 * payFactor * count / 3.0);
        double pr = 1 + Research.PUBLIC_RELATIONS.effect(a.research[Research.PUBLIC_RELATIONS.ordinal()]) / 100;
        int renown = (int) Math.round((5 + t * 3) * rarity.reputation * Config.orderRenown() * pr);
        int xp = (int) Math.round(100 * rarity.reputation);
        int points = rarity == ContractRarity.LEGENDARY ? 2 : 1;
        int client = ContractService.pickClient(tier.base.ordinal(), null, random);
        return new CompanyBook.Project(a.nextId++, random.nextInt(PROJECT_KINDS), client, rarity, stages, finalCents, renown, xp,
                points, day + GamePace.mcDays(OFFER_MC_DAYS) - 1);
    }

    /** Sets the target of the stage that starts now, from the company's figures of today. */
    private static void startStage(ServerLevel level, UUID id, CompanyBook.Account a, CompanyBook.Project p) {
        CompanyBook.Stage s = p.stage();
        if (s == null) {
            return;
        }
        s.daysUsed = 0;
        s.progress = 0;
        s.samples = 0;
        s.samplesMet = 0;
        int step = p.rarity.ordinal() - ContractRarity.RARE.ordinal();
        switch (s.kind) {
            case RESERVE -> {
                // the product the company has the most places of; a share of them, bigger for rarer projects
                HostingCustomers customers = HostingCustomers.get(level);
                LocalDate today = DataCenterApi.currentDate(level);
                HostingProduct best = HostingProduct.SHARED_WEB;
                double most = -1;
                for (HostingProduct product : HostingProduct.values()) {
                    if (!product.mode().existsOn(today) || !product.offer().existsOn(today)) {
                        continue;
                    }
                    double places = customers.placesTotal(id, product);
                    if (places > most) {
                        most = places;
                        best = product;
                    }
                }
                s.product = best.ordinal();
                s.target = Math.max(2, nice(Math.ceil(Math.max(0, most) * (0.15 + 0.05 * step))));
            }
            case CUSTOMERS -> {
                double now = totalCustomers(level, id);
                s.target = nice(Math.max(now + 5, now * (1.08 + 0.04 * step)));
                s.progress = (long) Math.floor(now);
            }
            case REVENUE -> s.target = niceCents(Math.max(averageIncome(a), MIN_DAILY_INCOME) * s.deadline * (1.05 + 0.05 * step));
            case CONTRACTS -> s.target = 1 + (step >= 1 ? 1 : 0);
        }
    }

    /** Finishes the running stage when its target is met; returns whether it did. */
    private static boolean checkStage(ServerLevel level, UUID id, CompanyBook.Account a, long day) {
        CompanyBook.Project p = a.active;
        CompanyBook.Stage s = p == null ? null : p.stage();
        if (s == null) {
            return false;
        }
        long goal = s.kind == StageKind.RESERVE ? s.need : s.target;
        if (s.progress < goal) {
            return false;
        }
        MinecraftServer server = level.getServer();
        int tier = ClassRules.tier(server, id).ordinal();
        DataCenterApi.deposit(level, id, s.payCents);
        addXp(level, id, a, 30 + 10 * tier);
        for (CompanyBook.Goal g : a.goals) {
            if (g.kind == GoalKind.PROJECT_STAGE) {
                g.progress++;
            }
        }
        p.current++;
        if (p.current < p.stages.size()) {
            OwnerMessages.toOwner(server, id, Component.translatable("data_center_addon.company.msg.stage_done",
                    projectName(p), p.current, p.stages.size(), Money.usd(s.payCents)).withStyle(ChatFormatting.GREEN));
            startStage(level, id, a, p);
            return true;
        }
        DataCenterApi.deposit(level, id, p.finalCents);
        if (p.renown > 0) {
            Renown.add(level, id, p.renown, Renown.Source.ORDERS);
        }
        addXp(level, id, a, p.xp);
        a.points += p.points;
        a.projectsDone++;
        a.active = null;
        a.nextOfferDay = day + PROJECT_COOLDOWN;
        OwnerMessages.toOwner(server, id, Component.translatable("data_center_addon.company.msg.project_done",
                projectName(p).copy().withColor(ContractService.color(p.rarity)), Money.usd(p.finalCents), p.renown, p.points)
                .withStyle(ChatFormatting.GREEN));
        checkGoals(level, id, a);
        return true;
    }

    /** A missed deadline or an abandoned project: it ends and costs half its renown. */
    private static void fail(ServerLevel level, UUID id, CompanyBook.Account a, long day, boolean abandoned) {
        CompanyBook.Project p = a.active;
        if (p == null) {
            return;
        }
        int loss = p.renown / 2;
        if (loss > 0) {
            Renown.add(level, id, -loss, Renown.Source.PENALTIES);
        }
        a.active = null;
        a.nextOfferDay = day + PROJECT_COOLDOWN * 2L;
        OwnerMessages.toOwner(level.getServer(), id, Component.translatable(abandoned
                ? "data_center_addon.company.msg.project_abandoned" : "data_center_addon.company.msg.project_failed",
                projectName(p), loss).withStyle(ChatFormatting.RED));
    }

    private static Component projectName(CompanyBook.Project p) {
        return Component.translatable("data_center_addon.company.project.kind." + p.kind);
    }

    // ------------------------------------------------------------------ actions

    public static void apply(ServerLevel level, UUID id, Action action, int arg) {
        if (!Config.companyProgression()) {
            return;
        }
        MinecraftServer server = level.getServer();
        CompanyBook book = CompanyBook.get(server);
        CompanyBook.Account a = book.account(id);
        seed(server, id, a);
        long today = DataCenterApi.currentDate(level).toEpochDay();
        switch (action) {
            case RESEARCH -> {
                if (arg < 0 || arg >= Research.values().length) {
                    return;
                }
                Research r = Research.of(arg);
                int next = a.research[r.ordinal()] + 1;
                if (next > r.max || a.level < r.minCompanyLevel(next) || a.points < Research.points(next)) {
                    return;
                }
                long cents = researchCents(r, next);
                if (cents > 0 && (DataCenterApi.balanceCents(level, id) < cents || !DataCenterApi.withdraw(level, id, cents))) {
                    OwnerMessages.toOwner(server, id, Component.translatable("data_center_addon.company.msg.research_money",
                            Money.usd(cents)).withStyle(ChatFormatting.GOLD));
                    return;
                }
                a.points -= Research.points(next);
                a.research[r.ordinal()] = next;
                OwnerMessages.toOwner(server, id, Component.translatable("data_center_addon.company.msg.research",
                        Component.translatable(r.key()), next).withStyle(ChatFormatting.AQUA));
            }
            case ACCEPT_PROJECT -> {
                if (!Config.projects() || a.offer == null || a.active != null || a.offer.id != arg) {
                    return;
                }
                a.active = a.offer;
                a.offer = null;
                startStage(level, id, a, a.active);
                OwnerMessages.toOwner(server, id, Component.translatable("data_center_addon.company.msg.project_accepted",
                        projectName(a.active).copy().withColor(ContractService.color(a.active.rarity))).withStyle(ChatFormatting.AQUA));
            }
            case ABANDON_PROJECT -> {
                if (a.active != null && a.active.id == arg) {
                    fail(level, id, a, today, true);
                }
            }
        }
        book.setDirty();
    }

    // ------------------------------------------------------------------ snapshot

    public static CompanySnapshot snapshot(ServerLevel level, UUID id) {
        if (!Config.companyProgression()) {
            return CompanySnapshot.NONE;
        }
        MinecraftServer server = level.getServer();
        CompanyBook book = CompanyBook.get(server);
        CompanyBook.Account a = book.account(id);
        seed(server, id, a);
        LocalDate date = DataCenterApi.currentDate(level);
        if (a.goalMonth != monthKey(date)) {
            newGoals(level, id, a, date);
            book.setDirty();
        }
        List<Integer> research = new ArrayList<>();
        List<Long> cost = new ArrayList<>();
        for (Research r : Research.values()) {
            int lvl = a.research[r.ordinal()];
            research.add(lvl);
            cost.add(lvl >= r.max ? 0L : researchCents(r, lvl + 1));
        }
        List<CompanySnapshot.Goal> goals = new ArrayList<>();
        for (CompanyBook.Goal g : a.goals) {
            goals.add(new CompanySnapshot.Goal(g.kind.ordinal(), g.param, g.target, Math.min(g.progress, g.target), g.rewardCents,
                    g.rewardXp, g.done));
        }
        long today = date.toEpochDay();
        int goalDaysLeft = date.lengthOfMonth() - date.getDayOfMonth() + 1;
        return new CompanySnapshot(true, a.level, a.xp, xpForNext(a.level), a.points, List.copyOf(research), List.copyOf(cost),
                List.copyOf(goals), goalDaysLeft, a.setBonus, Config.projects(), project(a.offer, today), project(a.active, today),
                a.projectsDone, (int) Math.max(0, a.nextOfferDay - today));
    }

    private static CompanySnapshot.Project project(@Nullable CompanyBook.Project p, long today) {
        if (p == null) {
            return CompanySnapshot.Project.NONE;
        }
        List<CompanySnapshot.Stage> stages = new ArrayList<>();
        for (CompanyBook.Stage s : p.stages) {
            stages.add(new CompanySnapshot.Stage(s.kind.ordinal(), s.product, s.target, s.progress, s.need, s.deadline, s.daysUsed,
                    s.payCents));
        }
        return new CompanySnapshot.Project(p.id, p.kind, p.client, p.rarity.ordinal(), List.copyOf(stages), p.current, p.finalCents,
                p.renown, (int) Math.max(0, p.expiresDay - today + 1), p.xp, p.points);
    }
}
