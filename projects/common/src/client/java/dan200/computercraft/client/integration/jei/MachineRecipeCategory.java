// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.integration.jei;

import dan200.computercraft.shared.unleashed.factory.MachineRecipe;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.drawable.IDrawableAnimated;
import mezz.jei.api.gui.drawable.IDrawableStatic;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

final class MachineRecipeCategory implements IRecipeCategory<MachineRecipe> {
    private static final ResourceLocation FURNACE = new ResourceLocation("minecraft", "textures/gui/container/furnace.png");
    private static final int WIDTH = 130;
    private static final int HEIGHT = 32;
    private static final int ARROW_X = 58;
    private static final int OUTPUT_X = 88;
    private static final int EXTRA_X = 110;
    private static final int TEXT = 0xFF808080;

    private final IGuiHelper gui;
    private final RecipeType<MachineRecipe> type;
    private final ItemLike machine;
    private final IDrawable background;
    private final IDrawable icon;
    private final IDrawableStatic slot;
    private final IDrawableStatic arrow;
    private final IDrawableStatic arrowFilled;
    private final Map<Integer, IDrawableAnimated> arrows = new HashMap<>();

    MachineRecipeCategory(IGuiHelper gui, RecipeType<MachineRecipe> type, ItemLike machine) {
        this.gui = gui;
        this.type = type;
        this.machine = machine;
        background = gui.createBlankDrawable(WIDTH, HEIGHT);
        icon = gui.createDrawableItemStack(new ItemStack(machine));
        slot = gui.getSlotDrawable();
        arrow = gui.createDrawable(FURNACE, 79, 34, 24, 16);
        arrowFilled = gui.createDrawable(FURNACE, 176, 14, 24, 16);
    }

    @Override
    public RecipeType<MachineRecipe> getRecipeType() {
        return type;
    }

    @Override
    public Component getTitle() {
        return Component.translatable(machine.asItem().getDescriptionId());
    }

    @Override
    public IDrawable getBackground() {
        return background;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, MachineRecipe recipe, IFocusGroup focuses) {
        var x = 0;
        for (var input : recipe.inputs()) {
            var stacks = new ArrayList<ItemStack>();
            for (var stack : input.ingredient().getItems()) {
                var copy = stack.copy();
                copy.setCount(input.count());
                stacks.add(copy);
            }
            builder.addSlot(RecipeIngredientRole.INPUT, x + 1, 1).addItemStacks(stacks).setBackground(slot, -1, -1);
            x += 18;
        }
        builder.addSlot(RecipeIngredientRole.OUTPUT, OUTPUT_X + 1, 1).addItemStack(recipe.output()).setBackground(slot, -1, -1);
        if (!recipe.extra().isEmpty()) {
            builder.addSlot(RecipeIngredientRole.OUTPUT, EXTRA_X + 1, 1).addItemStack(recipe.extra()).setBackground(slot, -1, -1)
                .addTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("gui.computercraft.unleashed.jei.chance", percent(recipe.chance()))));
        }
    }

    @Override
    public void draw(MachineRecipe recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        arrow.draw(graphics, ARROW_X, 1);
        arrows.computeIfAbsent(recipe.time(), time -> gui.createAnimatedDrawable(arrowFilled, time, IDrawableAnimated.StartDirection.LEFT, false))
            .draw(graphics, ARROW_X, 1);

        var font = Minecraft.getInstance().font;
        var perTick = (recipe.energy() + recipe.time() - 1) / recipe.time();
        var seconds = String.format(Locale.ROOT, recipe.time() % 20 == 0 ? "%.0f" : "%.1f", recipe.time() / 20.0);
        graphics.drawString(font, Component.translatable("gui.computercraft.unleashed.jei.cost", seconds, perTick), 0, 23, TEXT, false);
        if (!recipe.extra().isEmpty()) {
            var chance = Component.translatable("gui.computercraft.unleashed.jei.chance_short", percent(recipe.chance()));
            graphics.drawString(font, chance, EXTRA_X + 18 - font.width(chance), 23, TEXT, false);
        }
    }

    private static String percent(float chance) {
        return Integer.toString(Math.round(chance * 100));
    }
}
