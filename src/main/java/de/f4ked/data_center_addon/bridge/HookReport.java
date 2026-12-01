package de.f4ked.data_center_addon.bridge;

import com.mojang.brigadier.Command;
import com.mojang.logging.LogUtils;
import de.f4ked.data_center_addon.Data_center_addon;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Reports the add-on's hooks into Data Center ({@link HookCheck}): once in the log when a server starts, and
 * on request with {@code /dca hooks}. A missing hook means Data Center changed that method; the feature
 * behind it is off until the add-on is updated. Mixins whose target class has not been loaded yet are not
 * counted.
 */
@EventBusSubscriber(modid = Data_center_addon.MODID)
public final class HookReport {
    private static final Logger LOGGER = LogUtils.getLogger();

    private HookReport() {
    }

    /** One line per problem; empty when every hook is in place. */
    public static List<String> problems() {
        List<String> problems = new ArrayList<>();
        Map<String, List<String>> applied = HookCheck.applied();
        for (String mixin : HookCheck.expected()) {
            List<String> missing = applied.get(mixin);
            if (missing == null) {
                problems.add(mixin + ": not applied");
            } else if (!missing.isEmpty()) {
                problems.add(mixin + ": " + String.join(", ", missing) + " not in place");
            }
        }
        return problems;
    }

    /** Mixins with every handler in place, and all mixins expected so far. */
    private static int[] counts() {
        Map<String, List<String>> applied = HookCheck.applied();
        List<String> expected = HookCheck.expected();
        int fine = 0;
        for (String mixin : expected) {
            List<String> missing = applied.get(mixin);
            if (missing != null && missing.isEmpty()) {
                fine++;
            }
        }
        return new int[] {fine, expected.size()};
    }

    @SubscribeEvent
    static void onServerStarted(ServerStartedEvent event) {
        int[] counts = counts();
        List<String> problems = problems();
        if (problems.isEmpty()) {
            LOGGER.info("Data Center AddOn: all {} hooks into Data Center are in place", counts[1]);
        } else {
            LOGGER.warn("Data Center AddOn: {} of {} hooks into Data Center are in place. The features behind the "
                    + "others are off until the add-on supports this Data Center version:", counts[0], counts[1]);
            problems.forEach(p -> LOGGER.warn("  {}", p));
        }
    }

    @SubscribeEvent
    static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("dca")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("hooks").executes(context -> {
                    int[] counts = counts();
                    List<String> problems = problems();
                    context.getSource().sendSuccess(() -> Component.translatable("data_center_addon.hooks.summary",
                                    counts[0], counts[1])
                            .withStyle(problems.isEmpty() ? ChatFormatting.GREEN : ChatFormatting.GOLD), false);
                    for (String problem : problems) {
                        context.getSource().sendSuccess(() -> Component.literal("  " + problem).withStyle(ChatFormatting.RED), false);
                    }
                    return Command.SINGLE_SUCCESS;
                })));
    }
}
