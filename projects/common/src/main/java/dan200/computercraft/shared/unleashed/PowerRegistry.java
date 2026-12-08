// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed;

import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.ModRegistry;
import dan200.computercraft.shared.platform.PlatformHelper;
import dan200.computercraft.shared.platform.RegistrationHelper;
import dan200.computercraft.shared.platform.RegistryEntry;
import dan200.computercraft.shared.unleashed.factory.ArcFurnaceBlockEntity;
import dan200.computercraft.shared.unleashed.factory.CentrifugeBlockEntity;
import dan200.computercraft.shared.unleashed.factory.CrusherBlockEntity;
import dan200.computercraft.shared.unleashed.factory.ElectricFurnaceBlockEntity;
import dan200.computercraft.shared.unleashed.factory.MachineRecipe;
import dan200.computercraft.shared.unleashed.fission.FissionReactorBlockEntity;
import dan200.computercraft.shared.unleashed.generator.BatteryBankBlock;
import dan200.computercraft.shared.unleashed.generator.BatteryBankBlockEntity;
import dan200.computercraft.shared.unleashed.generator.BoilerBlockEntity;
import dan200.computercraft.shared.unleashed.generator.HydroTurbineBlockEntity;
import dan200.computercraft.shared.unleashed.generator.RtgBlockEntity;
import dan200.computercraft.shared.unleashed.generator.SteamTurbineBlockEntity;
import dan200.computercraft.shared.unleashed.generator.WindTurbineBlock;
import dan200.computercraft.shared.unleashed.generator.WindTurbineBlockEntity;
import dan200.computercraft.shared.unleashed.generator.WindTurbineTowerBlock;
import dan200.computercraft.shared.unleashed.grid.GridInterfaceBlock;
import dan200.computercraft.shared.unleashed.grid.GridInterfaceBlockEntity;
import dan200.computercraft.shared.unleashed.grid.PowerCableBlock;
import dan200.computercraft.shared.unleashed.grid.PowerCableBlockEntity;
import dan200.computercraft.shared.unleashed.light.FloorLampBlock;
import dan200.computercraft.shared.unleashed.light.LampBlock;
import dan200.computercraft.shared.unleashed.light.LampBlockEntity;
import dan200.computercraft.shared.unleashed.light.LampKind;
import dan200.computercraft.shared.unleashed.light.LightBulbBlock;
import dan200.computercraft.shared.unleashed.light.LightPanelBlock;
import dan200.computercraft.shared.unleashed.light.WallLampBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Supplier;

public final class PowerRegistry {
    private PowerRegistry() {
    }

    static BlockBehaviour.Properties machine(MapColor colour) {
        return BlockBehaviour.Properties.of().mapColor(colour).strength(3.5f, 6f).sound(SoundType.METAL).requiresCorrectToolForDrops();
    }

    private static BlockBehaviour.Properties cable(MapColor colour) {
        return BlockBehaviour.Properties.of().mapColor(colour).strength(0.8f).sound(SoundType.WOOL).noOcclusion().pushReaction(PushReaction.DESTROY);
    }

    private static BlockBehaviour.Properties lamp(MapColor colour, SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(colour).strength(0.6f).sound(sound).noOcclusion()
            .lightLevel(s -> s.getValue(PowerBlocks.LEVEL)).pushReaction(PushReaction.DESTROY);
    }

    public static final class Blocks {
        static final RegistrationHelper<Block> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.BLOCK);

        public static final RegistryEntry<PowerCableBlock> COPPER_CABLE = REGISTRY.register("copper_cable",
            () -> new PowerCableBlock(cable(MapColor.COLOR_BLACK), 2_048, BlockEntities.COPPER_CABLE));
        public static final RegistryEntry<PowerCableBlock> SUPERCONDUCTOR_CABLE = REGISTRY.register("superconductor_cable",
            () -> new PowerCableBlock(cable(MapColor.SNOW).lightLevel(s -> 3), 131_072, BlockEntities.SUPERCONDUCTOR_CABLE));
        public static final RegistryEntry<GridInterfaceBlock> GRID_INTERFACE = REGISTRY.register("grid_interface",
            () -> new GridInterfaceBlock(machine(MapColor.METAL), BlockEntities.GRID_INTERFACE));

