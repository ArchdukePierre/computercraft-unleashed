// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.material;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;

public final class FuelRodItem extends Item {
    public static final String BURNUP = "Burnup";
    public static final String DECAY = "Decay";

    private final boolean depleted;

    public FuelRodItem(Properties properties, boolean depleted) {
        super(properties);
        this.depleted = depleted;
    }

    public static double burnup(ItemStack stack) {
        var tag = stack.getTag();
        return tag == null ? 0 : Math.max(0, Math.min(1, tag.getDouble(BURNUP)));
    }

    public static double decay(ItemStack stack) {
        var tag = stack.getTag();
        return tag == null || !tag.contains(DECAY) ? 1 : Math.max(0, Math.min(1, tag.getDouble(DECAY)));
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return depleted ? decay(stack) < 1 : burnup(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        var left = depleted ? decay(stack) : 1 - burnup(stack);
        return (int) Math.round(13 * left);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return depleted ? 0xD9A13B : 0x7ED957;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        if (depleted) {
            tooltip.add(Component.translatable("item.computercraft.depleted_fuel_rod.tooltip").withStyle(ChatFormatting.GRAY));
            var decay = decay(stack);
            if (decay < 1) {
                tooltip.add(Component.translatable("item.computercraft.depleted_fuel_rod.decay", percent(decay)).withStyle(ChatFormatting.DARK_GRAY));
            }
        } else {
            tooltip.add(Component.translatable("item.computercraft.radioactive").withStyle(ChatFormatting.GRAY));
            var burnup = burnup(stack);
            if (burnup > 0) {
                tooltip.add(Component.translatable("item.computercraft.fuel_rod.burnup", percent(burnup)).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
    }

    private static String percent(double value) {
        return String.format(Locale.ROOT, "%.0f%%", value * 100);
    }
}
