package de.f4ked.data_center_addon.hosting.market;

import com.example.datacenter.api.DataCenterApi;
import com.example.datacenter.hosting.CustomerSegment;
import com.example.datacenter.hosting.HostingDemand;
import com.example.datacenter.hosting.HostingGrowth;
import com.example.datacenter.hosting.HostingMode;
import com.example.datacenter.hosting.HostingModeRates;
import com.example.datacenter.hosting.HostingProduct;
import com.example.datacenter.hosting.HostingRackBlock;
import com.example.datacenter.mining.MiningEra;
import com.example.datacenter.ConfigSync;
import com.example.datacenter.shop.ShopCatalog;
import com.example.datacenter.shop.ShopEntry;
import com.example.datacenter.shop.ShopPricing;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.logging.LogUtils;
import de.f4ked.data_center_addon.Config;
import de.f4ked.data_center_addon.Data_center_addon;
import de.f4ked.data_center_addon.hosting.reputation.CustomerTier;
import de.f4ked.data_center_addon.shop.AddonPrebuilts;
import de.f4ked.data_center_addon.shop.PrebuiltLine;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * {@code /dcaddon balance [year] [product] [months] [renown]}: simulates a new company with the game's own
 * formulas, day by day, and shows how fast it grows: customers, potential, places, income, cash, and when
 * it can afford the next server or rack — in game months and in real minutes at the world's calendar pace.
 * <p>
 * The simulated player starts with one rack and one server of the product's pre-built line (bought on
 * credit, so the cash starts negative), offers all places from the first day and buys another server as
 * soon as the places are nearly taken and the cash allows it (and another rack when the bays are full).
 * Counted: the market model (pool, awareness, competitors, market events, closing the gap, word of mouth,
 * waiting list, churn), the list price and the segment mix, Data Center's income multiplier, the start
 * bonus, the founding grant, the setup fee and the control panel licence. Not counted: power, cooling,
 * repairs, outages, milestones, contracts, prepayments and the founding loan; the renown stays as given.
 */
@EventBusSubscriber(modid = Data_center_addon.MODID)
public final class BalanceReport {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final double HOURS_PER_MONTH = 730.5;
    private static final double DAY_MONTHS = 24.0 / HOURS_PER_MONTH;
    /** Buy more places when this share of them is taken (customers and waiting). */
    private static final double BUY_AT = 0.9;
    private static final int MAX_SERVERS = 200;

    private BalanceReport() {
    }

