// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.integration.jei;

import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.shared.unleashed.PowerRegistry;
import dan200.computercraft.shared.unleashed.UnleashedRegistry;
import dan200.computercraft.shared.unleashed.factory.MachineRecipe;
import dan200.computercraft.shared.unleashed.material.MaterialRegistry;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

public final class UnleashedJei {
    private record Page(String machine, RecipeType<MachineRecipe> type, Supplier<? extends Item> item) {
    }

    private static final List<Page> PAGES = List.of(
        page("crusher", PowerRegistry.Items.CRUSHER),
        page("arc_furnace", PowerRegistry.Items.ARC_FURNACE),
        page("centrifuge", PowerRegistry.Items.CENTRIFUGE)
    );

    private static @Nullable IJeiRuntime runtime;

    private UnleashedJei() {
    }

    private static Page page(String machine, Supplier<? extends Item> item) {
        return new Page(machine, RecipeType.create(ComputerCraftAPI.MOD_ID, machine, MachineRecipe.class), item);
    }

    static void registerCategories(IRecipeCategoryRegistration registration) {
        var gui = registration.getJeiHelpers().getGuiHelper();
        for (var page : PAGES) registration.addRecipeCategories(new MachineRecipeCategory(gui, page.type(), page.item().get()));
    }

    static void registerRecipes(IRecipeRegistration registration) {
        var level = Minecraft.getInstance().level;
        if (level != null) {
            var all = level.getRecipeManager().getAllRecipesFor(PowerRegistry.RecipeTypes.MACHINE.get());
            for (var page : PAGES) {
                registration.addRecipes(page.type(), all.stream()
                    .filter(recipe -> recipe.machine().equals(page.machine()))
                    .sorted(Comparator.comparing(recipe -> recipe.getId().toString()))
                    .toList());
            }
        }

        info(registration, "electric_furnace", PowerRegistry.Items.ELECTRIC_FURNACE.get());
        info(registration, "wind_turbine", PowerRegistry.Items.WIND_TURBINE.get());
        info(registration, "wind_turbine_tower", PowerRegistry.Items.WIND_TURBINE_TOWER.get());
        info(registration, "tin", MaterialRegistry.Items.TIN_ORE.get(), MaterialRegistry.Items.DEEPSLATE_TIN_ORE.get(), MaterialRegistry.Items.RAW_TIN.get());
        info(registration, "lead", MaterialRegistry.Items.LEAD_ORE.get(), MaterialRegistry.Items.DEEPSLATE_LEAD_ORE.get(), MaterialRegistry.Items.RAW_LEAD.get());
        info(registration, "tungsten", MaterialRegistry.Items.TUNGSTEN_ORE.get(), MaterialRegistry.Items.DEEPSLATE_TUNGSTEN_ORE.get(), MaterialRegistry.Items.RAW_TUNGSTEN.get());
        info(registration, "lithium", MaterialRegistry.Items.LITHIUM_ORE.get(), MaterialRegistry.Items.DEEPSLATE_LITHIUM_ORE.get(), MaterialRegistry.Items.RAW_LITHIUM.get());
        info(registration, "uranium", MaterialRegistry.Items.URANIUM_ORE.get(), MaterialRegistry.Items.DEEPSLATE_URANIUM_ORE.get(), MaterialRegistry.Items.RAW_URANIUM.get());
        info(registration, "vault_core", UnleashedRegistry.Items.VAULT_CORE.get());
        info(registration, "vault_link", UnleashedRegistry.Items.VAULT_LINK.get());
        info(registration, "quantum_teleporter", UnleashedRegistry.Items.QUANTUM_TELEPORTER.get());
        info(registration, "quantum_item_teleporter", UnleashedRegistry.Items.QUANTUM_ITEM_TELEPORTER.get());
        info(registration, "auto_sorter", UnleashedRegistry.Items.AUTO_SORTER.get());
    }

    private static void info(IRecipeRegistration registration, String key, Item... items) {
        var stacks = new ArrayList<ItemStack>(items.length);
        for (var item : items) stacks.add(new ItemStack(item));
        registration.addItemStackInfo(stacks, Component.translatable("jei.computercraft.info." + key));
    }

    static void registerCatalysts(IRecipeCatalystRegistration registration) {
        for (var page : PAGES) registration.addRecipeCatalyst(new ItemStack(page.item().get()), page.type());
        registration.addRecipeCatalyst(new ItemStack(PowerRegistry.Items.ELECTRIC_FURNACE.get()), RecipeTypes.SMELTING);
    }

    static void setRuntime(@Nullable IJeiRuntime current) {
        runtime = current;
    }

    public static boolean show(String machine) {
        var current = runtime;
        if (current == null) return false;
        for (var page : PAGES) {
            if (page.machine().equals(machine)) {
                current.getRecipesGui().showTypes(List.of(page.type()));
                return true;
            }
        }
        return false;
    }
}
