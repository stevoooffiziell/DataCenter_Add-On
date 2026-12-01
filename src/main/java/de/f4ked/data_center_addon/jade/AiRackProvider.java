package de.f4ked.data_center_addon.jade;

import de.f4ked.data_center_addon.Data_center_addon;
import de.f4ked.data_center_addon.ai.AiPods;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/** AI Rack: whether it is part of an AI Pod (a full cabinet of three) and gets the pod's bonus. */
public final class AiRackProvider implements IBlockComponentProvider {
    public static final AiRackProvider INSTANCE = new AiRackProvider();
    private static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(Data_center_addon.MODID, "ai_pod");

    private AiRackProvider() {
    }

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        int bonus = (int) Math.round(AiPods.BONUS * 100);
        if (AiPods.inPod(accessor.getLevel(), accessor.getPosition(), accessor.getBlockState())) {
            tooltip.add(Component.translatable("data_center_addon.jade.ai.pod", bonus).withStyle(ChatFormatting.AQUA));
        } else {
            tooltip.add(Component.translatable("data_center_addon.jade.ai.no_pod", bonus).withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
