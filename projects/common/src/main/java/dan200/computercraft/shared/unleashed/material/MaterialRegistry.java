// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.material;

import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.shared.platform.PlatformHelper;
import dan200.computercraft.shared.platform.RegistrationHelper;
import dan200.computercraft.shared.platform.RegistryEntry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.List;
import java.util.function.Supplier;

public final class MaterialRegistry {
    private MaterialRegistry() {
    }

    public static final ResourceKey<DamageType> RADIATION_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, id("radiation"));

    public static final List<ResourceKey<PlacedFeature>> ORE_FEATURES = List.of(
        ResourceKey.create(Registries.PLACED_FEATURE, id("ore_tin")),
        ResourceKey.create(Registries.PLACED_FEATURE, id("ore_lead")),
        ResourceKey.create(Registries.PLACED_FEATURE, id("ore_tungsten")),
        ResourceKey.create(Registries.PLACED_FEATURE, id("ore_lithium")),
        ResourceKey.create(Registries.PLACED_FEATURE, id("ore_uranium")),
        ResourceKey.create(Registries.PLACED_FEATURE, id("ore_uranium_buried"))
    );

    private static ResourceLocation id(String path) {
        return new ResourceLocation(ComputerCraftAPI.MOD_ID, path);
    }

    private static BlockBehaviour.Properties stoneOre(float hardness) {
        return BlockBehaviour.Properties.of().mapColor(MapColor.STONE).instrument(NoteBlockInstrument.BASEDRUM)
            .requiresCorrectToolForDrops().strength(hardness, 3.0f);
    }

    private static BlockBehaviour.Properties deepslateOre(float hardness) {
        return BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).instrument(NoteBlockInstrument.BASEDRUM)
            .requiresCorrectToolForDrops().strength(hardness + 1.5f, 3.0f).sound(SoundType.DEEPSLATE);
    }

    private static BlockBehaviour.Properties metal(MapColor colour) {
        return BlockBehaviour.Properties.of().mapColor(colour).instrument(NoteBlockInstrument.IRON_XYLOPHONE)
            .requiresCorrectToolForDrops().strength(5.0f, 6.0f).sound(SoundType.METAL);
    }

    private static BlockBehaviour.Properties raw(MapColor colour) {
        return BlockBehaviour.Properties.of().mapColor(colour).instrument(NoteBlockInstrument.BASEDRUM)
            .requiresCorrectToolForDrops().strength(5.0f, 6.0f);
    }

    public static final class Blocks {
        static final RegistrationHelper<Block> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.BLOCK);

        public static final RegistryEntry<DropExperienceBlock> TIN_ORE = REGISTRY.register("tin_ore", () -> new DropExperienceBlock(stoneOre(3.0f)));
        public static final RegistryEntry<DropExperienceBlock> DEEPSLATE_TIN_ORE = REGISTRY.register("deepslate_tin_ore", () -> new DropExperienceBlock(deepslateOre(3.0f)));
        public static final RegistryEntry<DropExperienceBlock> LEAD_ORE = REGISTRY.register("lead_ore", () -> new DropExperienceBlock(stoneOre(3.0f)));
        public static final RegistryEntry<DropExperienceBlock> DEEPSLATE_LEAD_ORE = REGISTRY.register("deepslate_lead_ore", () -> new DropExperienceBlock(deepslateOre(3.0f)));
        public static final RegistryEntry<DropExperienceBlock> TUNGSTEN_ORE = REGISTRY.register("tungsten_ore", () -> new DropExperienceBlock(stoneOre(3.5f)));
        public static final RegistryEntry<DropExperienceBlock> DEEPSLATE_TUNGSTEN_ORE = REGISTRY.register("deepslate_tungsten_ore", () -> new DropExperienceBlock(deepslateOre(3.5f)));
        public static final RegistryEntry<DropExperienceBlock> LITHIUM_ORE = REGISTRY.register("lithium_ore", () -> new DropExperienceBlock(stoneOre(3.0f)));
        public static final RegistryEntry<DropExperienceBlock> DEEPSLATE_LITHIUM_ORE = REGISTRY.register("deepslate_lithium_ore", () -> new DropExperienceBlock(deepslateOre(3.0f)));
        public static final RegistryEntry<DropExperienceBlock> URANIUM_ORE = REGISTRY.register("uranium_ore", () -> new DropExperienceBlock(stoneOre(3.5f)));
        public static final RegistryEntry<DropExperienceBlock> DEEPSLATE_URANIUM_ORE = REGISTRY.register("deepslate_uranium_ore", () -> new DropExperienceBlock(deepslateOre(3.5f)));

        public static final RegistryEntry<Block> RAW_TIN_BLOCK = REGISTRY.register("raw_tin_block", () -> new Block(raw(MapColor.COLOR_LIGHT_GRAY)));
        public static final RegistryEntry<Block> RAW_LEAD_BLOCK = REGISTRY.register("raw_lead_block", () -> new Block(raw(MapColor.COLOR_GRAY)));
        public static final RegistryEntry<Block> RAW_TUNGSTEN_BLOCK = REGISTRY.register("raw_tungsten_block", () -> new Block(raw(MapColor.COLOR_BROWN)));
        public static final RegistryEntry<Block> RAW_LITHIUM_BLOCK = REGISTRY.register("raw_lithium_block", () -> new Block(raw(MapColor.COLOR_PINK)));
        public static final RegistryEntry<Block> RAW_URANIUM_BLOCK = REGISTRY.register("raw_uranium_block", () -> new Block(raw(MapColor.COLOR_BLACK)));

        public static final RegistryEntry<Block> TIN_BLOCK = REGISTRY.register("tin_block", () -> new Block(metal(MapColor.METAL).strength(4.0f, 6.0f)));
        public static final RegistryEntry<Block> BRONZE_BLOCK = REGISTRY.register("bronze_block", () -> new Block(metal(MapColor.COLOR_ORANGE)));
        public static final RegistryEntry<Block> LEAD_BLOCK = REGISTRY.register("lead_block", () -> new Block(metal(MapColor.COLOR_GRAY)));
        public static final RegistryEntry<Block> TUNGSTEN_BLOCK = REGISTRY.register("tungsten_block", () -> new Block(metal(MapColor.COLOR_LIGHT_GRAY).strength(7.0f, 9.0f)));
        public static final RegistryEntry<Block> LITHIUM_BLOCK = REGISTRY.register("lithium_block", () -> new Block(metal(MapColor.TERRACOTTA_WHITE).strength(3.0f, 4.0f)));
        public static final RegistryEntry<Block> URANIUM_BLOCK = REGISTRY.register("uranium_block", () -> new Block(metal(MapColor.COLOR_LIGHT_GREEN).lightLevel(s -> 3)));
        public static final RegistryEntry<Block> STEEL_BLOCK = REGISTRY.register("steel_block", () -> new Block(metal(MapColor.METAL).strength(6.0f, 8.0f)));
        public static final RegistryEntry<Block> GRAPHITE_BLOCK = REGISTRY.register("graphite_block", () -> new Block(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).instrument(NoteBlockInstrument.BASEDRUM)
                .requiresCorrectToolForDrops().strength(3.0f, 6.0f).sound(SoundType.DEEPSLATE_BRICKS)
        ));

        public static final RegistryEntry<CoriumBlock> CORIUM = REGISTRY.register("corium", () -> new CoriumBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).requiresCorrectToolForDrops().strength(30.0f, 1200.0f)
                .lightLevel(s -> 12).sound(SoundType.BASALT).pushReaction(PushReaction.BLOCK)
                .isValidSpawn((s, l, p, e) -> false).hasPostProcess((s, l, p) -> true).emissiveRendering((s, l, p) -> true)
        ));
    }

    public static final class BlockEntities {
        static final RegistrationHelper<BlockEntityType<?>> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.BLOCK_ENTITY_TYPE);

        public static final RegistryEntry<BlockEntityType<CoriumBlockEntity>> CORIUM = REGISTRY.register("corium",
            () -> PlatformHelper.get().createBlockEntityType(CoriumBlockEntity::new, Blocks.CORIUM.get()));
    }

    public static final class MobEffects {
        static final RegistrationHelper<MobEffect> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.MOB_EFFECT);

        public static final RegistryEntry<RadiationEffect> RADIATION = REGISTRY.register("radiation", RadiationEffect::new);
    }

    public static final class Items {
        static final RegistrationHelper<Item> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.ITEM);

        private static RegistryEntry<BlockItem> ofBlock(RegistryEntry<? extends Block> block) {
            return REGISTRY.register(block.id().getPath(), () -> new BlockItem(block.get(), new Item.Properties()));
        }

        private static RegistryEntry<Item> plain(String name) {
            return REGISTRY.register(name, () -> new Item(new Item.Properties()));
        }

        private static RegistryEntry<Item> radioactive(String name, Rarity rarity, int stack) {
            return REGISTRY.register(name, () -> new MaterialItem(new Item.Properties().rarity(rarity).stacksTo(stack), "item.computercraft.radioactive"));
        }

        public static final RegistryEntry<BlockItem> TIN_ORE = ofBlock(Blocks.TIN_ORE);
        public static final RegistryEntry<BlockItem> DEEPSLATE_TIN_ORE = ofBlock(Blocks.DEEPSLATE_TIN_ORE);
        public static final RegistryEntry<BlockItem> LEAD_ORE = ofBlock(Blocks.LEAD_ORE);
        public static final RegistryEntry<BlockItem> DEEPSLATE_LEAD_ORE = ofBlock(Blocks.DEEPSLATE_LEAD_ORE);
        public static final RegistryEntry<BlockItem> TUNGSTEN_ORE = ofBlock(Blocks.TUNGSTEN_ORE);
        public static final RegistryEntry<BlockItem> DEEPSLATE_TUNGSTEN_ORE = ofBlock(Blocks.DEEPSLATE_TUNGSTEN_ORE);
        public static final RegistryEntry<BlockItem> LITHIUM_ORE = ofBlock(Blocks.LITHIUM_ORE);
        public static final RegistryEntry<BlockItem> DEEPSLATE_LITHIUM_ORE = ofBlock(Blocks.DEEPSLATE_LITHIUM_ORE);
        public static final RegistryEntry<BlockItem> URANIUM_ORE = ofBlock(Blocks.URANIUM_ORE);
        public static final RegistryEntry<BlockItem> DEEPSLATE_URANIUM_ORE = ofBlock(Blocks.DEEPSLATE_URANIUM_ORE);
        public static final RegistryEntry<BlockItem> RAW_TIN_BLOCK = ofBlock(Blocks.RAW_TIN_BLOCK);
        public static final RegistryEntry<BlockItem> RAW_LEAD_BLOCK = ofBlock(Blocks.RAW_LEAD_BLOCK);
        public static final RegistryEntry<BlockItem> RAW_TUNGSTEN_BLOCK = ofBlock(Blocks.RAW_TUNGSTEN_BLOCK);
        public static final RegistryEntry<BlockItem> RAW_LITHIUM_BLOCK = ofBlock(Blocks.RAW_LITHIUM_BLOCK);
        public static final RegistryEntry<BlockItem> RAW_URANIUM_BLOCK = ofBlock(Blocks.RAW_URANIUM_BLOCK);
        public static final RegistryEntry<BlockItem> TIN_BLOCK = ofBlock(Blocks.TIN_BLOCK);
        public static final RegistryEntry<BlockItem> BRONZE_BLOCK = ofBlock(Blocks.BRONZE_BLOCK);
        public static final RegistryEntry<BlockItem> LEAD_BLOCK = ofBlock(Blocks.LEAD_BLOCK);
        public static final RegistryEntry<BlockItem> TUNGSTEN_BLOCK = ofBlock(Blocks.TUNGSTEN_BLOCK);
        public static final RegistryEntry<BlockItem> LITHIUM_BLOCK = ofBlock(Blocks.LITHIUM_BLOCK);
        public static final RegistryEntry<BlockItem> URANIUM_BLOCK = ofBlock(Blocks.URANIUM_BLOCK);
        public static final RegistryEntry<BlockItem> STEEL_BLOCK = ofBlock(Blocks.STEEL_BLOCK);
        public static final RegistryEntry<BlockItem> GRAPHITE_BLOCK = ofBlock(Blocks.GRAPHITE_BLOCK);
        public static final RegistryEntry<BlockItem> CORIUM = ofBlock(Blocks.CORIUM);

        public static final RegistryEntry<Item> RAW_TIN = plain("raw_tin");
        public static final RegistryEntry<Item> RAW_LEAD = plain("raw_lead");
        public static final RegistryEntry<Item> RAW_TUNGSTEN = plain("raw_tungsten");
        public static final RegistryEntry<Item> RAW_LITHIUM = plain("raw_lithium");
        public static final RegistryEntry<Item> RAW_URANIUM = plain("raw_uranium");

        public static final RegistryEntry<Item> TIN_INGOT = plain("tin_ingot");
        public static final RegistryEntry<Item> BRONZE_INGOT = plain("bronze_ingot");
        public static final RegistryEntry<Item> LEAD_INGOT = plain("lead_ingot");
        public static final RegistryEntry<Item> TUNGSTEN_INGOT = plain("tungsten_ingot");
        public static final RegistryEntry<Item> LITHIUM_INGOT = plain("lithium_ingot");
        public static final RegistryEntry<Item> URANIUM_INGOT = plain("uranium_ingot");
        public static final RegistryEntry<Item> STEEL_INGOT = plain("steel_ingot");

        public static final RegistryEntry<Item> TIN_NUGGET = plain("tin_nugget");
        public static final RegistryEntry<Item> BRONZE_NUGGET = plain("bronze_nugget");
        public static final RegistryEntry<Item> LEAD_NUGGET = plain("lead_nugget");
        public static final RegistryEntry<Item> TUNGSTEN_NUGGET = plain("tungsten_nugget");
        public static final RegistryEntry<Item> URANIUM_NUGGET = plain("uranium_nugget");
        public static final RegistryEntry<Item> STEEL_NUGGET = plain("steel_nugget");

        public static final RegistryEntry<Item> IRON_DUST = plain("iron_dust");
        public static final RegistryEntry<Item> GOLD_DUST = plain("gold_dust");
        public static final RegistryEntry<Item> COPPER_DUST = plain("copper_dust");
        public static final RegistryEntry<Item> TIN_DUST = plain("tin_dust");
        public static final RegistryEntry<Item> LEAD_DUST = plain("lead_dust");
        public static final RegistryEntry<Item> TUNGSTEN_DUST = plain("tungsten_dust");
        public static final RegistryEntry<Item> LITHIUM_DUST = plain("lithium_dust");
        public static final RegistryEntry<Item> URANIUM_DUST = plain("uranium_dust");

        public static final RegistryEntry<Item> SILICON = plain("silicon");
        public static final RegistryEntry<Item> SILICON_WAFER = plain("silicon_wafer");
        public static final RegistryEntry<Item> GRAPHITE = plain("graphite");
        public static final RegistryEntry<Item> STEEL_PLATE = plain("steel_plate");
        public static final RegistryEntry<Item> LEAD_PLATE = plain("lead_plate");

        public static final RegistryEntry<Item> COPPER_WIRE = plain("copper_wire");
        public static final RegistryEntry<Item> COPPER_COIL = plain("copper_coil");
        public static final RegistryEntry<Item> TUNGSTEN_FILAMENT = plain("tungsten_filament");
        public static final RegistryEntry<Item> LED = plain("led");
        public static final RegistryEntry<Item> MICROCHIP = plain("microchip");
        public static final RegistryEntry<Item> TURBINE_BLADE = plain("turbine_blade");

        public static final RegistryEntry<Item> BASIC_CASING = REGISTRY.register("basic_casing",
            () -> new MaterialItem(new Item.Properties(), "item.computercraft.basic_casing.tooltip"));
        public static final RegistryEntry<Item> ADVANCED_CASING = REGISTRY.register("advanced_casing",
            () -> new MaterialItem(new Item.Properties(), "item.computercraft.advanced_casing.tooltip"));
        public static final RegistryEntry<Item> REINFORCED_CASING = REGISTRY.register("reinforced_casing",
            () -> new MaterialItem(new Item.Properties().rarity(Rarity.UNCOMMON), "item.computercraft.reinforced_casing.tooltip"));

        public static final RegistryEntry<Item> ENRICHED_URANIUM = radioactive("enriched_uranium", Rarity.UNCOMMON, 64);
        public static final RegistryEntry<FuelRodItem> FUEL_ROD = REGISTRY.register("fuel_rod",
            () -> new FuelRodItem(new Item.Properties().rarity(Rarity.UNCOMMON).stacksTo(16), false));
        public static final RegistryEntry<FuelRodItem> DEPLETED_FUEL_ROD = REGISTRY.register("depleted_fuel_rod",
            () -> new FuelRodItem(new Item.Properties().stacksTo(16), true));
        public static final RegistryEntry<Item> DT_FUEL_CELL = REGISTRY.register("dt_fuel_cell",
            () -> new MaterialItem(new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON), "item.computercraft.dt_fuel_cell.tooltip"));
    }

    public static void register() {
        Blocks.REGISTRY.register();
        BlockEntities.REGISTRY.register();
        MobEffects.REGISTRY.register();
        Items.REGISTRY.register();
    }

    public static List<Supplier<? extends Item>> tabItems() {
        return List.of(
            Items.TIN_ORE, Items.DEEPSLATE_TIN_ORE,
            Items.LEAD_ORE, Items.DEEPSLATE_LEAD_ORE, Items.TUNGSTEN_ORE, Items.DEEPSLATE_TUNGSTEN_ORE,
            Items.LITHIUM_ORE, Items.DEEPSLATE_LITHIUM_ORE, Items.URANIUM_ORE, Items.DEEPSLATE_URANIUM_ORE,
            Items.RAW_TIN, Items.RAW_LEAD, Items.RAW_TUNGSTEN, Items.RAW_LITHIUM, Items.RAW_URANIUM,
            Items.RAW_TIN_BLOCK, Items.RAW_LEAD_BLOCK, Items.RAW_TUNGSTEN_BLOCK, Items.RAW_LITHIUM_BLOCK, Items.RAW_URANIUM_BLOCK,
            Items.TIN_INGOT, Items.BRONZE_INGOT, Items.LEAD_INGOT, Items.TUNGSTEN_INGOT, Items.LITHIUM_INGOT,
            Items.URANIUM_INGOT, Items.STEEL_INGOT,
            Items.TIN_NUGGET, Items.BRONZE_NUGGET, Items.LEAD_NUGGET, Items.TUNGSTEN_NUGGET, Items.URANIUM_NUGGET,
            Items.STEEL_NUGGET,
            Items.TIN_BLOCK, Items.BRONZE_BLOCK, Items.LEAD_BLOCK, Items.TUNGSTEN_BLOCK, Items.LITHIUM_BLOCK,
            Items.URANIUM_BLOCK, Items.STEEL_BLOCK,
            Items.IRON_DUST, Items.GOLD_DUST, Items.COPPER_DUST, Items.TIN_DUST, Items.LEAD_DUST, Items.TUNGSTEN_DUST,
            Items.LITHIUM_DUST, Items.URANIUM_DUST,
            Items.SILICON, Items.SILICON_WAFER, Items.GRAPHITE, Items.GRAPHITE_BLOCK, Items.STEEL_PLATE, Items.LEAD_PLATE,
            Items.COPPER_WIRE, Items.COPPER_COIL, Items.TUNGSTEN_FILAMENT, Items.LED, Items.MICROCHIP, Items.TURBINE_BLADE,
            Items.BASIC_CASING, Items.ADVANCED_CASING, Items.REINFORCED_CASING,
            Items.ENRICHED_URANIUM, Items.FUEL_ROD, Items.DEPLETED_FUEL_ROD, Items.DT_FUEL_CELL, Items.CORIUM
        );
    }
}