    @SubscribeEvent
    static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("dcaddon")
                .requires(s -> s.hasPermission(2))
                .then(Commands.literal("balance")
                        .executes(c -> run(c, null, "web", 24, 0))
                        .then(Commands.argument("year", IntegerArgumentType.integer(1990, 2100))
                                .executes(c -> run(c, IntegerArgumentType.getInteger(c, "year"), "web", 24, 0))
                                .then(Commands.argument("product", StringArgumentType.word())
                                        .suggests((c, b) -> {
                                            for (String p : List.of("web", "mail", "reseller", "game", "vps")) {
                                                b.suggest(p);
                                            }
                                            return b.buildFuture();
                                        })
                                        .executes(c -> run(c, IntegerArgumentType.getInteger(c, "year"),
                                                StringArgumentType.getString(c, "product"), 24, 0))
                                        .then(Commands.argument("months", IntegerArgumentType.integer(1, 240))
                                                .executes(c -> run(c, IntegerArgumentType.getInteger(c, "year"),
                                                        StringArgumentType.getString(c, "product"),
                                                        IntegerArgumentType.getInteger(c, "months"), 0))
                                                .then(Commands.argument("renown", IntegerArgumentType.integer(0, 2500))
                                                        .executes(c -> run(c, IntegerArgumentType.getInteger(c, "year"),
                                                                StringArgumentType.getString(c, "product"),
                                                                IntegerArgumentType.getInteger(c, "months"),
                                                                IntegerArgumentType.getInteger(c, "renown")))))))));
    }

    private static int run(CommandContext<CommandSourceStack> c, @Nullable Integer year, String productName, int months, int renown) {
        CommandSourceStack source = c.getSource();
        ServerLevel level = source.getServer().overworld();
        HostingProduct product = switch (productName.toLowerCase(Locale.ROOT)) {
            case "web" -> HostingProduct.SHARED_WEB;
            case "mail" -> HostingProduct.SHARED_MAIL;
            case "reseller" -> HostingProduct.SHARED_RESELLER;
            case "game" -> HostingProduct.SHARED_GAME;
            case "vps" -> HostingProduct.VPS;
            default -> null;
        };
        if (product == null) {
            source.sendFailure(Component.literal("Product: web, mail, reseller, game or vps"));
            return 0;
        }
        LocalDate start = year == null ? DataCenterApi.currentDate(level) : LocalDate.of(year, 1, 1);
        List<String> lines;
        try {
            lines = simulate(level, product, start, months, renown);
        } catch (RuntimeException e) {
            LOGGER.error("Balance report failed", e);
            source.sendFailure(Component.literal("Balance report failed: " + e));
            return 0;
        }
        Path file = source.getServer().getServerDirectory().resolve("data_center_addon-balance.txt");
        try {
            Files.write(file, lines, StandardCharsets.UTF_8);
        } catch (Exception e) {
            LOGGER.warn("Could not write {}", file, e);
        }
        for (String line : lines) {
            LOGGER.info("[balance] {}", line);
        }
        for (String line : lines) {
            source.sendSuccess(() -> Component.literal(line).withStyle(line.startsWith("!") ? ChatFormatting.GOLD
                    : line.startsWith("#") ? ChatFormatting.AQUA : ChatFormatting.GRAY), false);
        }
        source.sendSuccess(() -> Component.literal("Report: " + file.toAbsolutePath()).withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    // ------------------------------------------------------------------ the simulation

    private record Rack(ShopEntry entry, int bays, double priceUsd) {
    }

    static List<String> simulate(ServerLevel level, HostingProduct product, LocalDate start, int months, int renown) {
        List<String> out = new ArrayList<>();
        int pace = MiningEra.fictionalDaysPerMcDay();
        double minutesPerDay = 20.0 / pace;
        PrebuiltLine line = switch (product.mode()) {
            case VPS -> PrebuiltLine.VPS;
            case SHARED -> product == HostingProduct.SHARED_GAME ? PrebuiltLine.GAME : PrebuiltLine.WEB;
            default -> PrebuiltLine.WEB;
        };
        CustomerTier tier = tierFor(renown);
        boolean panel = product.mode() == HostingMode.SHARED && product != HostingProduct.SHARED_GAME
                && com.example.datacenter.Config.SOFTWARE_ENABLED.get();
        double incomeMultiplier = com.example.datacenter.Config.HOSTING_INCOME_MULTIPLIER.get();

        out.add("# Balance " + product.name() + " from " + start + ", " + months + " game months, renown " + renown
                + " (" + tier.name() + "), pace " + pace + " days per MC day = " + fmt(30.4375 * minutesPerDay, 1)
                + " real min per game month");

        MarketBook book = MarketBook.get(level.getServer());
        MarketBook.Entry entry = new MarketBook.Entry();
        entry.awareness = 0;
        double[] counts = new double[CustomerSegment.values().length];
        double cash = 0, bonusRevenue = 0, totalRevenue = 0, totalFees = 0;
        int servers = 0, racks = 0, bays = 0;
        double placesTotal = 0, hardwareUsd = 0, earnedUsd = 0;
        boolean grantPaid = false;
        boolean evenNoted = false, noHardwareNoted = false;
        double monthRevenue = 0, monthFees = 0, lastMonthUsd = 0;
        LocalDate date = start;
        int days = (int) Math.round(months * 30.4375);
        out.add("month | date       | real min | customers | waiting | potential |  places | servers | income/month |    cash");

        for (int day = 0; day <= days; day++) {
            // buy: one server at the start, then whenever the places are nearly taken
            Server offer = serverOn(line, product, date);
            Rack rack = rackOn(date);
            if ((offer == null || rack == null) && servers == 0 && !noHardwareNoted) {
                noHardwareNoted = true;
                out.add("! day " + day + ": no " + (offer == null ? "pre-built server" : "hosting rack") + " on sale yet; waiting");
            }
            if (offer != null && rack != null && servers < MAX_SERVERS) {
                double places = placesTotal;
                double taken = total(counts) + entry.waiting;
                boolean want = servers == 0 || taken >= BUY_AT * places;
                double cost = offer.priceUsd + (servers >= bays ? rack.priceUsd() : 0);
                if (want && (servers == 0 || cash >= cost)) {
                    if (servers >= bays) {
                        racks++;
                        bays += rack.bays;
                        cash -= rack.priceUsd();
                        out.add("! day " + day + " (" + fmt(day * minutesPerDay, 0) + " real min): rack " + racks + " for $"
                                + fmt(rack.priceUsd(), 0) + " (" + rack.bays + " bays)");
                    }
                    servers++;
                    cash -= offer.priceUsd;
                    placesTotal += offer.places;
                    hardwareUsd += cost;
                    out.add("! day " + day + " (" + fmt(day * minutesPerDay, 0) + " real min): server " + servers + " "
                            + offer.name + " for $" + fmt(offer.priceUsd, 0) + ", " + fmt(offer.places, 1) + " places each");
                }
            }
            double places = placesTotal;

            // the market, as the customer book moves it
            if (places > 0) {
                entry.awareness += (1 - entry.awareness) * Math.min(1, DAY_MONTHS / MarketModel.awarenessUpMonths());
            }
            double market = MarketEvents.factor(level, product, date);
            double rivals = Competitors.factor(book, product);
            MarketModel.Reach reach = MarketModel.reach(entry, product, date, renown, tier, market, rivals, 1.0);
            double before = total(counts);
            MarketModel.step(entry, product, counts, date, reach, places, DAY_MONTHS);
            double customers = total(counts);
            double joined = Math.max(0, customers - before);

            // the money of the day
            double mixNet = mixNet(product, counts, date);
            double monthly = customers * HostingModeRates.unitNet(product, date) * mixNet;
            if (panel) {
                monthly -= HostingModeRates.PANEL_USD_PER_MONTH * servers;
            }
            monthly = Math.max(0, monthly) * incomeMultiplier * HostingDemand.factor(level, date, product.mode()) * tier.income;
            double income = monthly * DAY_MONTHS;
            double bonus = income * bonusFactor(day, bonusRevenue);
            bonusRevenue += income;
            double fee = joined * HostingModeRates.unitUsd(product, date) * Config.setupFeeMonths() * tier.income;
            if (!grantPaid && income > 0) {
                grantPaid = true;
                cash += Config.foundingGrantCents() / 100.0;
                out.add("! day " + day + " (" + fmt(day * minutesPerDay, 0) + " real min): first income, founding grant $"
                        + fmt(Config.foundingGrantCents() / 100.0, 0));
            }
            cash += income + bonus + fee;
            totalRevenue += income + bonus;
            totalFees += fee;
            monthRevenue += income + bonus;
            monthFees += fee;
            earnedUsd += income + bonus + fee;
            if (!evenNoted && hardwareUsd > 0 && earnedUsd >= hardwareUsd) {
                evenNoted = true;
                out.add("! day " + day + " (" + fmt(day * minutesPerDay, 0) + " real min): income and fees have paid for all hardware so far ($"
                        + fmt(hardwareUsd, 0) + ", founding grant not counted)");
            }

            boolean monthEnd = day > 0 && (day % 30 == 0 || day == days);
            if (monthEnd || day == 0) {
                int month = (int) Math.round(day / 30.4375);
                out.add(String.format(Locale.ROOT, "%5d | %s | %8.0f | %9.1f | %7.1f | %9.1f | %7.1f | %7d | %12s | %7s",
                        month, date, day * minutesPerDay, customers, entry.waiting, reach.potential(), places, servers,
                        "$" + fmt(day == 0 ? 0 : (monthRevenue + monthFees) * 30.0 / Math.min(30, day % 30 == 0 ? 30 : day % 30), 0),
                        "$" + fmt(cash, 0)));
                if (day > 0 && day % 30 == 0) {
                    lastMonthUsd = monthRevenue + monthFees;
                }
                monthRevenue = 0;
                monthFees = 0;
            }
            date = date.plusDays(1);
        }
        out.add("# last month: $" + fmt(lastMonthUsd, 0) + " = $" + fmt(lastMonthUsd / (30.4375 * minutesPerDay) * 60, 0)
                + " per real hour; hardware bought $" + fmt(hardwareUsd, 0));
        double pool = MarketPool.pool(product, date);
        out.add("# end: rack income $" + fmt(totalRevenue, 0) + " (start bonus included), setup fees $" + fmt(totalFees, 0)
                + ", pool " + fmt(pool, 0) + ", per customer $" + fmt(HostingModeRates.unitNet(product, date), 2)
                + " net a month (list $" + fmt(HostingModeRates.unitUsd(product, date), 2) + ")");
        out.add("# not counted: power, cooling, repairs, outages, milestones, contracts, prepayments, founding loan");
        return out;
    }

    private static double bonusFactor(int day, double revenueUsd) {
        double bonus = Config.startBonus();
        if (bonus <= 0) {
            return 0;
        }
        return switch (Config.startBonusMode()) {
            case TIME -> bonus * Math.max(0, 1 - day / (double) Config.startBonusDays());
            case REVENUE -> revenueUsd * 100 < Config.startBonusRevenueCents() ? bonus : 0;
        };
    }

    private static CustomerTier tierFor(int renown) {
        CustomerTier best = CustomerTier.HOBBYISTS;
        for (CustomerTier t : CustomerTier.values()) {
            if (renown >= t.renown && t.room == CustomerTier.HOBBYISTS.room) {
                best = t;
            }
        }
        return best;
    }

    private static double mixNet(HostingProduct product, double[] counts, LocalDate date) {
        if (total(counts) <= 0) {
            return 1.0;
        }
        double pay = HostingGrowth.average(product, counts, date, HostingGrowth.Factor.PAY);
        double traffic = HostingGrowth.average(product, counts, date, HostingGrowth.Factor.TRAFFIC);
        return pay * HostingGrowth.lineFactor(product, date, traffic);
    }

    private static double total(double[] counts) {
        double sum = 0;
        for (double c : counts) {
            sum += c;
        }
        return sum;
    }

    // ------------------------------------------------------------------ hardware and prices

    private record Server(String name, double priceUsd, double places) {
    }

    @Nullable
    private static Server serverOn(PrebuiltLine line, HostingProduct product, LocalDate date) {
        ShopEntry e = AddonPrebuilts.onSaleOf(line, date).orElse(null);
        for (PrebuiltLine other : PrebuiltLine.values()) {
            if (e == null && (other.kind == PrebuiltLine.Kind.STARTER || other.kind == PrebuiltLine.Kind.ECO
                    || other.kind == line.kind)) {
                e = AddonPrebuilts.onSaleOf(other, date).orElse(null);
            }
        }
        if (e == null) {
            return null;
        }
        AddonPrebuilts.Hardware hw = AddonPrebuilts.hardwareOf(e);
        if (hw == null) {
            return null;
        }
        double price = AddonPrebuilts.chassis().map(ch -> priceOn(ch, date)).orElse(0.0);
        for (Map.Entry<ShopEntry, Integer> part : hw.parts().entrySet()) {
            price += priceOn(part.getKey(), date) * part.getValue();
        }
        price *= hw.markup();
        double places = HostingModeRates.capacity(product, date, hw.compute(), hw.ramMb(), hw.diskGb(), 1.0, 1.0);
        return new Server(e.createStack().getHoverName().getString(), price, places);
    }

    @Nullable
    private static Rack rackOn(LocalDate date) {
        Rack best = null;
        for (ShopEntry e : ShopCatalog.staticEntries()) {
            ItemStack stack;
            try {
                stack = e.createStack();
            } catch (RuntimeException ex) {
                continue;
            }
            if (!(stack.getItem() instanceof BlockItem bi) || !(bi.getBlock() instanceof HostingRackBlock block)) {
                continue;
            }
            if (date.isBefore(e.releaseDate()) && !ShopCatalog.fromWorldStart(e)) {
                continue;
            }
            double price = priceOn(e, date);
            int rackBays = block.bayCapacity();
            if (best == null || price / rackBays < best.priceUsd() / best.bays()) {
                best = new Rack(e, rackBays, price);
            }
        }
        return best;
    }

    /** A shop price on a date: the list price, falling with the years except for fixed list prices (no scarcity). */
    static double priceOn(ShopEntry e, LocalDate date) {
        double multiplier = 1.0;
        if (!ShopPricing.FIXED_LIST_PRICE.contains(e.category())) {
            double years = Math.max(0.0, ChronoUnit.DAYS.between(e.releaseDate(), date) / 365.25);
            multiplier = Math.max(ConfigSync.usedFloor(), Math.pow(1.0 - ConfigSync.annualDepreciation(), years));
        }
        return e.priceUsdCents() * multiplier * ConfigSync.priceMultiplier() / 100.0;
    }

    private static String fmt(double v, int decimals) {
        return String.format(Locale.ROOT, "%,." + decimals + "f", v);
    }
}