        public static final RegistryEntry<PowerMachineBlock<BoilerBlockEntity>> BOILER = REGISTRY.register("boiler",
            () -> new PowerMachineBlock<>(machine(MapColor.METAL).lightLevel(s -> s.getValue(PowerBlocks.LIT) ? 13 : 0), BlockEntities.BOILER, null, PowerBlocks.FACING, PowerBlocks.LIT));
        public static final RegistryEntry<PowerMachineBlock<SteamTurbineBlockEntity>> STEAM_TURBINE = REGISTRY.register("steam_turbine",
            () -> new PowerMachineBlock<>(machine(MapColor.METAL), BlockEntities.STEAM_TURBINE, null, PowerBlocks.FACING, PowerBlocks.SPINNING));
        public static final RegistryEntry<WindTurbineBlock> WIND_TURBINE = REGISTRY.register("wind_turbine",
            () -> new WindTurbineBlock(machine(MapColor.SNOW).noOcclusion(), BlockEntities.WIND_TURBINE));
        public static final RegistryEntry<WindTurbineTowerBlock> WIND_TURBINE_TOWER = REGISTRY.register("wind_turbine_tower",
            () -> new WindTurbineTowerBlock(machine(MapColor.SNOW).strength(3.0f, 6.0f).noOcclusion()));
        public static final RegistryEntry<PowerMachineBlock<HydroTurbineBlockEntity>> HYDRO_TURBINE = REGISTRY.register("hydro_turbine",
            () -> new PowerMachineBlock<>(machine(MapColor.WATER), BlockEntities.HYDRO_TURBINE, null, PowerBlocks.FACING, PowerBlocks.SPINNING));
        public static final RegistryEntry<PowerMachineBlock<FissionReactorBlockEntity>> FISSION_REACTOR = REGISTRY.register("fission_reactor",
            () -> new PowerMachineBlock<>(machine(MapColor.COLOR_YELLOW).strength(8f, 1200f).lightLevel(s -> s.getValue(PowerBlocks.GLOW) * 4),
                BlockEntities.FISSION_REACTOR, null, PowerBlocks.FACING, PowerBlocks.GLOW));
        public static final RegistryEntry<PowerMachineBlock<RtgBlockEntity>> RTG = REGISTRY.register("rtg",
            () -> new PowerMachineBlock<>(machine(MapColor.COLOR_GRAY).noOcclusion().lightLevel(s -> s.getValue(PowerBlocks.ACTIVE) ? 4 : 0),
                BlockEntities.RTG, Block.box(2, 0, 2, 14, 15, 14), PowerBlocks.ACTIVE));
        public static final RegistryEntry<BatteryBankBlock> BATTERY_BANK = REGISTRY.register("battery_bank",
            () -> new BatteryBankBlock(machine(MapColor.COLOR_GREEN), BlockEntities.BATTERY_BANK));

        public static final RegistryEntry<PowerMachineBlock<ElectricFurnaceBlockEntity>> ELECTRIC_FURNACE = REGISTRY.register("electric_furnace",
            () -> new PowerMachineBlock<>(machine(MapColor.METAL).lightLevel(s -> s.getValue(PowerBlocks.LIT) ? 10 : 0), BlockEntities.ELECTRIC_FURNACE, null, PowerBlocks.FACING, PowerBlocks.LIT));
        public static final RegistryEntry<PowerMachineBlock<CrusherBlockEntity>> CRUSHER = REGISTRY.register("crusher",
            () -> new PowerMachineBlock<>(machine(MapColor.METAL), BlockEntities.CRUSHER, null, PowerBlocks.FACING, PowerBlocks.ACTIVE));
        public static final RegistryEntry<PowerMachineBlock<ArcFurnaceBlockEntity>> ARC_FURNACE = REGISTRY.register("arc_furnace",
            () -> new PowerMachineBlock<>(machine(MapColor.METAL).lightLevel(s -> s.getValue(PowerBlocks.LIT) ? 15 : 0), BlockEntities.ARC_FURNACE, null, PowerBlocks.FACING, PowerBlocks.LIT));
        public static final RegistryEntry<PowerMachineBlock<CentrifugeBlockEntity>> CENTRIFUGE = REGISTRY.register("centrifuge",
            () -> new PowerMachineBlock<>(machine(MapColor.METAL).noOcclusion(), BlockEntities.CENTRIFUGE, Block.box(1, 0, 1, 15, 16, 15), PowerBlocks.SPINNING));

