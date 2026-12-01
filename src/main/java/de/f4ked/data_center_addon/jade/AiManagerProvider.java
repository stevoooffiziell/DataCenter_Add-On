package de.f4ked.data_center_addon.jade;

import com.example.datacenter.client.screen.GuiText;
import de.f4ked.data_center_addon.Data_center_addon;
import de.f4ked.data_center_addon.ai.AiJade;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/** AI Manager: the accelerator compute it gets against what the jobs want, the running jobs and the own models. */
public final class AiManagerProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    public static final AiManagerProvider INSTANCE = new AiManagerProvider();
    private static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(Data_center_addon.MODID, "ai_manager");

    private AiManagerProvider() {
    }

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        if (accessor.getLevel() instanceof ServerLevel level && accessor.getPlayer() instanceof ServerPlayer player) {
            data.put("addonAi", AiJade.manager(level, accessor.getPosition(), player));
        }
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        CompoundTag tag = accessor.getServerData().getCompound("addonAi");
        if (tag.isEmpty()) {
            return;
        }
        if (!tag.getBoolean("connected")) {
            tooltip.add(Component.translatable("data_center_addon.ai.not_connected").withStyle(ChatFormatting.GOLD));
            return;
        }
        long compute = tag.getLong("compute"), demand = tag.getLong("demand");
        tooltip.add(Component.translatable("data_center_addon.jade.ai.compute", AiJade.flops(compute), AiJade.flops(demand))
                .withStyle(demand > 0 && compute < demand ? ChatFormatting.GOLD : ChatFormatting.GRAY));
        tooltip.add(Component.translatable("data_center_addon.jade.ai.jobs", tag.getInt("jobs"), tag.getInt("maxJobs")));
        int models = tag.getInt("models");
        if (models > 0) {
            tooltip.add(Component.translatable("data_center_addon.jade.ai.models", models,
                    GuiText.compactUsd(tag.getLong("apiCents"))).withStyle(ChatFormatting.GREEN));
        }
        if (tag.getInt("training") >= 0) {
            tooltip.add(Component.translatable("data_center_addon.jade.ai.training", tag.getInt("training"))
                    .withStyle(ChatFormatting.AQUA));
        }
    }
}
