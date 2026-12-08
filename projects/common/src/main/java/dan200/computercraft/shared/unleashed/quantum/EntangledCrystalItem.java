// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.quantum;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public class EntangledCrystalItem extends Item {
    private static final String PAIR = "Pair";

    public EntangledCrystalItem(Properties properties) {
        super(properties);
    }

    public static @Nullable UUID getPair(ItemStack stack) {
        var tag = stack.getTag();
        return tag != null && tag.hasUUID(PAIR) ? tag.getUUID(PAIR) : null;
    }

    public static void setPair(ItemStack stack, UUID pair) {
        stack.getOrCreateTag().putUUID(PAIR, pair);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        var pair = getPair(stack);
        if (pair == null) {
            tooltip.add(Component.translatable("item.computercraft.entangled_crystal.unpaired").withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("item.computercraft.entangled_crystal.pair", pair.toString().substring(0, 8)).withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return getPair(stack) != null;
    }
}
