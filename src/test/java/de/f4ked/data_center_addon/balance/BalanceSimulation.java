package de.f4ked.data_center_addon.balance;

import com.example.datacenter.certification.CertificationTier;
import de.f4ked.data_center_addon.economy.RunningCosts;
import de.f4ked.data_center_addon.progression.Goal;
import de.f4ked.data_center_addon.progression.Rates;
import de.f4ked.data_center_addon.progression.Research;
import de.f4ked.data_center_addon.progression.Stage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The balance simulation: a model player runs a company day by day through all five expansion stages.
 * <p>
 * <b>Taken from the add-on itself</b>, so the report changes when they change: the stage goals and reputation caps
 * ({@link Stage}), how the Ruf follows the uptime and where experience comes from ({@link Rates}), the running costs
 * ({@link RunningCosts}), research costs and effects ({@link Research}) and Data Center's room multipliers
 * ({@link CertificationTier}).
 * <p>
 * <b>Assumed</b> (the fields of {@link Assumptions}): Data Center's hosting market as one blended product (orders per
 * month, churn, net income per customer, customers per machine, following docs/hosting-einnahmen.md), prices of
 * machines and of what the goals need built, power per machine, and how much an AI Pod earns. These are a model of
 * Data Center 2.1.3, not the game; the beta checks them in play.
 * <p>
 * The model player buys what the next stage needs as soon as the cash allows (keeping a month of costs back),
 * adds machines when they are nearly full and researches Service Quality and Storage Density when it can. At the
 * default pace one in-world month is one Minecraft day, 20 minutes of real time.
 */
public final class BalanceSimulation {
    /** In-world days of a month in the model. */
    static final int DAYS_PER_MONTH = 30;
    /** Real minutes of one in-world day: one Minecraft day (20 minutes) is one month. */
    static final double MINUTES_PER_DAY = 20.0 / DAYS_PER_MONTH;
    /** Target real time to reach each stage (index = stage number), in hours. Stage 5 after about 20 hours. */
    public static final double[] TARGET_HOURS = {0, 0, 1, 4, 10, 20};

    /** What the model takes as given. Amounts in US dollars. */
    public record Assumptions(
            double startCash,
            /* hosting market, blended over shared, game, VPS and colocation */
            double ordersPerMonth, double churnPerMonth, double netPerCustomer, double customersPerMachine,
            /* the hardware */
            double machinePrice, double powerPerMachine, double uptime,
            /* what the goals need built */
            double tier1Room, double tier2Room, double tier3Room, double ups, double generationPerMachine,
            double coldPlate, double aiPod,
            /* an AI Pod at work */
            double aiPodPerMonth, double aiJobsPerMonth, int aiPodCards,
            double runningCostFactor, int maxDays) {

        public static Assumptions standard() {
            return new Assumptions(
                    5_000,
                    45, 0.03, 6.5, 60,
                    2_000, 25, 0.998,
                    3_000, 10_000, 40_000, 8_000, 600,
                    1_500, 45_000,
                    6_000, 2, 12,
                    1.0, 120 * DAYS_PER_MONTH);
        }

        public Assumptions withRunningCosts(double factor) {
            return new Assumptions(startCash, ordersPerMonth, churnPerMonth, netPerCustomer, customersPerMachine,
                    machinePrice, powerPerMachine, uptime, tier1Room, tier2Room, tier3Room, ups, generationPerMachine,
                    coldPlate, aiPod, aiPodPerMonth, aiJobsPerMonth, aiPodCards, factor, maxDays);
        }
    }

    /** One month of the run. */
    public record Month(int month, int stage, int machines, double customers, double ruf, long experience,
                        double cash, double income, double costs) {
        public double result() {
            return income - costs;
        }
    }

    /**
     * The outcome.
     *
     * @param stageDay day each stage was reached (index = stage number; stage 1 on day 0, -1 if never)
     */
    public record Result(int[] stageDay, List<Month> months, double lowestCash) {
        public double hours(int stage) {
            return stageDay[stage] < 0 ? Double.NaN : stageDay[stage] * MINUTES_PER_DAY / 60;
        }

        public boolean reached(int stage) {
            return stageDay[stage] >= 0;
        }
    }

    // ------------------------------------------------------------------ state of the model company

    private final Assumptions a;
    private double cash, customers, ruf = de.f4ked.data_center_addon.core.Account.START_RUF, experienceFraction;
    private long experience;
    private int stage = 1, machines, room, ups, coldPlates, aiPods, generationFor;
    private final int[] research = new int[Research.values().length];
    private double monthIncome, monthCosts, lowestCash;

