// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed;

import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.ModRegistry;
import dan200.computercraft.shared.platform.PlatformHelper;
import dan200.computercraft.shared.platform.RegistrationHelper;
import dan200.computercraft.shared.platform.RegistryEntry;
import dan200.computercraft.shared.unleashed.ar.ArControllerBlock;
import dan200.computercraft.shared.unleashed.ar.ArControllerBlockEntity;
import dan200.computercraft.shared.unleashed.ar.ArLensItem;
import dan200.computercraft.shared.unleashed.fusion.FieldCoilBlock;
import dan200.computercraft.shared.unleashed.fusion.FusionCoreBlock;
import dan200.computercraft.shared.unleashed.fusion.FusionCoreBlockEntity;
import dan200.computercraft.shared.unleashed.material.MaterialRegistry;
import dan200.computercraft.shared.unleashed.physics.BeamPipeBlock;
import dan200.computercraft.shared.unleashed.physics.FieldGeneratorBlock;
import dan200.computercraft.shared.unleashed.physics.FieldGeneratorBlockEntity;
import dan200.computercraft.shared.unleashed.physics.ParticleColliderBlock;
import dan200.computercraft.shared.unleashed.physics.ParticleColliderBlockEntity;
import dan200.computercraft.shared.unleashed.quantum.EntangledCrystalItem;
import dan200.computercraft.shared.unleashed.quantum.EntangledPairRecipe;
import dan200.computercraft.shared.unleashed.quantum.QuantumItemTeleporterBlock;
import dan200.computercraft.shared.unleashed.quantum.QuantumItemTeleporterBlockEntity;
import dan200.computercraft.shared.unleashed.quantum.QuantumLinkBlock;
import dan200.computercraft.shared.unleashed.quantum.QuantumLinkBlockEntity;
import dan200.computercraft.shared.unleashed.quantum.QuantumProcessorBlock;
import dan200.computercraft.shared.unleashed.quantum.QuantumProcessorBlockEntity;
import dan200.computercraft.shared.unleashed.quantum.QuantumTeleporterBlock;
import dan200.computercraft.shared.unleashed.quantum.QuantumTeleporterBlockEntity;
import dan200.computercraft.shared.unleashed.solar.PhotovoltaicPanelBlockEntity;
import dan200.computercraft.shared.unleashed.sorter.AutoSorterBlock;
import dan200.computercraft.shared.unleashed.sorter.AutoSorterBlockEntity;
import dan200.computercraft.shared.unleashed.storage.CapacitorBankBlock;
import dan200.computercraft.shared.unleashed.storage.CapacitorBankBlockEntity;
import dan200.computercraft.shared.unleashed.vault.VaultCoreBlock;
import dan200.computercraft.shared.unleashed.vault.VaultCoreBlockEntity;
import dan200.computercraft.shared.unleashed.vault.VaultLinkItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Supplier;

public final class UnleashedRegistry {
    private UnleashedRegistry() {
    }

    private static BlockBehaviour.Properties machine(MapColor colour) {
        return BlockBehaviour.Properties.of().mapColor(colour).strength(3.5f, 6f).sound(SoundType.METAL).requiresCorrectToolForDrops();
    }

    public static final class Blocks {
        static final RegistrationHelper<Block> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.BLOCK);

