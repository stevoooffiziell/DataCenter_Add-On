package de.f4ked.data_center_addon.ai;

import com.example.datacenter.api.DataCenterApi;
import com.example.datacenter.wallet.OwnerMessages;
import de.f4ked.data_center_addon.Config;
import de.f4ked.data_center_addon.Data_center_addon;
import de.f4ked.data_center_addon.hosting.GamePace;
import de.f4ked.data_center_addon.hosting.Money;
import de.f4ked.data_center_addon.hosting.company.CompanyService;
import de.f4ked.data_center_addon.hosting.company.Research;
import de.f4ked.data_center_addon.hosting.reputation.Renown;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * AI jobs and own models: accounts run them in the AI Manager on the accelerator compute of their AI Racks.
 * <ul>
 *   <li>Every AI Manager cabled to AI Racks reports the accelerator compute it gets each tick and the storage
 *       of those racks ({@link #supply}). The account's compute (plus its {@link AiResearch#KERNELS} research)
 *       goes first to its inference jobs (each up to its rate), then to the APIs of its own models, then to
 *       its training jobs, and what is left to the own model in training.</li>
 *   <li>A training job is done when it has had its compute; it pays then. Not done by its deadline, it fails
 *       and costs the penalty.</li>
 *   <li>An inference job pays every day its rate was met {@link #DAY_SHARE} of the time; missed days make
 *       strikes like hosting contracts, {@link #MAX_STRIKES} end it with the penalty.</li>
 *   <li>Finished jobs bring renown and company experience, and count as AI experience, which the research
 *       needs. Failed ones cost renown.</li>
 *   <li>Own models train on the compute left over and on the data in the AI Racks' storage: the more of the
 *       data they want was there while they trained, the better they get. Then their API pays every day for
 *       the share of the day it was served, less with every newer era and every year.</li>
 *   <li>Offers come one a day, up to {@link #MAX_OFFERS}, each open for {@link #OFFER_MC_DAYS} Minecraft days;
 *       at most {@link #MAX_ACTIVE} jobs run at once. Research adds to both.</li>
 * </ul>
 * Lengths are balanced at 12 days per Minecraft day and scale with the calendar ({@link GamePace}).
 */
@EventBusSubscriber(modid = Data_center_addon.MODID)
public final class AiService {
    public static final int MAX_OFFERS = 4;
    public static final int MAX_ACTIVE = 3;
    public static final int MAX_STRIKES = 3;
    /** Own models at once, the one in training included. */
    public static final int MAX_MODELS = 3;
    static final double DAY_SHARE = 0.8;
    static final double OFFER_MC_DAYS = 2.0;
    /** Fictional days of work in which a card bought well earns its price back: training, inference. */
    static final double PAYBACK_DAYS = 120, INFERENCE_PAYBACK_DAYS = 150;
    /** A training job's deadline over the time it takes at full speed. */
    static final double DEADLINE_SLACK = 1.6;
    /** Training at full speed, and an inference job's length, in days at the balanced pace. */
    private static final int TRAINING_MIN_DAYS = 6, TRAINING_MAX_DAYS = 24;
    private static final int INFERENCE_MIN_DAYS = 12, INFERENCE_MAX_DAYS = 40;
    /** Ticks in a day at the balanced pace. */
    private static final double BALANCED_DAY_TICKS = 24000.0 / GamePace.BALANCED_PACE;
    /** Share of the offers from the current era; the rest from any era already reached. */
    private static final float CURRENT_ERA_CHANCE = 0.6f;
    /** Days an own model trains at full speed, at the balanced pace. */
    public static final double MODEL_DAYS = 30;
    /**
     * An own model's API pays its cards' price back in this many days at full quality; it runs on half the
     * cards, so per compute it pays 1.7 times an inference job.
     */
    static final double API_PAYBACK_DAYS = 180;
    /** Quality of a model trained without any of the data it wants, and with all of it. */
    static final double MIN_QUALITY = 0.3;
    /** Value of an API in the era it was trained in, and one and two eras later; later it is retired. */
    private static final double[] ERA_VALUE = {1.0, 0.5, 0.2};
    /** Value an API keeps every year. */
    static final double YEARLY_VALUE = 0.85;
    /** Training data per card of the day in 1998, in GB, doubling every {@value #DATA_DOUBLING_YEARS} years. */
    private static final double DATA_GB_1998 = 8, DATA_DOUBLING_YEARS = 2.2;

    public enum Action { ACCEPT, CANCEL, RESEARCH, TRAIN, RETIRE }

    /** Accelerator compute reported this tick, by account. */
    private static final Map<UUID, Long> SUPPLY = new HashMap<>();
    /** Storage of the AI Racks reported this tick (the most any manager sees), by account. */
    private static final Map<UUID, Long> STORAGE = new HashMap<>();
    /** Compute, demand and storage of the last tick, by account, for the screen and the managers. */
    private static final Map<UUID, long[]> LAST = new HashMap<>();

    private AiService() {
    }

    /** An AI Manager of the account got this much accelerator compute this tick, from racks with this much storage. */
    static void supply(UUID account, long compute, long storageGb) {
        if (compute > 0) {
            SUPPLY.merge(account, compute, Long::sum);
        }
        if (storageGb > 0) {
            STORAGE.merge(account, storageGb, Math::max);
        }
    }

    /** Compute per tick the account's jobs and models want, for its AI Managers' demand. */
    static long demand(UUID account) {
        long[] last = LAST.get(account);
        return last == null ? 0 : last[1];
    }

    /** Compute per tick the account got in the last tick, with its research. */
    static long lastSupply(UUID account) {
        long[] last = LAST.get(account);
        return last == null ? 0 : last[0];
    }

    /** Storage of the AI Racks the account's managers reach, in GB. */
    static long lastStorage(UUID account) {
        long[] last = LAST.get(account);
        return last == null ? 0 : last[2];
    }

    @SubscribeEvent
    static void onServerStopped(ServerStoppedEvent event) {
        SUPPLY.clear();
        STORAGE.clear();
        LAST.clear();
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        AiBook book = AiBook.get(server);
        long today = DataCenterApi.currentDate(level).toEpochDay();
        double dayTicks = 24000.0 / GamePace.pace();
        boolean dirty = false;
        for (Map.Entry<UUID, AiBook.Account> e : book.accounts.entrySet()) {
            UUID id = e.getKey();
            AiBook.Account account = e.getValue();
            long reported = SUPPLY.getOrDefault(id, 0L);
            long supply = Math.round(reported * (1 + AiResearch.KERNELS.effect(account.research(AiResearch.KERNELS)) / 100));
            long storage = STORAGE.getOrDefault(id, 0L);
            if (!account.active.isEmpty() || !account.models.isEmpty()) {
                dirty |= run(level, id, account, supply, storage);
            }
            // the managers ask for what the jobs want; the Kernels research makes up the rest
            double kernels = 1 + AiResearch.KERNELS.effect(account.research(AiResearch.KERNELS)) / 100;
            LAST.put(id, new long[]{supply, (long) Math.ceil(wanted(level, account, today, dayTicks) / kernels), storage});
            if (account.lastDay >= 0 && today > account.lastDay) {
                int days = (int) Math.min(GamePace.catchUpDays(), today - account.lastDay);
                for (int i = 0; i < days; i++) {
                    settleDay(level, id, account, account.lastDay + i + 1);
                }
                account.lastDay = today;
                dirty = true;
            }
        }
        SUPPLY.clear();
        STORAGE.clear();
        if (dirty) {
            book.setDirty();
        }
    }

    /**
     * Shares out one tick of compute: inference jobs, then the APIs of own models, then training jobs, then the
     * own model in training. Returns whether anything changed.
     */
    private static boolean run(ServerLevel level, UUID id, AiBook.Account account, long supply, long storage) {
        double left = supply;
        List<AiBook.Job> training = new ArrayList<>();
        for (AiBook.Job job : account.active) {
            if (job.training()) {
                training.add(job);
                continue;
            }
            double got = Math.min(left, job.need);
            left -= got;
            job.lastCompute = Math.round(got);
            job.samples++;
            if (got >= job.need * 0.999) {
                job.samplesMet++;
            }
        }
        for (AiBook.Model model : account.models) {
            if (!model.done) {
                continue;
            }
            double got = Math.min(left, model.serveNeed);
            left -= got;
            model.lastCompute = Math.round(got);
            model.samples++;
            model.servedSum += model.serveNeed <= 0 ? 1 : got / model.serveNeed;
        }
        boolean changed = false;
        for (int i = 0; i < training.size(); i++) {
            AiBook.Job job = training.get(i);
            double share = left / (training.size() - i);
            double got = Math.min(share, job.need - job.progress);
            left -= got;
            job.progress += got;
            job.lastCompute = Math.round(got);
            if (job.progress >= job.need) {
                account.active.remove(job);
                DataCenterApi.deposit(level, id, job.payCents);
                int renown = jobDone(level, id, account, job);
                OwnerMessages.toOwner(level.getServer(), id, Component.translatable("data_center_addon.ai.msg.trained",
                        Component.translatable(job.kind.key()), Money.usd(job.payCents), renown).withStyle(ChatFormatting.GREEN));
                changed = true;
            }
        }
        AiBook.Model model = account.training();
        if (model != null) {
            double got = Math.min(left, Math.min(model.rate, model.need - model.progress));
            model.lastCompute = Math.round(got);
            if (got > 0) {
                model.progress += got;
                model.dataSum += model.dataGb <= 0 ? 1 : Math.min(1, storage / model.dataGb);
                model.dataTicks++;
                if (model.progress >= model.need) {
                    finishModel(level, id, model);
                    changed = true;
                }
            }
        }
        return changed || supply > 0;
    }

    /** A finished job: AI experience, renown and company experience. Returns the renown. */
    private static int jobDone(ServerLevel level, UUID id, AiBook.Account account, AiBook.Job job) {
        account.jobsDone++;
        int renown = renown(level, id, job.cards);
        Renown.add(level, id, renown, Renown.Source.AI);
        CompanyService.aiJobCompleted(level, id, job.cards);
        return renown;
    }

    /** Renown of a finished job of this many cards, with the company's Public Relations research. */
    private static int renown(ServerLevel level, UUID id, int cards) {
        double pr = 1 + Research.PUBLIC_RELATIONS.effect(CompanyService.research(level.getServer(), id, Research.PUBLIC_RELATIONS)) / 100;
        return (int) Math.round((1 + Math.sqrt(cards)) * Config.orderRenown() * pr);
    }

    /** A failed or cancelled job costs half the renown it would have brought. */
    private static int loseRenown(ServerLevel level, UUID id, AiBook.Job job) {
        int lost = (int) Math.round((1 + Math.sqrt(job.cards)) * Config.orderRenown() / 2);
        Renown.add(level, id, -lost, Renown.Source.PENALTIES);
        return lost;
    }

    /** The training of an own model is done: its quality from the data, its API's rate and pay. */
    private static void finishModel(ServerLevel level, UUID id, AiBook.Model model) {
        model.done = true;
        model.quality = (float) (MIN_QUALITY + (1 - MIN_QUALITY) * Math.min(1, model.dataShare()));
        model.serveNeed = model.rate / 2;
        double cardCents = AiMarket.referenceCompute(level) * AiMarket.centsPerCompute(level);
        AiBook.Account account = AiBook.get(level.getServer()).account(id);
        double sales = 1 + AiResearch.SALES.effect(account.research(AiResearch.SALES)) / 100;
        model.payCents = Math.max(100, Math.round(model.size.cards * cardCents / API_PAYBACK_DAYS * model.quality * sales));
        model.finishedDay = DataCenterApi.currentDate(level).toEpochDay();
        int renown = (int) Math.round(renown(level, id, model.size.cards) * model.quality);
        Renown.add(level, id, renown, Renown.Source.AI);
        OwnerMessages.toOwner(level.getServer(), id, Component.translatable("data_center_addon.ai.msg.model_done",
                modelName(model), Math.round(model.quality * 100), Money.usd(model.payCents), renown).withStyle(ChatFormatting.GREEN));
    }

    /** "Small language model #3": the size, the era's kind of model and its number. */
    static Component modelName(AiBook.Model model) {
        return Component.translatable("data_center_addon.ai.model.name", Component.translatable(model.size.key()),
                Component.translatable(model.era.modelKey()), model.id);
    }

    /** What an API is still worth (0..1): less with every newer era and every year; 0 means retired. */
    static double value(AiBook.Model model, LocalDate today) {
        int eras = AiJobKind.Era.of(today).ordinal() - model.era.ordinal();
        if (eras < 0 || eras >= ERA_VALUE.length) {
            return eras < 0 ? 1 : 0;
        }
        double years = Math.max(0, (today.toEpochDay() - model.finishedDay) / 365.25);
        return ERA_VALUE[eras] * Math.pow(YEARLY_VALUE, years);
    }

    /** Compute per tick the running jobs and models want: inference and APIs at their rate, training enough to finish in time. */
    private static long wanted(ServerLevel level, AiBook.Account account, long today, double dayTicks) {
        double sum = 0;
        for (AiBook.Job job : account.active) {
            if (job.training()) {
                double ticksLeft = Math.max(dayTicks / 4, (job.startDay + job.days - today) * dayTicks);
                // the job's cards at full speed: the deadline is DEADLINE_SLACK times that time, scaled with the pace
                double fullSpeed = job.need / Math.max(1, job.days / DEADLINE_SLACK / GamePace.factor() * BALANCED_DAY_TICKS);
                sum += Math.min(job.need - job.progress, Math.max((job.need - job.progress) / ticksLeft * 1.5, fullSpeed));
            } else {
                sum += job.need;
            }
        }
        for (AiBook.Model model : account.models) {
            sum += model.done ? model.serveNeed : Math.min(model.rate, model.need - model.progress);
        }
        return (long) Math.min(Long.MAX_VALUE / 4, Math.ceil(sum));
    }

    /** Ends one in-game day: pays or strikes inference jobs, fails late training jobs, pays the APIs, refreshes the offers. */
    private static void settleDay(ServerLevel level, UUID id, AiBook.Account account, long day) {
        MinecraftServer server = level.getServer();
        for (Iterator<AiBook.Job> it = account.active.iterator(); it.hasNext(); ) {
            AiBook.Job job = it.next();
            if (job.training()) {
                if (day >= job.startDay + job.days) {
                    it.remove();
                    charge(level, id, job);
                    int lost = loseRenown(level, id, job);
                    OwnerMessages.toOwner(server, id, Component.translatable("data_center_addon.ai.msg.late",
                            Component.translatable(job.kind.key()), Money.usd(job.penaltyCents), lost).withStyle(ChatFormatting.RED));
                }
                continue;
            }
            // no samples: the day was skipped (sleeping); it ends like the last day that was measured
            boolean met = job.samples == 0 ? job.missedDays == 0 : job.samplesMet >= DAY_SHARE * job.samples;
            job.samples = 0;
            job.samplesMet = 0;
            if (met) {
                DataCenterApi.deposit(level, id, job.payCents);
                job.daysDone++;
            } else if (++job.missedDays >= GamePace.days(1)) {
                job.missedDays = 0;
                job.strikes++;
                OwnerMessages.toOwner(server, id, Component.translatable("data_center_addon.ai.msg.strike",
                        Component.translatable(job.kind.key()), job.strikes, MAX_STRIKES).withStyle(ChatFormatting.GOLD));
            }
            if (job.strikes >= MAX_STRIKES) {
                it.remove();
                charge(level, id, job);
                int lost = loseRenown(level, id, job);
                OwnerMessages.toOwner(server, id, Component.translatable("data_center_addon.ai.msg.failed",
                        Component.translatable(job.kind.key()), Money.usd(job.penaltyCents), lost).withStyle(ChatFormatting.RED));
            } else if (job.daysDone >= job.days) {
                it.remove();
                int renown = jobDone(level, id, account, job);
                OwnerMessages.toOwner(server, id, Component.translatable("data_center_addon.ai.msg.served",
                        Component.translatable(job.kind.key()), job.days, renown).withStyle(ChatFormatting.GREEN));
            }
        }
        LocalDate date = LocalDate.ofEpochDay(day);
        for (Iterator<AiBook.Model> it = account.models.iterator(); it.hasNext(); ) {
            AiBook.Model model = it.next();
            if (!model.done) {
                continue;
            }
            double value = value(model, date);
            if (value <= 0) {
                it.remove();
                OwnerMessages.toOwner(server, id, Component.translatable("data_center_addon.ai.msg.model_retired",
                        modelName(model), Money.usd(model.earnedCents)).withStyle(ChatFormatting.GRAY));
                continue;
            }
            // no samples: the day was skipped (sleeping); it is served like the last day that was measured
            if (model.samples > 0) {
                model.share = (float) Math.min(1, model.servedSum / model.samples);
            }
            model.samples = 0;
            model.servedSum = 0;
            long pay = Math.round(model.payCents * value * model.share);
            if (pay > 0) {
                DataCenterApi.deposit(level, id, pay);
                model.earnedCents += pay;
            }
        }
        account.offers.removeIf(offer -> offer.expiresDay < day);
        if (account.offers.size() < maxOffers(account)) {
            AiBook.Job offer = newOffer(level, account, date, level.getRandom());
            account.offers.add(offer);
        }
    }

    static int maxActive(AiBook.Account account) {
        return MAX_ACTIVE + (int) AiResearch.JOB_SLOTS.effect(account.research(AiResearch.JOB_SLOTS));
    }

    static int maxOffers(AiBook.Account account) {
        return MAX_OFFERS + (int) AiResearch.OFFER_SLOTS.effect(account.research(AiResearch.OFFER_SLOTS));
    }

    /** Money the next level of a research costs, in cents. */
    static long researchCents(AiResearch r, int nextLevel) {
        return Math.round(r.baseCents(nextLevel) * Config.researchCost());
    }

    /** Training data an own model of this size wants today, in GB: the data of the day per card, less with research. */
    static double dataGb(AiModelSize size, LocalDate today, int pipeline) {
        double years = Math.max(0, (today.toEpochDay() - LocalDate.of(1998, 1, 1).toEpochDay()) / 365.25);
        double perCard = DATA_GB_1998 * Math.pow(2, years / DATA_DOUBLING_YEARS);
        return size.cards * perCard * Math.max(0, 1 - AiResearch.DATA_PIPELINE.effect(pipeline) / 100);
    }

    private static void charge(ServerLevel level, UUID id, AiBook.Job job) {
        long take = Math.min(job.penaltyCents, Math.max(0, DataCenterApi.balanceCents(level, id)));
        DataCenterApi.withdraw(level, id, take);
    }

    /** A new offer: a job of the current era (or an earlier one), sized in accelerator cards of the day. */
    static AiBook.Job newOffer(ServerLevel level, AiBook.Account account, LocalDate today, RandomSource random) {
        AiJobKind.Era era = AiJobKind.Era.of(today);
        List<AiJobKind> current = new ArrayList<>();
        List<AiJobKind> reached = new ArrayList<>();
        for (AiJobKind kind : AiJobKind.values()) {
            if (kind.existsOn(today)) {
                reached.add(kind);
                if (kind.era == era) {
                    current.add(kind);
                }
            }
        }
        List<AiJobKind> pool = !current.isEmpty() && random.nextFloat() < CURRENT_ERA_CHANCE ? current : reached;
        AiJobKind kind = pool.get(random.nextInt(pool.size()));
        int cards = kind.minCards + random.nextInt(kind.maxCards - kind.minCards + 1);
        double reference = AiMarket.referenceCompute(level);
        double sales = 1 + AiResearch.SALES.effect(account.research(AiResearch.SALES)) / 100;
        double cardCents = reference * AiMarket.centsPerCompute(level) * sales;
        long expires = today.toEpochDay() + GamePace.mcDays(OFFER_MC_DAYS) - 1;
        if (kind.training) {
            int fullSpeedDays = TRAINING_MIN_DAYS + random.nextInt(TRAINING_MAX_DAYS - TRAINING_MIN_DAYS + 1);
            // compute that takes `cards` cards of the day this long in real time, at any calendar pace
            double work = cards * reference * fullSpeedDays * BALANCED_DAY_TICKS;
            int deadline = GamePace.days(fullSpeedDays * DEADLINE_SLACK);
            long pay = Math.max(100, Math.round(cards * cardCents * GamePace.days(fullSpeedDays) / PAYBACK_DAYS));
            return new AiBook.Job(account.nextId++, kind, cards, work, deadline, pay, Math.round(pay / sales * 0.3), expires);
        }
        int days = GamePace.days(INFERENCE_MIN_DAYS + random.nextInt(INFERENCE_MAX_DAYS - INFERENCE_MIN_DAYS + 1));
        long perDay = Math.max(10, Math.round(cards * cardCents / INFERENCE_PAYBACK_DAYS));
        return new AiBook.Job(account.nextId++, kind, cards, cards * reference, days, perDay,
                Math.round(perDay / sales * 5 * GamePace.factor()), expires);
    }

    /** The account's book entry, with its first offers when it is new. */
    static AiBook.Account account(ServerLevel level, UUID id) {
        AiBook book = AiBook.get(level.getServer());
        AiBook.Account account = book.account(id);
        if (account.lastDay < 0) {
            LocalDate today = DataCenterApi.currentDate(level);
            for (int i = 0; i < MAX_OFFERS; i++) {
                account.offers.add(newOffer(level, account, today, level.getRandom()));
            }
            account.lastDay = today.toEpochDay();
            book.setDirty();
        }
        return account;
    }

    /**
     * Something done in the AI Manager: accept an offer or cancel a running job (by job id), research (by
     * {@link AiResearch} ordinal), start training an own model (by {@link AiModelSize} ordinal) or retire one
     * (by model id; one in training is dropped).
     */
    static void apply(ServerLevel level, UUID id, int arg, Action action) {
        AiBook book = AiBook.get(level.getServer());
        AiBook.Account account = account(level, id);
        LocalDate date = DataCenterApi.currentDate(level);
        long today = date.toEpochDay();
        switch (action) {
            case ACCEPT -> {
                if (account.active.size() >= maxActive(account)) {
                    return;
                }
                for (Iterator<AiBook.Job> it = account.offers.iterator(); it.hasNext(); ) {
                    AiBook.Job job = it.next();
                    if (job.id == arg) {
                        it.remove();
                        job.startDay = today;
                        account.active.add(job);
                        book.setDirty();
                        return;
                    }
                }
            }
            case CANCEL -> {
                for (Iterator<AiBook.Job> it = account.active.iterator(); it.hasNext(); ) {
                    AiBook.Job job = it.next();
                    if (job.id == arg) {
                        it.remove();
                        charge(level, id, job);
                        int lost = loseRenown(level, id, job);
                        OwnerMessages.toOwner(level.getServer(), id, Component.translatable("data_center_addon.ai.msg.cancelled",
                                Component.translatable(job.kind.key()), Money.usd(job.penaltyCents), lost).withStyle(ChatFormatting.RED));
                        book.setDirty();
                        return;
                    }
                }
            }
            case RESEARCH -> {
                AiResearch r = AiResearch.of(arg);
                int next = account.research(r) + 1;
                if (next > r.max || account.jobsDone < r.minJobs(next)) {
                    return;
                }
                long cost = researchCents(r, next);
                if (DataCenterApi.balanceCents(level, id) < cost || !DataCenterApi.withdraw(level, id, cost)) {
                    return;
                }
                account.research[r.ordinal()] = next;
                OwnerMessages.toOwner(level.getServer(), id, Component.translatable("data_center_addon.ai.msg.researched",
                        Component.translatable(r.key()), next).withStyle(ChatFormatting.AQUA));
                book.setDirty();
            }
            case TRAIN -> {
                AiModelSize size = AiModelSize.of(arg);
                if (account.training() != null || account.models.size() >= MAX_MODELS
                        || account.research(AiResearch.MODEL_SIZE) < size.research) {
                    return;
                }
                double rate = size.cards * (double) AiMarket.referenceCompute(level);
                double need = rate * MODEL_DAYS * BALANCED_DAY_TICKS;
                double data = dataGb(size, date, account.research(AiResearch.DATA_PIPELINE));
                account.models.add(new AiBook.Model(account.nextModelId++, size, AiJobKind.Era.of(date), need, rate, data));
                book.setDirty();
            }
            case RETIRE -> {
                if (account.models.removeIf(m -> m.id == arg)) {
                    book.setDirty();
                }
            }
        }
    }

    /** What the AI Manager screen shows for the account. */
    static AiSnapshot snapshot(ServerLevel level, UUID id, boolean connected) {
        AiBook.Account account = account(level, id);
        LocalDate date = DataCenterApi.currentDate(level);
        long today = date.toEpochDay();
        List<AiSnapshot.Job> offers = new ArrayList<>();
        for (AiBook.Job job : account.offers) {
            offers.add(view(job, true, today));
        }
        List<AiSnapshot.Job> active = new ArrayList<>();
        for (AiBook.Job job : account.active) {
            active.add(view(job, false, today));
        }
        long storage = lastStorage(id);
        List<AiSnapshot.Model> models = new ArrayList<>();
        for (AiBook.Model m : account.models) {
            double value = m.done ? value(m, date) : 1;
            float data = m.done ? (float) m.dataShare()
                    : (float) (m.dataGb <= 0 ? 1 : Math.min(1, storage / m.dataGb));
            models.add(new AiSnapshot.Model(m.id, m.size.ordinal(), m.era.ordinal(), m.done,
                    (float) Math.min(1, m.progress / Math.max(1, m.need)), data, (float) m.dataShare(), m.quality,
                    (long) Math.min(Long.MAX_VALUE, m.done ? m.serveNeed : m.rate), Math.round(m.payCents * value), (float) value,
                    m.lastCompute, m.earnedCents, (long) m.dataGb));
        }
        int[] levels = account.research.clone();
        long[] costs = new long[AiResearch.values().length];
        for (AiResearch r : AiResearch.values()) {
            costs[r.ordinal()] = levels[r.ordinal()] >= r.max ? 0 : researchCents(r, levels[r.ordinal()] + 1);
        }
        long[] modelData = new long[AiModelSize.values().length];
        for (AiModelSize size : AiModelSize.values()) {
            modelData[size.ordinal()] = Math.round(dataGb(size, date, account.research(AiResearch.DATA_PIPELINE)));
        }
        AiJobKind.Era era = AiJobKind.Era.of(date);
        return new AiSnapshot(connected, lastSupply(id), demand(id), AiMarket.referenceCompute(level), era.ordinal(), storage,
                account.jobsDone, maxActive(account), levels, costs, modelData, offers, active, models);
    }

    private static AiSnapshot.Job view(AiBook.Job job, boolean offer, long today) {
        int daysLeft = offer ? (int) Math.max(0, job.expiresDay - today + 1)
                : job.training() ? (int) Math.max(0, job.startDay + job.days - today) : Math.max(0, job.days - job.daysDone);
        float progress = job.training() ? (float) Math.min(1, job.progress / Math.max(1, job.need))
                : job.samples == 0 ? 0 : job.samplesMet / (float) job.samples;
        return new AiSnapshot.Job(job.id, job.kind.ordinal(), job.cards, (long) Math.min(Long.MAX_VALUE, job.need), job.days,
                daysLeft, job.daysDone, job.payCents, job.penaltyCents, job.strikes, job.lastCompute, progress);
    }
}
