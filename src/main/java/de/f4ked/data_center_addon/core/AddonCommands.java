package de.f4ked.data_center_addon.core;

import com.example.datacenter.api.DataCenterApi;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import de.f4ked.data_center_addon.Data_center_addon;
import de.f4ked.data_center_addon.bridge.HookReport;
import de.f4ked.data_center_addon.progression.GoalText;
import de.f4ked.data_center_addon.progression.Progress;
import de.f4ked.data_center_addon.progression.Research;
import de.f4ked.data_center_addon.progression.ResearchService;
import de.f4ked.data_center_addon.progression.Stage;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;

/**
 * The {@code /dca} command: the company and its research in chat, for servers and players who prefer it to the
 * Control Center:
 * <ul>
 *   <li>{@code /dca company}: stage, Ruf, experience and the goals of the stage.</li>
 *   <li>{@code /dca research}: the research tree with levels and costs; {@code /dca research <node>} buys the
 *       next level.</li>
 *   <li>{@code /dca hooks} (operators): which hooks into Data Center are in place.</li>
 * </ul>
 */
@EventBusSubscriber(modid = Data_center_addon.MODID)
public final class AddonCommands {
    private AddonCommands() {
    }

    @SubscribeEvent
    static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("dca")
                .then(Commands.literal("company").executes(AddonCommands::company))
                .then(Commands.literal("research")
                        .executes(AddonCommands::researchList)
                        .then(Commands.argument("node", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        Arrays.stream(Research.values()).map(Research::id), b))
                                .executes(AddonCommands::researchBuy)))
                .then(Commands.literal("hooks")
                        .requires(source -> source.hasPermission(2))
                        .executes(HookReport::command)));
    }

    private static int company(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        UUID owner = Accounts.owner(player);
        Account account = Accounts.get(player.server, owner);
        Stage stage = Stage.of(account.stage());
        CommandSourceStack source = context.getSource();
        source.sendSuccess(() -> Component.translatable("data_center_addon.company.head", stage.number(),
                Component.translatable(stage.key())).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        source.sendSuccess(() -> Component.translatable("data_center_addon.company.figures",
                String.format(Locale.ROOT, "%.1f", account.ruf()), account.experience()), false);
        if (stage.last()) {
            source.sendSuccess(() -> Component.translatable("data_center_addon.company.top").withStyle(ChatFormatting.GREEN), false);
            return Command.SINGLE_SUCCESS;
        }
        Stage next = Stage.of(stage.number() + 1);
        source.sendSuccess(() -> Component.translatable("data_center_addon.company.goals", next.number(),
                Component.translatable(next.key())), false);
        for (Progress.GoalStatus goal : Progress.status(player.server, owner)) {
            MutableComponent line = Component.literal(goal.met() ? "  ✔ " : "  ✘ ")
                    .append(GoalText.text(goal.goal()))
                    .append(Component.literal(" (" + GoalText.value(goal.goal(), goal.value()) + ")"));
            source.sendSuccess(() -> line.withStyle(goal.met() ? ChatFormatting.GREEN : ChatFormatting.GRAY), false);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int researchList(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        UUID owner = Accounts.owner(player);
        Account account = Accounts.get(player.server, owner);
        CommandSourceStack source = context.getSource();
        source.sendSuccess(() -> Component.translatable("data_center_addon.research.head", account.experience())
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), false);
        for (Research.Branch branch : Research.Branch.values()) {
            source.sendSuccess(() -> Component.translatable(branch.key()).withStyle(ChatFormatting.WHITE), false);
            for (Research node : Research.of(branch)) {
                int level = account.research(node.name());
                MutableComponent line = Component.literal("  " + node.id() + " ").withStyle(ChatFormatting.YELLOW)
                        .append(Component.translatable(node.key()).withStyle(ChatFormatting.WHITE))
                        .append(Component.literal(" " + level + "/" + node.max + " ").withStyle(ChatFormatting.GRAY));
                if (level >= node.max) {
                    line.append(Component.translatable("data_center_addon.research.maxed").withStyle(ChatFormatting.GREEN));
                } else if (account.stage() < node.stage) {
                    line.append(Component.translatable("data_center_addon.research.needs_stage", node.stage)
                            .withStyle(ChatFormatting.DARK_GRAY));
                } else {
                    long usd = ResearchService.cents(node, level + 1);
                    boolean ready = account.experience() >= node.experience(level + 1)
                            && DataCenterApi.balanceCents(player.serverLevel(), owner) >= usd;
                    line.append(Component.translatable("data_center_addon.research.cost", node.experience(level + 1),
                            Money.usd(usd)).withStyle(ready ? ChatFormatting.GREEN : ChatFormatting.GOLD));
                }
                line.append(Component.literal(" – ").withStyle(ChatFormatting.DARK_GRAY))
                        .append(Component.translatable(node.key() + ".effect",
                                number(node.effect(Math.min(node.max, level + 1)))).withStyle(ChatFormatting.GRAY));
                source.sendSuccess(() -> line, false);
            }
        }
        source.sendSuccess(() -> Component.translatable("data_center_addon.research.how").withStyle(ChatFormatting.DARK_GRAY), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int researchBuy(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        String id = StringArgumentType.getString(context, "node");
        Research node = Arrays.stream(Research.values()).filter(r -> r.id().equals(id)).findFirst().orElse(null);
        if (node == null) {
            context.getSource().sendFailure(Component.translatable("data_center_addon.research.unknown", id));
            return 0;
        }
        return ResearchService.buy(player.serverLevel(), Accounts.owner(player), node) == ResearchService.Result.DONE ? 1 : 0;
    }

    private static String number(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.format(Locale.ROOT, "%.1f", value);
    }
}