        public static final RegistryEntry<MachineBlock<PhotovoltaicPanelBlockEntity>> PHOTOVOLTAIC_PANEL = REGISTRY.register("photovoltaic_panel",
            () -> new MachineBlock<>(machine(MapColor.COLOR_BLUE).noOcclusion(), BlockEntities.PHOTOVOLTAIC_PANEL, Block.box(0, 0, 0, 16, 6, 16)));
        public static final RegistryEntry<CapacitorBankBlock> CAPACITOR_BANK = REGISTRY.register("capacitor_bank",
            () -> new CapacitorBankBlock(machine(MapColor.METAL), BlockEntities.CAPACITOR_BANK));
        public static final RegistryEntry<FusionCoreBlock> FUSION_CORE = REGISTRY.register("fusion_core",
            () -> new FusionCoreBlock(machine(MapColor.METAL).lightLevel(s -> s.getValue(FusionCoreBlock.PLASMA) * 5), BlockEntities.FUSION_CORE));
        public static final RegistryEntry<FieldCoilBlock> FIELD_COIL = REGISTRY.register("field_coil",
            () -> new FieldCoilBlock(machine(MapColor.COLOR_ORANGE).lightLevel(s -> s.getValue(FieldCoilBlock.POWERED) ? 4 : 0)));
        public static final RegistryEntry<QuantumProcessorBlock> QUANTUM_PROCESSOR = REGISTRY.register("quantum_processor",
            () -> new QuantumProcessorBlock(machine(MapColor.GOLD).noOcclusion().lightLevel(s -> s.getValue(QuantumProcessorBlock.ON) ? 6 : 0), BlockEntities.QUANTUM_PROCESSOR));
        public static final RegistryEntry<QuantumLinkBlock> QUANTUM_LINK = REGISTRY.register("quantum_link",
            () -> new QuantumLinkBlock(machine(MapColor.COLOR_PURPLE).noOcclusion().lightLevel(s -> s.getValue(QuantumLinkBlock.LINKED) ? 9 : 0), BlockEntities.QUANTUM_LINK));
        public static final RegistryEntry<ParticleColliderBlock> PARTICLE_COLLIDER = REGISTRY.register("particle_collider",
            () -> new ParticleColliderBlock(machine(MapColor.METAL).lightLevel(s -> s.getValue(ParticleColliderBlock.ACTIVE) ? 10 : 0), BlockEntities.PARTICLE_COLLIDER));
        public static final RegistryEntry<BeamPipeBlock> BEAM_PIPE = REGISTRY.register("beam_pipe",
            () -> new BeamPipeBlock(machine(MapColor.METAL).strength(2f, 6f).noOcclusion().lightLevel(s -> s.getValue(BeamPipeBlock.ACTIVE) ? 6 : 0)));
        public static final RegistryEntry<FieldGeneratorBlock> FIELD_GENERATOR = REGISTRY.register("field_generator",
            () -> new FieldGeneratorBlock(machine(MapColor.COLOR_CYAN).noOcclusion().lightLevel(s -> s.getValue(FieldGeneratorBlock.ACTIVE) ? 12 : 0), BlockEntities.FIELD_GENERATOR));
        public static final RegistryEntry<ArControllerBlock> AR_CONTROLLER = REGISTRY.register("ar_controller",
            () -> new ArControllerBlock(machine(MapColor.STONE).lightLevel(s -> s.getValue(ArControllerBlock.ON) ? 5 : 0), BlockEntities.AR_CONTROLLER));
        public static final RegistryEntry<VaultCoreBlock> VAULT_CORE = REGISTRY.register("vault_core",
            () -> new VaultCoreBlock(machine(MapColor.COLOR_CYAN).lightLevel(s -> s.getValue(VaultCoreBlock.ON) ? 4 : 0), BlockEntities.VAULT_CORE));
        public static final RegistryEntry<QuantumTeleporterBlock> QUANTUM_TELEPORTER = REGISTRY.register("quantum_teleporter",
            () -> new QuantumTeleporterBlock(machine(MapColor.COLOR_PURPLE).lightLevel(s -> s.getValue(QuantumTeleporterBlock.LINKED) ? 7 : 0), BlockEntities.QUANTUM_TELEPORTER));
        public static final RegistryEntry<QuantumItemTeleporterBlock> QUANTUM_ITEM_TELEPORTER = REGISTRY.register("quantum_item_teleporter",
            () -> new QuantumItemTeleporterBlock(machine(MapColor.COLOR_PURPLE).lightLevel(s -> s.getValue(QuantumItemTeleporterBlock.LINKED) ? 5 : 0), BlockEntities.QUANTUM_ITEM_TELEPORTER));
        public static final RegistryEntry<AutoSorterBlock> AUTO_SORTER = REGISTRY.register("auto_sorter",
            () -> new AutoSorterBlock(machine(MapColor.METAL).lightLevel(s -> s.getValue(AutoSorterBlock.ACTIVE) ? 4 : 0), BlockEntities.AUTO_SORTER));
    }

    public static final class BlockEntities {
        static final RegistrationHelper<BlockEntityType<?>> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.BLOCK_ENTITY_TYPE);

        private static <T extends BlockEntity> RegistryEntry<BlockEntityType<T>> ofBlock(RegistryEntry<? extends Block> block, BiFunction<BlockPos, BlockState, T> factory) {
            return REGISTRY.register(block.id().getPath(), () -> PlatformHelper.get().createBlockEntityType(factory, block.get()));
        }

        public static final RegistryEntry<BlockEntityType<PhotovoltaicPanelBlockEntity>> PHOTOVOLTAIC_PANEL =
            ofBlock(Blocks.PHOTOVOLTAIC_PANEL, (p, s) -> new PhotovoltaicPanelBlockEntity(BlockEntities.PHOTOVOLTAIC_PANEL.get(), p, s));
        public static final RegistryEntry<BlockEntityType<CapacitorBankBlockEntity>> CAPACITOR_BANK =
            ofBlock(Blocks.CAPACITOR_BANK, (p, s) -> new CapacitorBankBlockEntity(BlockEntities.CAPACITOR_BANK.get(), p, s));
        public static final RegistryEntry<BlockEntityType<FusionCoreBlockEntity>> FUSION_CORE =
            ofBlock(Blocks.FUSION_CORE, (p, s) -> new FusionCoreBlockEntity(BlockEntities.FUSION_CORE.get(), p, s));
        public static final RegistryEntry<BlockEntityType<QuantumProcessorBlockEntity>> QUANTUM_PROCESSOR =
            ofBlock(Blocks.QUANTUM_PROCESSOR, (p, s) -> new QuantumProcessorBlockEntity(BlockEntities.QUANTUM_PROCESSOR.get(), p, s));
        public static final RegistryEntry<BlockEntityType<QuantumLinkBlockEntity>> QUANTUM_LINK =
            ofBlock(Blocks.QUANTUM_LINK, (p, s) -> new QuantumLinkBlockEntity(BlockEntities.QUANTUM_LINK.get(), p, s));
        public static final RegistryEntry<BlockEntityType<ParticleColliderBlockEntity>> PARTICLE_COLLIDER =
            ofBlock(Blocks.PARTICLE_COLLIDER, (p, s) -> new ParticleColliderBlockEntity(BlockEntities.PARTICLE_COLLIDER.get(), p, s));
        public static final RegistryEntry<BlockEntityType<FieldGeneratorBlockEntity>> FIELD_GENERATOR =
            ofBlock(Blocks.FIELD_GENERATOR, (p, s) -> new FieldGeneratorBlockEntity(BlockEntities.FIELD_GENERATOR.get(), p, s));
        public static final RegistryEntry<BlockEntityType<ArControllerBlockEntity>> AR_CONTROLLER =
            ofBlock(Blocks.AR_CONTROLLER, (p, s) -> new ArControllerBlockEntity(BlockEntities.AR_CONTROLLER.get(), p, s));
        public static final RegistryEntry<BlockEntityType<VaultCoreBlockEntity>> VAULT_CORE =
            ofBlock(Blocks.VAULT_CORE, (p, s) -> new VaultCoreBlockEntity(BlockEntities.VAULT_CORE.get(), p, s));
        public static final RegistryEntry<BlockEntityType<QuantumTeleporterBlockEntity>> QUANTUM_TELEPORTER =
            ofBlock(Blocks.QUANTUM_TELEPORTER, (p, s) -> new QuantumTeleporterBlockEntity(BlockEntities.QUANTUM_TELEPORTER.get(), p, s));
        public static final RegistryEntry<BlockEntityType<QuantumItemTeleporterBlockEntity>> QUANTUM_ITEM_TELEPORTER =
            ofBlock(Blocks.QUANTUM_ITEM_TELEPORTER, (p, s) -> new QuantumItemTeleporterBlockEntity(BlockEntities.QUANTUM_ITEM_TELEPORTER.get(), p, s));
        public static final RegistryEntry<BlockEntityType<AutoSorterBlockEntity>> AUTO_SORTER =
            ofBlock(Blocks.AUTO_SORTER, (p, s) -> new AutoSorterBlockEntity(BlockEntities.AUTO_SORTER.get(), p, s));
    }

    public static final class Items {
        static final RegistrationHelper<Item> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.ITEM);

        private static Item.Properties properties() {
            return new Item.Properties();
        }

        private static <B extends Block> RegistryEntry<BlockItem> ofBlock(RegistryEntry<B> block) {
            return REGISTRY.register(block.id().getPath(), () -> new BlockItem(block.get(), properties()));
        }

        private static <B extends Block> RegistryEntry<BlockItem> ofBlock(RegistryEntry<B> block, Rarity rarity) {
            return REGISTRY.register(block.id().getPath(), () -> new BlockItem(block.get(), properties().rarity(rarity)));
        }

        public static final RegistryEntry<BlockItem> PHOTOVOLTAIC_PANEL = ofBlock(Blocks.PHOTOVOLTAIC_PANEL);
        public static final RegistryEntry<BlockItem> CAPACITOR_BANK = ofBlock(Blocks.CAPACITOR_BANK);
        public static final RegistryEntry<BlockItem> FUSION_CORE = ofBlock(Blocks.FUSION_CORE);
        public static final RegistryEntry<BlockItem> FIELD_COIL = ofBlock(Blocks.FIELD_COIL);
        public static final RegistryEntry<BlockItem> QUANTUM_PROCESSOR = ofBlock(Blocks.QUANTUM_PROCESSOR);
        public static final RegistryEntry<BlockItem> QUANTUM_LINK = ofBlock(Blocks.QUANTUM_LINK);
        public static final RegistryEntry<BlockItem> PARTICLE_COLLIDER = ofBlock(Blocks.PARTICLE_COLLIDER);
        public static final RegistryEntry<BlockItem> BEAM_PIPE = ofBlock(Blocks.BEAM_PIPE);
        public static final RegistryEntry<BlockItem> FIELD_GENERATOR = ofBlock(Blocks.FIELD_GENERATOR);
        public static final RegistryEntry<BlockItem> AR_CONTROLLER = ofBlock(Blocks.AR_CONTROLLER);
        public static final RegistryEntry<BlockItem> VAULT_CORE = ofBlock(Blocks.VAULT_CORE);
        public static final RegistryEntry<BlockItem> QUANTUM_TELEPORTER = ofBlock(Blocks.QUANTUM_TELEPORTER, Rarity.EPIC);
        public static final RegistryEntry<BlockItem> QUANTUM_ITEM_TELEPORTER = ofBlock(Blocks.QUANTUM_ITEM_TELEPORTER, Rarity.RARE);
        public static final RegistryEntry<BlockItem> AUTO_SORTER = ofBlock(Blocks.AUTO_SORTER);

        public static final RegistryEntry<Item> DEUTERIUM_CELL = REGISTRY.register("deuterium_cell",
            () -> new Item(properties().stacksTo(16)));
        public static final RegistryEntry<EntangledCrystalItem> ENTANGLED_CRYSTAL = REGISTRY.register("entangled_crystal",
            () -> new EntangledCrystalItem(properties().stacksTo(2).rarity(Rarity.RARE)));
        public static final RegistryEntry<Item> EXOTIC_MATTER = REGISTRY.register("exotic_matter",
            () -> new ExoticMatterItem(properties().rarity(Rarity.EPIC)));
        public static final RegistryEntry<ArLensItem> AR_LENS = REGISTRY.register("ar_lens",
            () -> new ArLensItem(properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
        public static final RegistryEntry<VaultLinkItem> VAULT_LINK = REGISTRY.register("vault_link",
            () -> new VaultLinkItem(properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    }

    public static final class RecipeSerializers {
        static final RegistrationHelper<RecipeSerializer<?>> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.RECIPE_SERIALIZER);

        public static final RegistryEntry<SimpleCraftingRecipeSerializer<EntangledPairRecipe>> ENTANGLED_PAIR =
            REGISTRY.register("entangled_pair", () -> new SimpleCraftingRecipeSerializer<>(EntangledPairRecipe::new));
    }

    private static final class ExoticMatterItem extends Item {
        ExoticMatterItem(Properties properties) {
            super(properties);
        }

        @Override
        public boolean isFoil(net.minecraft.world.item.ItemStack stack) {
            return true;
        }
    }

    public static void register() {
        Blocks.REGISTRY.register();
        BlockEntities.REGISTRY.register();
        Items.REGISTRY.register();
        RecipeSerializers.REGISTRY.register();
        MaterialRegistry.register();
        PowerRegistry.register();
    }

    public static List<Supplier<? extends Item>> tabItems() {
        return List.of(
            Items.PHOTOVOLTAIC_PANEL, Items.CAPACITOR_BANK, Items.FUSION_CORE, Items.FIELD_COIL, Items.DEUTERIUM_CELL,
            Items.PARTICLE_COLLIDER, Items.BEAM_PIPE, Items.EXOTIC_MATTER, Items.QUANTUM_PROCESSOR, Items.QUANTUM_LINK,
            Items.ENTANGLED_CRYSTAL, Items.FIELD_GENERATOR, Items.AR_CONTROLLER, Items.AR_LENS, Items.VAULT_CORE, Items.VAULT_LINK, Items.AUTO_SORTER,
            Items.QUANTUM_TELEPORTER, Items.QUANTUM_ITEM_TELEPORTER
        );
    }

    public static void addToTab(CreativeModeTab.Output out) {
        for (var item : tabItems()) out.accept(item.get());
        for (var item : PowerRegistry.tabItems()) out.accept(item.get());
        for (var item : MaterialRegistry.tabItems()) out.accept(item.get());
    }

    public static List<RegistryEntry<? extends BlockEntityType<? extends MachineBlockEntity>>> machineTypes() {
        return List.of(
            BlockEntities.PHOTOVOLTAIC_PANEL, BlockEntities.CAPACITOR_BANK, BlockEntities.FUSION_CORE,
            BlockEntities.QUANTUM_PROCESSOR, BlockEntities.QUANTUM_LINK, BlockEntities.PARTICLE_COLLIDER,
            BlockEntities.FIELD_GENERATOR, BlockEntities.AR_CONTROLLER, BlockEntities.VAULT_CORE,
            BlockEntities.QUANTUM_TELEPORTER, BlockEntities.QUANTUM_ITEM_TELEPORTER, BlockEntities.AUTO_SORTER
        );
    }

    public static void registerPeripherals(ModRegistry.BlockComponent<IPeripheral, Direction> peripherals) {
        peripherals.registerForBlockEntity(BlockEntities.PHOTOVOLTAIC_PANEL.get(), UnleashedRegistry::peripheral);
        peripherals.registerForBlockEntity(BlockEntities.CAPACITOR_BANK.get(), UnleashedRegistry::peripheral);
        peripherals.registerForBlockEntity(BlockEntities.FUSION_CORE.get(), UnleashedRegistry::peripheral);
        peripherals.registerForBlockEntity(BlockEntities.QUANTUM_PROCESSOR.get(), UnleashedRegistry::peripheral);
        peripherals.registerForBlockEntity(BlockEntities.QUANTUM_LINK.get(), UnleashedRegistry::peripheral);
        peripherals.registerForBlockEntity(BlockEntities.PARTICLE_COLLIDER.get(), UnleashedRegistry::peripheral);
        peripherals.registerForBlockEntity(BlockEntities.FIELD_GENERATOR.get(), UnleashedRegistry::peripheral);
        peripherals.registerForBlockEntity(BlockEntities.AR_CONTROLLER.get(), UnleashedRegistry::peripheral);
        peripherals.registerForBlockEntity(BlockEntities.VAULT_CORE.get(), UnleashedRegistry::peripheral);
        peripherals.registerForBlockEntity(BlockEntities.QUANTUM_TELEPORTER.get(), UnleashedRegistry::peripheral);
        peripherals.registerForBlockEntity(BlockEntities.QUANTUM_ITEM_TELEPORTER.get(), UnleashedRegistry::peripheral);
        peripherals.registerForBlockEntity(BlockEntities.AUTO_SORTER.get(), UnleashedRegistry::peripheral);
        PowerRegistry.registerPeripherals(peripherals);
    }

    private static IPeripheral peripheral(MachineBlockEntity machine, @Nullable Direction side) {
        return machine.peripheral();
    }
}
