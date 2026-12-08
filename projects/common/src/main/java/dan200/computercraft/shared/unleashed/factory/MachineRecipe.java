// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.factory;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import dan200.computercraft.shared.unleashed.PowerRegistry;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

public record MachineRecipe(
    ResourceLocation id, String machine, List<Input> inputs, ItemStack output, ItemStack extra, float chance, int energy, int time
) implements Recipe<Container> {
    public record Input(Ingredient ingredient, int count) {
    }

    public boolean matches(Container container, int slots) {
        var used = new boolean[slots];
        for (var input : inputs) {
            var found = false;
            for (var slot = 0; slot < slots; slot++) {
                if (used[slot]) continue;
                var stack = container.getItem(slot);
                if (!stack.isEmpty() && input.ingredient().test(stack) && stack.getCount() >= input.count()) {
                    used[slot] = true;
                    found = true;
                    break;
                }
            }
            if (!found) return false;
        }
        return true;
    }

    @Override
    public boolean matches(Container container, Level level) {
        return matches(container, container.getContainerSize());
    }

    @Override
    public ItemStack assemble(Container container, RegistryAccess registries) {
        return output.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(RegistryAccess registries) {
        return output;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        var out = NonNullList.<Ingredient>create();
        for (var input : inputs) out.add(input.ingredient());
        return out;
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return PowerRegistry.RecipeSerializers.MACHINE.get();
    }

    @Override
    public RecipeType<?> getType() {
        return PowerRegistry.RecipeTypes.MACHINE.get();
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    public static final class Serializer implements RecipeSerializer<MachineRecipe> {
        @Override
        public MachineRecipe fromJson(ResourceLocation id, JsonObject json) {
            var machine = GsonHelper.getAsString(json, "machine");
            var inputs = new ArrayList<Input>();
            for (var element : GsonHelper.getAsJsonArray(json, "inputs")) {
                var object = element.getAsJsonObject();
                var count = GsonHelper.getAsInt(object, "count", 1);
                var copy = object.deepCopy();
                copy.remove("count");
                inputs.add(new Input(Ingredient.fromJson(copy), count));
            }
            if (inputs.isEmpty()) throw new JsonParseException("A machine recipe needs at least one input");
            var output = ShapedRecipe.itemStackFromJson(GsonHelper.getAsJsonObject(json, "output"));
            var extra = ItemStack.EMPTY;
            var chance = 0f;
            if (json.has("extra")) {
                var extraJson = GsonHelper.getAsJsonObject(json, "extra");
                chance = GsonHelper.getAsFloat(extraJson, "chance", 1f);
                var copy = extraJson.deepCopy();
                copy.remove("chance");
                extra = ShapedRecipe.itemStackFromJson(copy);
            }
            var energy = GsonHelper.getAsInt(json, "energy");
            var time = Math.max(1, GsonHelper.getAsInt(json, "time"));
            return new MachineRecipe(id, machine, List.copyOf(inputs), output, extra, chance, energy, time);
        }

        @Override
        public MachineRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
            var machine = buffer.readUtf();
            var count = buffer.readVarInt();
            var inputs = new ArrayList<Input>(count);
            for (var i = 0; i < count; i++) inputs.add(new Input(Ingredient.fromNetwork(buffer), buffer.readVarInt()));
            var output = buffer.readItem();
            var extra = buffer.readItem();
            var chance = buffer.readFloat();
            var energy = buffer.readVarInt();
            var time = buffer.readVarInt();
            return new MachineRecipe(id, machine, List.copyOf(inputs), output, extra, chance, energy, time);
        }

        @Override
        public void toNetwork(FriendlyByteBuf buffer, MachineRecipe recipe) {
            buffer.writeUtf(recipe.machine());
            buffer.writeVarInt(recipe.inputs().size());
            for (var input : recipe.inputs()) {
                input.ingredient().toNetwork(buffer);
                buffer.writeVarInt(input.count());
            }
            buffer.writeItem(recipe.output());
            buffer.writeItem(recipe.extra());
            buffer.writeFloat(recipe.chance());
            buffer.writeVarInt(recipe.energy());
            buffer.writeVarInt(recipe.time());
        }
    }
}