    private BalanceSimulation(Assumptions a) {
        this.a = a;
        this.cash = a.startCash();
        this.lowestCash = cash;
    }

    public static Result run(Assumptions a) {
        return new BalanceSimulation(a).simulate();
    }

    private Result simulate() {
        int[] stageDay = {-1, 0, -1, -1, -1, -1};
        List<Month> months = new ArrayList<>();
        for (int day = 1; day <= a.maxDays() && stageDay[5] < 0; day++) {
            day();
            buy();
            if (checkStage()) {
                stageDay[stage] = day;
            }
            if (day % DAYS_PER_MONTH == 0) {
                close();
                months.add(new Month(day / DAYS_PER_MONTH, stage, machines, customers, ruf, experience, cash,
                        monthIncome, monthCosts));
                monthIncome = monthCosts = 0;
            }
            lowestCash = Math.min(lowestCash, cash);
        }
        return new Result(stageDay, List.copyOf(months), lowestCash);
    }

    private int level(Research r) {
        return research[r.ordinal()];
    }

    private double capacity() {
        return machines * a.customersPerMachine() * Research.STORAGE_DENSITY.factor(level(Research.STORAGE_DENSITY));
    }

    private double greenShare() {
        return machines == 0 ? 0 : Math.min(1, generationFor / (double) machines);
    }

    /** One in-world day: customers come and go, money comes in, power is paid, Ruf and experience move. */
    private void day() {
        double reputation = Math.min(ruf * 10, Stage.of(stage).reputationCap);
        double reach = 1 + 2 * reputation / 1000;
        double space = Math.max(0, capacity() - customers);
        customers += Math.min(space, a.ordersPerMonth() * reach / DAYS_PER_MONTH);
        customers -= customers * a.churnPerMonth() / DAYS_PER_MONTH;

        double income = customers * a.netPerCustomer() * CertificationTier.ofLevel(room).hostingIncomeMultiplier / DAYS_PER_MONTH
                + aiPods * a.aiPodPerMonth() / DAYS_PER_MONTH;
        double power = machines * a.powerPerMachine() * (1 - greenShare()) / DAYS_PER_MONTH;
        cash += income - power;
        monthIncome += income;
        monthCosts += power;

        if (machines > 0) {
            ruf = Rates.rufAfter(ruf, Rates.rufTarget(a.uptime()), 1,
                    Research.SERVICE_QUALITY.factor(level(Research.SERVICE_QUALITY)));
        }
        addExperience(Rates.customerExperience(customers)
                + aiPods * a.aiJobsPerMonth() * Rates.aiJobExperience(a.aiPodCards()) / DAYS_PER_MONTH);
    }

    private void addExperience(double amount) {
        double total = experienceFraction + amount;
        long whole = (long) Math.floor(total);
        experience += whole;
        experienceFraction = total - whole;
    }

    private long[] runningCosts() {
        return new long[] {RunningCosts.staffCents(stage, machines, a.runningCostFactor()),
                RunningCosts.spaceCents(stage, a.runningCostFactor())};
    }

    /** The monthly close: running costs. */
    private void close() {
        long[] costs = runningCosts();
        double due = (costs[0] + costs[1]) / 100.0;
        cash -= due;
        monthCosts += due;
    }

    /** Money kept back before buying: a month of running costs and power. */
    private double reserve() {
        long[] costs = runningCosts();
        return (costs[0] + costs[1]) / 100.0 + machines * a.powerPerMachine();
    }

    private boolean pay(double price) {
        if (cash - price < reserve()) {
            return false;
        }
        cash -= price;
        return true;
    }

