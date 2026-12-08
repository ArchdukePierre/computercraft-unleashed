// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.vault;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public class VaultLinkItem extends Item {
    private static final String TAG = "VaultCore";

    public VaultLinkItem(Properties properties) {
        super(properties);
    }

    public record Link(ResourceKey<Level> dimension, BlockPos pos, UUID id) {
    }

    public static void setLink(ItemStack stack, VaultCoreBlockEntity core) {
        var level = core.getLevel();
        if (level == null) return;
        var tag = new CompoundTag();
        tag.putString("Dimension", level.dimension().location().toString());
        tag.putLong("Pos", core.getBlockPos().asLong());
        tag.putUUID("Id", core.id());
        stack.getOrCreateTag().put(TAG, tag);
    }

    public static @Nullable Link getLink(ItemStack stack) {
        var root = stack.getTag();
        if (root == null || !root.contains(TAG)) return null;
        var tag = root.getCompound(TAG);
        var dimension = ResourceLocation.tryParse(tag.getString("Dimension"));
        if (dimension == null || !tag.hasUUID("Id")) return null;
        return new Link(ResourceKey.create(Registries.DIMENSION, dimension), BlockPos.of(tag.getLong("Pos")), tag.getUUID("Id"));
    }

    public static @Nullable VaultCoreBlockEntity find(MinecraftServer server, Link link) {
        var level = server.getLevel(link.dimension());
        if (level == null || !level.isLoaded(link.pos())) return null;
        return level.getBlockEntity(link.pos()) instanceof VaultCoreBlockEntity core && core.id().equals(link.id()) ? core : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        var link = getLink(stack);
        if (link == null) {
            tooltip.add(Component.translatable("item.computercraft.vault_link.unlinked").withStyle(ChatFormatting.GRAY));
        } else {
            var pos = link.pos();
            tooltip.add(Component.translatable("item.computercraft.vault_link.linked", pos.getX(), pos.getY(), pos.getZ(), link.dimension().location().toString())
                .withStyle(ChatFormatting.GRAY));
        }
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return getLink(stack) != null;
    }
}