        public static final RegistryEntry<LightBulbBlock> LIGHT_BULB = REGISTRY.register("light_bulb",
            () -> new LightBulbBlock(lamp(MapColor.NONE, SoundType.GLASS), BlockEntities.LIGHT_BULB));
        public static final RegistryEntry<LampBlock> TABLE_LAMP = REGISTRY.register("table_lamp",
            () -> new LampBlock(lamp(MapColor.WOOL, SoundType.WOOL), LampKind.TABLE_LAMP, BlockEntities.TABLE_LAMP, Direction.DOWN, Block.box(3, 0, 3, 13, 14, 13)));
        public static final RegistryEntry<FloorLampBlock> FLOOR_LAMP = REGISTRY.register("floor_lamp",
            () -> new FloorLampBlock(lamp(MapColor.WOOL, SoundType.LANTERN), BlockEntities.FLOOR_LAMP));
        public static final RegistryEntry<LampBlock> CEILING_LAMP = REGISTRY.register("ceiling_lamp",
            () -> new LampBlock(lamp(MapColor.QUARTZ, SoundType.GLASS), LampKind.CEILING_LAMP, BlockEntities.CEILING_LAMP, Direction.UP, Block.box(2, 11, 2, 14, 16, 14)));
        public static final RegistryEntry<LampBlock> CHANDELIER = REGISTRY.register("chandelier",
            () -> new LampBlock(lamp(MapColor.GOLD, SoundType.CHAIN), LampKind.CHANDELIER, BlockEntities.CHANDELIER, Direction.UP, Block.box(1, 2, 1, 15, 16, 15)));
        public static final RegistryEntry<WallLampBlock> WALL_LAMP = REGISTRY.register("wall_lamp",
            () -> new WallLampBlock(lamp(MapColor.GOLD, SoundType.LANTERN), BlockEntities.WALL_LAMP));
        public static final RegistryEntry<LightPanelBlock> LIGHT_PANEL = REGISTRY.register("light_panel",
            () -> new LightPanelBlock(lamp(MapColor.QUARTZ, SoundType.GLASS).strength(1.0f), BlockEntities.LIGHT_PANEL));
    }

    public static final class BlockEntities {
        static final RegistrationHelper<BlockEntityType<?>> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.BLOCK_ENTITY_TYPE);

        private static <T extends net.minecraft.world.level.block.entity.BlockEntity> RegistryEntry<BlockEntityType<T>> ofBlock(
            RegistryEntry<? extends Block> block, BiFunction<BlockPos, BlockState, T> factory
        ) {
            return REGISTRY.register(block.id().getPath(), () -> PlatformHelper.get().createBlockEntityType(factory, block.get()));
        }

        private static RegistryEntry<BlockEntityType<LampBlockEntity>> lamp(RegistryEntry<? extends Block> block, Supplier<RegistryEntry<BlockEntityType<LampBlockEntity>>> self) {
            return ofBlock(block, (p, s) -> new LampBlockEntity(self.get().get(), p, s));
        }

        public static final RegistryEntry<BlockEntityType<PowerCableBlockEntity>> COPPER_CABLE =
            ofBlock(Blocks.COPPER_CABLE, (p, s) -> new PowerCableBlockEntity(BlockEntities.COPPER_CABLE.get(), p, s));
        public static final RegistryEntry<BlockEntityType<PowerCableBlockEntity>> SUPERCONDUCTOR_CABLE =
            ofBlock(Blocks.SUPERCONDUCTOR_CABLE, (p, s) -> new PowerCableBlockEntity(BlockEntities.SUPERCONDUCTOR_CABLE.get(), p, s));
        public static final RegistryEntry<BlockEntityType<GridInterfaceBlockEntity>> GRID_INTERFACE =
            ofBlock(Blocks.GRID_INTERFACE, (p, s) -> new GridInterfaceBlockEntity(BlockEntities.GRID_INTERFACE.get(), p, s));

        public static final RegistryEntry<BlockEntityType<BoilerBlockEntity>> BOILER =
            ofBlock(Blocks.BOILER, (p, s) -> new BoilerBlockEntity(BlockEntities.BOILER.get(), p, s));
        public static final RegistryEntry<BlockEntityType<SteamTurbineBlockEntity>> STEAM_TURBINE =
            ofBlock(Blocks.STEAM_TURBINE, (p, s) -> new SteamTurbineBlockEntity(BlockEntities.STEAM_TURBINE.get(), p, s));
        public static final RegistryEntry<BlockEntityType<WindTurbineBlockEntity>> WIND_TURBINE =
            ofBlock(Blocks.WIND_TURBINE, (p, s) -> new WindTurbineBlockEntity(BlockEntities.WIND_TURBINE.get(), p, s));
        public static final RegistryEntry<BlockEntityType<HydroTurbineBlockEntity>> HYDRO_TURBINE =
            ofBlock(Blocks.HYDRO_TURBINE, (p, s) -> new HydroTurbineBlockEntity(BlockEntities.HYDRO_TURBINE.get(), p, s));
        public static final RegistryEntry<BlockEntityType<FissionReactorBlockEntity>> FISSION_REACTOR =
            ofBlock(Blocks.FISSION_REACTOR, (p, s) -> new FissionReactorBlockEntity(BlockEntities.FISSION_REACTOR.get(), p, s));
        public static final RegistryEntry<BlockEntityType<RtgBlockEntity>> RTG =
            ofBlock(Blocks.RTG, (p, s) -> new RtgBlockEntity(BlockEntities.RTG.get(), p, s));
        public static final RegistryEntry<BlockEntityType<BatteryBankBlockEntity>> BATTERY_BANK =
            ofBlock(Blocks.BATTERY_BANK, (p, s) -> new BatteryBankBlockEntity(BlockEntities.BATTERY_BANK.get(), p, s));
        public static final RegistryEntry<BlockEntityType<ElectricFurnaceBlockEntity>> ELECTRIC_FURNACE =
            ofBlock(Blocks.ELECTRIC_FURNACE, (p, s) -> new ElectricFurnaceBlockEntity(BlockEntities.ELECTRIC_FURNACE.get(), p, s));
        public static final RegistryEntry<BlockEntityType<CrusherBlockEntity>> CRUSHER =
            ofBlock(Blocks.CRUSHER, (p, s) -> new CrusherBlockEntity(BlockEntities.CRUSHER.get(), p, s));
        public static final RegistryEntry<BlockEntityType<ArcFurnaceBlockEntity>> ARC_FURNACE =
            ofBlock(Blocks.ARC_FURNACE, (p, s) -> new ArcFurnaceBlockEntity(BlockEntities.ARC_FURNACE.get(), p, s));
        public static final RegistryEntry<BlockEntityType<CentrifugeBlockEntity>> CENTRIFUGE =
            ofBlock(Blocks.CENTRIFUGE, (p, s) -> new CentrifugeBlockEntity(BlockEntities.CENTRIFUGE.get(), p, s));

        public static final RegistryEntry<BlockEntityType<LampBlockEntity>> LIGHT_BULB = lamp(Blocks.LIGHT_BULB, () -> BlockEntities.LIGHT_BULB);
        public static final RegistryEntry<BlockEntityType<LampBlockEntity>> TABLE_LAMP = lamp(Blocks.TABLE_LAMP, () -> BlockEntities.TABLE_LAMP);
        public static final RegistryEntry<BlockEntityType<LampBlockEntity>> FLOOR_LAMP = lamp(Blocks.FLOOR_LAMP, () -> BlockEntities.FLOOR_LAMP);
        public static final RegistryEntry<BlockEntityType<LampBlockEntity>> CEILING_LAMP = lamp(Blocks.CEILING_LAMP, () -> BlockEntities.CEILING_LAMP);
        public static final RegistryEntry<BlockEntityType<LampBlockEntity>> CHANDELIER = lamp(Blocks.CHANDELIER, () -> BlockEntities.CHANDELIER);
        public static final RegistryEntry<BlockEntityType<LampBlockEntity>> WALL_LAMP = lamp(Blocks.WALL_LAMP, () -> BlockEntities.WALL_LAMP);
        public static final RegistryEntry<BlockEntityType<LampBlockEntity>> LIGHT_PANEL = lamp(Blocks.LIGHT_PANEL, () -> BlockEntities.LIGHT_PANEL);
    }

    public static final class Items {
        static final RegistrationHelper<Item> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.ITEM);

        private static RegistryEntry<BlockItem> ofBlock(RegistryEntry<? extends Block> block) {
            return REGISTRY.register(block.id().getPath(), () -> new BlockItem(block.get(), new Item.Properties()));
        }

        public static final RegistryEntry<BlockItem> COPPER_CABLE = ofBlock(Blocks.COPPER_CABLE);
        public static final RegistryEntry<BlockItem> SUPERCONDUCTOR_CABLE = ofBlock(Blocks.SUPERCONDUCTOR_CABLE);
        public static final RegistryEntry<BlockItem> GRID_INTERFACE = ofBlock(Blocks.GRID_INTERFACE);

        public static final RegistryEntry<BlockItem> BOILER = ofBlock(Blocks.BOILER);
        public static final RegistryEntry<BlockItem> STEAM_TURBINE = ofBlock(Blocks.STEAM_TURBINE);
        public static final RegistryEntry<BlockItem> WIND_TURBINE = ofBlock(Blocks.WIND_TURBINE);
        public static final RegistryEntry<BlockItem> WIND_TURBINE_TOWER = ofBlock(Blocks.WIND_TURBINE_TOWER);
        public static final RegistryEntry<BlockItem> HYDRO_TURBINE = ofBlock(Blocks.HYDRO_TURBINE);
        public static final RegistryEntry<BlockItem> FISSION_REACTOR = ofBlock(Blocks.FISSION_REACTOR);
        public static final RegistryEntry<BlockItem> RTG = ofBlock(Blocks.RTG);
        public static final RegistryEntry<BlockItem> BATTERY_BANK = ofBlock(Blocks.BATTERY_BANK);
        public static final RegistryEntry<BlockItem> ELECTRIC_FURNACE = ofBlock(Blocks.ELECTRIC_FURNACE);
        public static final RegistryEntry<BlockItem> CRUSHER = ofBlock(Blocks.CRUSHER);
        public static final RegistryEntry<BlockItem> ARC_FURNACE = ofBlock(Blocks.ARC_FURNACE);
        public static final RegistryEntry<BlockItem> CENTRIFUGE = ofBlock(Blocks.CENTRIFUGE);

        public static final RegistryEntry<BlockItem> LIGHT_BULB = ofBlock(Blocks.LIGHT_BULB);
        public static final RegistryEntry<BlockItem> TABLE_LAMP = ofBlock(Blocks.TABLE_LAMP);
        public static final RegistryEntry<DoubleHighBlockItem> FLOOR_LAMP = REGISTRY.register("floor_lamp",
            () -> new DoubleHighBlockItem(Blocks.FLOOR_LAMP.get(), new Item.Properties()));
        public static final RegistryEntry<BlockItem> CEILING_LAMP = ofBlock(Blocks.CEILING_LAMP);
        public static final RegistryEntry<BlockItem> CHANDELIER = ofBlock(Blocks.CHANDELIER);
        public static final RegistryEntry<BlockItem> WALL_LAMP = ofBlock(Blocks.WALL_LAMP);
        public static final RegistryEntry<BlockItem> LIGHT_PANEL = ofBlock(Blocks.LIGHT_PANEL);
    }

    public static final class RecipeTypes {
        static final RegistrationHelper<RecipeType<?>> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.RECIPE_TYPE);

        public static final RegistryEntry<RecipeType<MachineRecipe>> MACHINE = REGISTRY.register("machine", () -> new RecipeType<>() {
            @Override
            public String toString() {
                return "computercraft:machine";
            }
        });
    }

    public static final class RecipeSerializers {
        static final RegistrationHelper<RecipeSerializer<?>> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.RECIPE_SERIALIZER);

        public static final RegistryEntry<MachineRecipe.Serializer> MACHINE = REGISTRY.register("machine", MachineRecipe.Serializer::new);
    }

    public static void register() {
        Blocks.REGISTRY.register();
        BlockEntities.REGISTRY.register();
        Items.REGISTRY.register();
        RecipeTypes.REGISTRY.register();
        RecipeSerializers.REGISTRY.register();
    }

    public static List<Supplier<? extends Item>> tabItems() {
        return List.of(
            Items.COPPER_CABLE, Items.SUPERCONDUCTOR_CABLE, Items.GRID_INTERFACE,
            Items.BOILER, Items.STEAM_TURBINE, Items.WIND_TURBINE, Items.WIND_TURBINE_TOWER, Items.HYDRO_TURBINE, Items.FISSION_REACTOR, Items.RTG,
            Items.BATTERY_BANK, Items.ELECTRIC_FURNACE, Items.CRUSHER, Items.ARC_FURNACE, Items.CENTRIFUGE,
            Items.LIGHT_BULB, Items.TABLE_LAMP, Items.FLOOR_LAMP, Items.CEILING_LAMP, Items.CHANDELIER, Items.WALL_LAMP,
            Items.LIGHT_PANEL
        );
    }

    public static List<RegistryEntry<? extends LampBlock>> lampBlocks() {
        return List.of(Blocks.LIGHT_BULB, Blocks.TABLE_LAMP, Blocks.FLOOR_LAMP, Blocks.CEILING_LAMP, Blocks.CHANDELIER, Blocks.WALL_LAMP, Blocks.LIGHT_PANEL);
    }

    public static List<RegistryEntry<? extends BlockEntityType<? extends MachineBlockEntity>>> machineTypes() {
        return List.of(
            BlockEntities.GRID_INTERFACE, BlockEntities.BOILER, BlockEntities.STEAM_TURBINE, BlockEntities.WIND_TURBINE,
            BlockEntities.HYDRO_TURBINE, BlockEntities.FISSION_REACTOR, BlockEntities.RTG, BlockEntities.BATTERY_BANK,
            BlockEntities.ELECTRIC_FURNACE, BlockEntities.CRUSHER, BlockEntities.ARC_FURNACE, BlockEntities.CENTRIFUGE
        );
    }

    public static List<RegistryEntry<BlockEntityType<LampBlockEntity>>> lampTypes() {
        return List.of(BlockEntities.LIGHT_BULB, BlockEntities.TABLE_LAMP, BlockEntities.FLOOR_LAMP, BlockEntities.CEILING_LAMP,
            BlockEntities.CHANDELIER, BlockEntities.WALL_LAMP, BlockEntities.LIGHT_PANEL);
    }

    public static void registerPeripherals(ModRegistry.BlockComponent<IPeripheral, Direction> peripherals) {
        for (var type : machineTypes()) peripherals.registerForBlockEntity(type.get(), PowerRegistry::machinePeripheral);
        for (var type : lampTypes()) peripherals.registerForBlockEntity(type.get(), PowerRegistry::lampPeripheral);
    }

    private static IPeripheral machinePeripheral(MachineBlockEntity machine, @Nullable Direction side) {
        return machine.peripheral();
    }

    private static IPeripheral lampPeripheral(LampBlockEntity lamp, @Nullable Direction side) {
        return lamp.gridPeripheral();
    }
}