    /**
     * What the model player buys today, most needed first: what the stage goals need built, then machines when
     * they are nearly full (while it saves for a goal only when they are full), then research.
     */
    private void buy() {
        boolean saving = false;
        for (Goal goal : Stage.of(stage).goals) {
            double value = value(goal.kind());
            if (goal.met(value)) {
                continue;
            }
            switch (goal.kind()) {
                case ROOM -> {
                    double price = switch (room + 1) {
                        case 1 -> a.tier1Room();
                        case 2 -> a.tier2Room();
                        default -> a.tier3Room();
                    };
                    if (pay(price)) {
                        room++;
                    }
                }
                case UPS -> {
                    if (pay(a.ups())) {
                        ups++;
                    }
                }
                case GREEN -> {
                    if (pay(a.generationPerMachine())) {
                        generationFor++;
                    }
                }
                case COLD_PLATES -> {
                    if (pay(a.coldPlate())) {
                        coldPlates++;
                    }
                }
                case AI_PODS -> {
                    if (pay(a.aiPod())) {
                        aiPods++;
                    }
                }
                case RUNNING -> {
                    if (pay(a.machinePrice())) {
                        machines++;
                    }
                    continue;
                }
                default -> {
                    // customers and Ruf come with time and machines
                    continue;
                }
            }
            saving |= !goal.met(value(goal.kind()));
        }
        // grow when nearly full
        while (customers > (saving ? 0.97 : 0.8) * capacity() || machines == 0) {
            if (!pay(a.machinePrice())) {
                break;
            }
            machines++;
        }
        // keep own generation where the goal of stage 3 put it
        while (stage >= 3 && greenShare() < 0.5 && pay(a.generationPerMachine())) {
            generationFor++;
        }
        for (Research r : saving ? List.<Research>of() : List.of(Research.SERVICE_QUALITY, Research.STORAGE_DENSITY)) {
            int next = level(r) + 1;
            if (next <= r.max && stage >= r.stage && experience >= r.experience(next)
                    && cash - r.baseCents(next) / 100.0 >= reserve() + a.machinePrice() && pay(r.baseCents(next) / 100.0)) {
                experience -= r.experience(next);
                research[r.ordinal()] = next;
            }
        }
    }

    private double value(Goal.Kind kind) {
        return switch (kind) {
            case RUNNING -> machines;
            case CUSTOMERS -> customers;
            case RUF -> ruf;
            case ROOM -> room;
            case UPS -> ups;
            case GREEN -> greenShare() * 100;
            case COLD_PLATES -> Math.min(coldPlates, machines);
            case AI_PODS -> aiPods;
        };
    }

    private boolean checkStage() {
        Stage current = Stage.of(stage);
        if (current.last() || !current.goals.stream().allMatch(g -> g.met(value(g.kind())))) {
            return false;
        }
        stage++;
        experience += Rates.STAGE_EXPERIENCE * stage;
        return true;
    }

    // ------------------------------------------------------------------ the report

    public static List<String> report(Result r, Assumptions a) {
        List<String> out = new ArrayList<>();
        out.add("# Balance simulation");
        out.add("");
        out.add("A model player through the five expansion stages, day by day. One in-world month is one Minecraft day "
                + "(20 minutes). Stage goals, Ruf, experience, research and running costs come from the add-on; "
                + "the market and the prices are assumptions (see BalanceSimulation.Assumptions).");
        out.add("");
        out.add("| Stage | Reached on day | Month | Real time | Target |");
        out.add("|---|---|---|---|---|");
        for (int s = 1; s <= 5; s++) {
            out.add(String.format(Locale.ROOT, "| %d - %s | %s | %s | %s | %s |", s, Stage.of(s).name().toLowerCase(Locale.ROOT),
                    r.reached(s) ? r.stageDay()[s] : "never",
                    r.reached(s) ? String.valueOf(r.stageDay()[s] / DAYS_PER_MONTH + 1) : "-",
                    r.reached(s) ? String.format(Locale.ROOT, "%.1f h", r.hours(s)) : "-",
                    s == 1 ? "start" : String.format(Locale.ROOT, "%.0f h", TARGET_HOURS[s])));
        }
        out.add("");
        out.add(String.format(Locale.ROOT, "Lowest cash: $%,.0f", r.lowestCash()));
        out.add("");
        out.add("| Month | Stage | Machines | Customers | Ruf | Experience | Income | Costs | Result | Cash |");
        out.add("|---|---|---|---|---|---|---|---|---|---|");
        for (Month m : r.months()) {
            out.add(String.format(Locale.ROOT, "| %d | %d | %d | %.0f | %.1f | %d | $%,.0f | $%,.0f | $%,.0f | $%,.0f |",
                    m.month(), m.stage(), m.machines(), m.customers(), m.ruf(), m.experience(), m.income(), m.costs(),
                    m.result(), m.cash()));
        }
        out.add("");
        out.add("Assumptions: " + a);
        return out;
    }

    public static void main(String[] args) throws IOException {
        Assumptions a = Assumptions.standard();
        Result r = run(a);
        List<String> lines = report(r, a);
        lines.forEach(System.out::println);
        if (args.length > 0) {
            Path file = Path.of(args[0]);
            Files.createDirectories(file.getParent());
            Files.write(file, lines, StandardCharsets.UTF_8);
            System.out.println("Report: " + file);
        }
    }
}
