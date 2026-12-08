// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.quantum;

import dan200.computercraft.shared.unleashed.UnleashedRegistry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

import java.util.UUID;

public final class EntangledPairRecipe extends CustomRecipe {
    public EntangledPairRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    public boolean matches(CraftingContainer container, Level level) {
        int amethyst = 0, pearls = 0, matter = 0;
        for (var i = 0; i < container.getContainerSize(); i++) {
            var stack = container.getItem(i);
            if (stack.isEmpty()) continue;
            if (stack.is(Items.AMETHYST_SHARD)) {
                amethyst++;
            } else if (stack.is(Items.ENDER_PEARL)) {
                pearls++;
            } else if (stack.is(UnleashedRegistry.Items.EXOTIC_MATTER.get())) {
                matter++;
            } else {
                return false;
            }
        }
        return amethyst == 2 && pearls == 1 && matter == 1;
    }

    @Override
    public ItemStack assemble(CraftingContainer container, RegistryAccess registryAccess) {
        var result = new ItemStack(UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get(), 2);
        EntangledCrystalItem.setPair(result, UUID.randomUUID());
        return result;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 4;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return UnleashedRegistry.RecipeSerializers.ENTANGLED_PAIR.get();
    }
}
