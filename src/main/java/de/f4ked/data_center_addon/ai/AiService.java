package de.f4ked.data_center_addon.ai;

import com.example.datacenter.api.DataCenterApi;
import com.example.datacenter.wallet.OwnerMessages;
import de.f4ked.data_center_addon.Data_center_addon;
import de.f4ked.data_center_addon.hosting.GamePace;
import de.f4ked.data_center_addon.hosting.Money;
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
 * AI jobs: accounts take them in the AI Manager and run them on the accelerator compute of their AI Racks.
 * <ul>
 *   <li>Every AI Manager cabled to AI Racks reports the accelerator compute it gets each tick
 *       ({@link #supply}). The account's compute goes first to its inference jobs (each up to its rate), the
 *       rest is shared out among its training jobs.</li>
 *   <li>A training job is done when it has had its compute; it pays then. Not done by its deadline, it fails
 *       and costs the penalty.</li>
 *   <li>An inference job pays every day its rate was met {@link #DAY_SHARE} of the time; missed days make
 *       strikes like hosting contracts, {@link #MAX_STRIKES} end it with the penalty.</li>
 *   <li>Offers come one a day, up to {@link #MAX_OFFERS}, each open for {@link #OFFER_MC_DAYS} Minecraft days;
 *       at most {@link #MAX_ACTIVE} jobs run at once.</li>
 * </ul>
 * Lengths are balanced at 12 days per Minecraft day and scale with the calendar ({@link GamePace}).
 */
@EventBusSubscriber(modid = Data_center_addon.MODID)
public final class AiService {
    public static final int MAX_OFFERS = 4;
    public static final int MAX_ACTIVE = 3;
    public static final int MAX_STRIKES = 3;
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

    public enum Action { ACCEPT, CANCEL }

    /** Accelerator compute reported this tick, by account. */
    private static final Map<UUID, Long> SUPPLY = new HashMap<>();
    /** Accelerator compute and demand of the last tick, by account, for the screen and the managers. */
    private static final Map<UUID, long[]> LAST = new HashMap<>();

    private AiService() {
    }

    /** An AI Manager of the account got this much accelerator compute this tick. */
    static void supply(UUID account, long compute) {
        if (compute > 0) {
            SUPPLY.merge(account, compute, Long::sum);
        }
    }

    /** Compute per tick the account's jobs want, for its AI Managers' demand. */
    static long demand(UUID account) {
        long[] last = LAST.get(account);
        return last == null ? 0 : last[1];
    }

    /** Compute per tick the account got in the last tick. */
    static long lastSupply(UUID account) {
        long[] last = LAST.get(account);
        return last == null ? 0 : last[0];
    }

    @SubscribeEvent
    static void onServerStopped(ServerStoppedEvent event) {
        SUPPLY.clear();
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
            long supply = SUPPLY.getOrDefault(id, 0L);
            if (!account.active.isEmpty()) {
                dirty |= run(level, id, account, supply, today, dayTicks);
            }
            LAST.put(id, new long[]{supply, wanted(account, today, dayTicks)});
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
        if (dirty) {
            book.setDirty();
        }
    }

    /** Shares out one tick of compute: inference first, the rest to training. Returns whether anything changed. */
    private static boolean run(ServerLevel level, UUID id, AiBook.Account account, long supply, long today, double dayTicks) {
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
                OwnerMessages.toOwner(level.getServer(), id, Component.translatable("data_center_addon.ai.msg.trained",
                        Component.translatable(job.kind.key()), Money.usd(job.payCents)).withStyle(ChatFormatting.GREEN));
                changed = true;
            }
        }
        return changed || supply > 0;
    }

    /** Compute per tick the running jobs want: inference at its rate, training enough to finish in time. */
    private static long wanted(AiBook.Account account, long today, double dayTicks) {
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
        return (long) Math.min(Long.MAX_VALUE / 4, Math.ceil(sum));
    }

    /** Ends one in-game day: pays or strikes inference jobs, fails late training jobs, refreshes the offers. */
    private static void settleDay(ServerLevel level, UUID id, AiBook.Account account, long day) {
        MinecraftServer server = level.getServer();
        for (Iterator<AiBook.Job> it = account.active.iterator(); it.hasNext(); ) {
            AiBook.Job job = it.next();
            if (job.training()) {
                if (day >= job.startDay + job.days) {
                    it.remove();
                    charge(level, id, job);
                    OwnerMessages.toOwner(server, id, Component.translatable("data_center_addon.ai.msg.late",
                            Component.translatable(job.kind.key()), Money.usd(job.penaltyCents)).withStyle(ChatFormatting.RED));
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
                OwnerMessages.toOwner(server, id, Component.translatable("data_center_addon.ai.msg.failed",
                        Component.translatable(job.kind.key()), Money.usd(job.penaltyCents)).withStyle(ChatFormatting.RED));
            } else if (job.daysDone >= job.days) {
                it.remove();
                OwnerMessages.toOwner(server, id, Component.translatable("data_center_addon.ai.msg.served",
                        Component.translatable(job.kind.key()), job.days).withStyle(ChatFormatting.GREEN));
            }
        }
        account.offers.removeIf(offer -> offer.expiresDay < day);
        if (account.offers.size() < MAX_OFFERS) {
            AiBook.Job offer = newOffer(level, account, LocalDate.ofEpochDay(day), level.getRandom());
            account.offers.add(offer);
        }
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
        double cardCents = reference * AiMarket.centsPerCompute(level);
        long expires = today.toEpochDay() + GamePace.mcDays(OFFER_MC_DAYS) - 1;
        if (kind.training) {
            int fullSpeedDays = TRAINING_MIN_DAYS + random.nextInt(TRAINING_MAX_DAYS - TRAINING_MIN_DAYS + 1);
            // compute that takes `cards` cards of the day this long in real time, at any calendar pace
            double work = cards * reference * fullSpeedDays * BALANCED_DAY_TICKS;
            int deadline = GamePace.days(fullSpeedDays * DEADLINE_SLACK);
            long pay = Math.max(100, Math.round(cards * cardCents * GamePace.days(fullSpeedDays) / PAYBACK_DAYS));
            return new AiBook.Job(account.nextId++, kind, cards, work, deadline, pay, Math.round(pay * 0.3), expires);
        }
        int days = GamePace.days(INFERENCE_MIN_DAYS + random.nextInt(INFERENCE_MAX_DAYS - INFERENCE_MIN_DAYS + 1));
        long perDay = Math.max(10, Math.round(cards * cardCents / INFERENCE_PAYBACK_DAYS));
        return new AiBook.Job(account.nextId++, kind, cards, cards * reference, days, perDay,
                Math.round(perDay * 5 * GamePace.factor()), expires);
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

    /** Accept an offer or cancel a running job. */
    static void apply(ServerLevel level, UUID id, int jobId, Action action) {
        AiBook book = AiBook.get(level.getServer());
        AiBook.Account account = account(level, id);
        long today = DataCenterApi.currentDate(level).toEpochDay();
        switch (action) {
            case ACCEPT -> {
                if (account.active.size() >= MAX_ACTIVE) {
                    return;
                }
                for (Iterator<AiBook.Job> it = account.offers.iterator(); it.hasNext(); ) {
                    AiBook.Job job = it.next();
                    if (job.id == jobId) {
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
                    if (job.id == jobId) {
                        it.remove();
                        charge(level, id, job);
                        OwnerMessages.toOwner(level.getServer(), id, Component.translatable("data_center_addon.ai.msg.cancelled",
                                Component.translatable(job.kind.key()), Money.usd(job.penaltyCents)).withStyle(ChatFormatting.RED));
                        book.setDirty();
                        return;
                    }
                }
            }
        }
    }

    /** What the AI Manager screen shows for the account. */
    static AiSnapshot snapshot(ServerLevel level, UUID id, boolean connected) {
        AiBook.Account account = account(level, id);
        long today = DataCenterApi.currentDate(level).toEpochDay();
        List<AiSnapshot.Job> offers = new ArrayList<>();
        for (AiBook.Job job : account.offers) {
            offers.add(view(job, true, today));
        }
        List<AiSnapshot.Job> active = new ArrayList<>();
        for (AiBook.Job job : account.active) {
            active.add(view(job, false, today));
        }
        AiJobKind.Era era = AiJobKind.Era.of(DataCenterApi.currentDate(level));
        return new AiSnapshot(connected, lastSupply(id), demand(id), AiMarket.referenceCompute(level), era.ordinal(), offers, active);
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
