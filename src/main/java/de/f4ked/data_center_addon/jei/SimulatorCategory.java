package de.f4ked.data_center_addon.jei;

import com.example.datacenter.registry.ModBlocks;
import com.example.datacenter.simulation.SimPrograms;
import de.f4ked.data_center_addon.Data_center_addon;
import de.f4ked.data_center_addon.industry.market.MarketCatalog;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What Data Center's Simulator can produce: one page per simulation program, with its name, the compute a
 * roll needs, and every good with its chance per roll and its base price on the commodity market.
 */
final class SimulatorCategory implements IRecipeCategory<SimulatorCategory.Entry> {
    static final RecipeType<Entry> TYPE = RecipeType.create(Data_center_addon.MODID, "simulator", Entry.class);
    private static final int COLUMNS = 9, ROWS = 5, TOP = 24;
    private static final int WIDTH = COLUMNS * 18, HEIGHT = TOP + ROWS * 18;

    /** One program; {@code goods} are its goods of installed mods, at most a page full. */
    record Entry(Component name, int accent, long costBytes, List<MarketCatalog.Good> goods, List<Double> chances) {
    }

    private final IDrawable icon;

    SimulatorCategory(IGuiHelper gui) {
        this.icon = gui.createDrawableItemStack(new ItemStack(ModBlocks.SIMULATOR.get()));
    }

    /** The pages of every program the registries know, in Data Center's order. */
    static List<Entry> entries(RegistryAccess access) {
        MarketCatalog catalog = MarketCatalog.of(access);
        List<Entry> entries = new ArrayList<>();
        for (MarketCatalog.Program p : catalog.programs()) {
            List<MarketCatalog.Good> goods = new ArrayList<>();
            List<Double> chances = new ArrayList<>();
            for (int i = 0; i < p.items().size() && goods.size() < COLUMNS * ROWS; i++) {
                MarketCatalog.Good good = catalog.good(p.items().get(i));
                if (good != null) {
                    goods.add(good);
                    chances.add(p.chances().get(i));
                }
            }
            entries.add(new Entry(SimPrograms.displayName(p.program(), p.id()), p.program().accent(), p.costBytes(),
                    List.copyOf(goods), List.copyOf(chances)));
        }
        return entries;
    }

    @Override
    public RecipeType<Entry> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("block.datacenter.simulator");
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    /** A chance as a short percentage: 12 %, 1.5 %, 0.32 %. */
    static String chance(double chance) {
        double pct = chance * 100;
        String format = pct >= 10 ? "%.0f" : pct >= 1 ? "%.1f" : "%.2f";
        return String.format(Locale.ROOT, format, pct) + " %";
    }

    /** Bytes as KB, MB or GB (decimal, like Data Center's load steps). */
    static String bytes(long bytes) {
        if (bytes >= 1_000_000_000L) {
            return String.format(Locale.ROOT, "%.1f GB", bytes / 1e9);
        }
        if (bytes >= 1_000_000L) {
            return String.format(Locale.ROOT, "%.1f MB", bytes / 1e6).replace(".0 ", " ");
        }
        if (bytes >= 1_000L) {
            return String.format(Locale.ROOT, "%.0f KB", bytes / 1e3);
        }
        return bytes + " B";
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, Entry entry, IFocusGroup focuses) {
        for (int i = 0; i < entry.goods().size(); i++) {
            MarketCatalog.Good good = entry.goods().get(i);
            double chance = entry.chances().get(i);
            builder.addSlot(RecipeIngredientRole.OUTPUT, (i % COLUMNS) * 18 + 1, TOP + (i / COLUMNS) * 18 + 1)
                    .setStandardSlotBackground()
                    .addItemStack(new ItemStack(good.item()))
                    .addRichTooltipCallback((view, tooltip) -> {
                        tooltip.add(Component.translatable("data_center_addon.jei.simulator.chance", chance(chance))
                                .withStyle(ChatFormatting.GRAY));
                        tooltip.add(Component.translatable("data_center_addon.jei.simulator.market",
                                com.example.datacenter.client.screen.GuiText.compactUsd(Math.round(good.baseCents())))
                                .withStyle(ChatFormatting.GOLD));
                    });
        }
    }

    @Override
    public void draw(Entry entry, IRecipeSlotsView slots, GuiGraphics g, double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;
        g.drawString(font, entry.name(), 0, 2, 0xFF000000 | entry.accent(), true);
        g.drawString(font, Component.translatable("data_center_addon.jei.simulator.cost", bytes(entry.costBytes())), 0, 13,
                0xFF808080, false);
    }
}
