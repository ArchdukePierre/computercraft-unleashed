// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.ar;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public class ArLensItem extends ArmorItem {
    private static final String TAG_CONTROLLER = "Controller";

    public ArLensItem(Properties properties) {
        super(Material.INSTANCE, Type.HELMET, properties);
    }

    public static @Nullable UUID getController(ItemStack stack) {
        var tag = stack.getTag();
        return tag != null && tag.hasUUID(TAG_CONTROLLER) ? tag.getUUID(TAG_CONTROLLER) : null;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var level = context.getLevel();
        if (!(level.getBlockEntity(context.getClickedPos()) instanceof ArControllerBlockEntity controller)) return InteractionResult.PASS;
        if (!level.isClientSide) {
            context.getItemInHand().getOrCreateTag().putUUID(TAG_CONTROLLER, controller.getId());
            var player = context.getPlayer();
            if (player != null) player.displayClientMessage(Component.translatable("item.computercraft.ar_lens.linked"), true);
            if (player instanceof ServerPlayer serverPlayer) ArControllerBlockEntity.linked(serverPlayer);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        var controller = getController(stack);
        if (controller == null) {
            tooltip.add(Component.translatable("item.computercraft.ar_lens.unlinked").withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("item.computercraft.ar_lens.link", controller.toString().substring(0, 8)).withStyle(ChatFormatting.GRAY));
        }
    }

    private static final class Material implements ArmorMaterial {
        static final Material INSTANCE = new Material();

        @Override
        public int getDurabilityForType(Type type) {
            return 0;
        }

        @Override
        public int getDefenseForType(Type type) {
            return 1;
        }

        @Override
        public int getEnchantmentValue() {
            return 0;
        }

        @Override
        public SoundEvent getEquipSound() {
            return SoundEvents.ARMOR_EQUIP_IRON;
        }

        @Override
        public Ingredient getRepairIngredient() {
            return Ingredient.EMPTY;
        }

        @Override
        public String getName() {
            return "computercraft_ar_lens";
        }

        @Override
        public float getToughness() {
            return 0;
        }

        @Override
        public float getKnockbackResistance() {
            return 0;
        }
    }
}
