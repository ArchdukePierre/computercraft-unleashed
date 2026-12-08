// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.factory;

import dan200.computercraft.shared.unleashed.PowerBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.List;

public class ElectricFurnaceBlockEntity extends FactoryBlockEntity {
    public static final int USE = 32;

    public ElectricFurnaceBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, 1, 1, PowerBlocks.LIT, 20_000);
    }

    @Override
    protected String machineType() {
        return "electric_furnace";
    }

    @Override
    protected int baseUse() {
        return USE;
    }

    @Override
    protected @Nullable Job findJob(ServerLevel level) {
        var input = getItem(0);
        if (input.isEmpty()) return null;
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, new SimpleContainer(input.copyWithCount(1)), level).orElse(null);
        if (recipe == null) return null;
        var output = recipe.getResultItem(level.registryAccess());
        if (output.isEmpty()) return null;
        var time = Math.max(10, recipe.getCookingTime() / 2);
        return new Job(List.of(new MachineRecipe.Input(Ingredient.of(input.getItem()), 1)), output.copy(), ItemStack.EMPTY, 0, USE, time);
    }
}
