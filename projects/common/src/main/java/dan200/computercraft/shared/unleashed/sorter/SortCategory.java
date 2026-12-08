// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.sorter;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.HorseArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;

import java.util.List;
import java.util.Locale;
import java.util.Set;

public enum SortCategory {
    TOOLS,
    ARMOR,
    MAGIC,
    FOOD,
    FARMING,
    REDSTONE,
    ORES,
    METALS,
    WOOD,
    STONE,
    MOB_DROPS,
    BLOCKS,
    OTHER;

    private static final List<TagKey<Item>> FARMING_TAGS = tags("forge:seeds", "c:seeds", "forge:crops", "c:crops",
        "minecraft:saplings", "minecraft:flowers", "minecraft:villager_plantable_seeds");
    private static final List<TagKey<Item>> ORE_TAGS = tags("forge:ores", "c:ores", "forge:raw_materials", "c:raw_materials", "c:raw_ores");
    private static final List<TagKey<Item>> METAL_TAGS = tags("forge:ingots", "c:ingots", "forge:gems", "c:gems", "forge:nuggets",
        "c:nuggets", "forge:dusts", "c:dusts", "forge:storage_blocks", "c:storage_blocks", "minecraft:coals");
    private static final List<TagKey<Item>> WOOD_TAGS = tags("minecraft:logs", "minecraft:planks", "minecraft:wooden_slabs",
        "minecraft:wooden_stairs", "minecraft:wooden_fences", "minecraft:wooden_doors", "minecraft:wooden_trapdoors", "minecraft:leaves");
    private static final List<TagKey<Item>> STONE_TAGS = tags("minecraft:stone_crafting_materials", "minecraft:stone_tool_materials",
        "minecraft:sand", "minecraft:dirt", "forge:cobblestone", "forge:stone", "forge:sand", "forge:gravel", "forge:netherrack",
        "forge:end_stones", "c:cobblestone", "c:stone");
    private static final List<TagKey<Item>> REDSTONE_TAGS = tags("minecraft:buttons", "minecraft:rails", "forge:dusts/redstone",
        "c:redstone_dusts");
    private static final List<TagKey<Item>> MOB_TAGS = tags("forge:string", "forge:bones", "forge:gunpowder", "forge:leather",
        "forge:feathers", "forge:slimeballs", "forge:ender_pearls", "forge:rods/blaze", "c:string", "c:bones", "c:leather");

    private static final Set<Item> REDSTONE_ITEMS = Set.of(Items.REDSTONE, Items.REPEATER, Items.COMPARATOR, Items.PISTON,
        Items.STICKY_PISTON, Items.OBSERVER, Items.HOPPER, Items.DROPPER, Items.DISPENSER, Items.LEVER, Items.REDSTONE_TORCH,
        Items.REDSTONE_LAMP, Items.DAYLIGHT_DETECTOR, Items.TARGET, Items.TRIPWIRE_HOOK, Items.NOTE_BLOCK, Items.TNT,
        Items.REDSTONE_BLOCK, Items.SCULK_SENSOR, Items.CALIBRATED_SCULK_SENSOR);
    private static final Set<Item> MOB_ITEMS = Set.of(Items.STRING, Items.BONE, Items.GUNPOWDER, Items.ENDER_PEARL, Items.SLIME_BALL,
        Items.BLAZE_ROD, Items.BLAZE_POWDER, Items.LEATHER, Items.FEATHER, Items.PHANTOM_MEMBRANE, Items.GHAST_TEAR,
        Items.MAGMA_CREAM, Items.INK_SAC, Items.GLOW_INK_SAC, Items.PRISMARINE_SHARD, Items.PRISMARINE_CRYSTALS, Items.RABBIT_HIDE,
        Items.SHULKER_SHELL, Items.NAUTILUS_SHELL);
    private static final Set<Item> MAGIC_ITEMS = Set.of(Items.EXPERIENCE_BOTTLE, Items.NETHER_WART, Items.GLASS_BOTTLE,
        Items.BREWING_STAND, Items.ENCHANTING_TABLE, Items.FERMENTED_SPIDER_EYE, Items.GLISTERING_MELON_SLICE, Items.LAPIS_LAZULI);

    private static List<TagKey<Item>> tags(String... names) {
        return java.util.Arrays.stream(names).map(name -> TagKey.create(Registries.ITEM, new ResourceLocation(name))).toList();
    }

    private static boolean any(ItemStack stack, List<TagKey<Item>> tags) {
        for (var tag : tags) {
            if (stack.is(tag)) return true;
        }
        return false;
    }

    public static SortCategory of(ItemStack stack) {
        var item = stack.getItem();
        if (item instanceof TieredItem || item instanceof ProjectileWeaponItem || item instanceof ShearsItem || item instanceof FishingRodItem
            || item instanceof FlintAndSteelItem || item instanceof TridentItem || item instanceof ShieldItem || stack.is(ItemTags.ARROWS)) {
            return TOOLS;
        }
        if (item instanceof ArmorItem || item instanceof ElytraItem || item instanceof HorseArmorItem) return ARMOR;
        if (item instanceof PotionItem || item instanceof EnchantedBookItem || MAGIC_ITEMS.contains(item)) return MAGIC;
        if (item.isEdible()) return FOOD;
        if (any(stack, FARMING_TAGS) || item == Items.BONE_MEAL || item == Items.WHEAT || item == Items.SUGAR_CANE) return FARMING;
        if (REDSTONE_ITEMS.contains(item) || any(stack, REDSTONE_TAGS)) return REDSTONE;
        if (any(stack, ORE_TAGS)) return ORES;
        if (any(stack, METAL_TAGS)) return METALS;
        if (any(stack, WOOD_TAGS)) return WOOD;
        if (any(stack, STONE_TAGS)) return STONE;
        if (MOB_ITEMS.contains(item) || any(stack, MOB_TAGS)) return MOB_DROPS;
        return item instanceof BlockItem ? BLOCKS : OTHER;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String translationKey() {
        return "gui.computercraft.unleashed.sorter.category." + id();
    }
}
