package com.beyondthecosmos.fuel;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rocketry.RocketryContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Rocket fuel: the three propellants as fluids. */
public final class FuelContent {
    private static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, BeyondTheCosmos.MOD_ID);

    private static final class PropellantType extends FluidType {
        PropellantType(Properties properties) { super(properties); }
        @Override public boolean isVaporizedOnPlacement(Level level, BlockPos pos, FluidStack stack) { return true; }
    }
    private static FluidType.Properties propellant(int density, int kelvin, int viscosity) {
        return FluidType.Properties.create().density(density).temperature(kelvin).viscosity(viscosity)
                .canSwim(false).canDrown(false).canExtinguish(false).canHydrate(false).canConvertToSource(false).supportsBoating(false)
                .canPushEntity(false).rarity(Rarity.COMMON);
    }

    public static final DeferredHolder<FluidType, FluidType> LIQUID_HYDROGEN_TYPE = FLUID_TYPES.register("liquid_hydrogen", () -> new PropellantType(propellant(71, 20, 140)));
    public static final DeferredHolder<FluidType, FluidType> LIQUID_OXYGEN_TYPE = FLUID_TYPES.register("liquid_oxygen", () -> new PropellantType(propellant(1141, 90, 200)));
    public static final DeferredHolder<FluidType, FluidType> MONOPROPELLANT_TYPE = FLUID_TYPES.register("monopropellant", () -> new PropellantType(propellant(1021, 293, 970)));

    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> LIQUID_HYDROGEN = FLUIDS.register("liquid_hydrogen", () -> new BaseFlowingFluid.Source(hydrogen()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_LIQUID_HYDROGEN = FLUIDS.register("flowing_liquid_hydrogen", () -> new BaseFlowingFluid.Flowing(hydrogen()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> LIQUID_OXYGEN = FLUIDS.register("liquid_oxygen", () -> new BaseFlowingFluid.Source(oxygen()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_LIQUID_OXYGEN = FLUIDS.register("flowing_liquid_oxygen", () -> new BaseFlowingFluid.Flowing(oxygen()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> MONOPROPELLANT = FLUIDS.register("monopropellant", () -> new BaseFlowingFluid.Source(monopropellant()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_MONOPROPELLANT = FLUIDS.register("flowing_monopropellant", () -> new BaseFlowingFluid.Flowing(monopropellant()));
    private static BaseFlowingFluid.Properties hydrogen() { return new BaseFlowingFluid.Properties(LIQUID_HYDROGEN_TYPE, LIQUID_HYDROGEN, FLOWING_LIQUID_HYDROGEN); }
    private static BaseFlowingFluid.Properties oxygen() { return new BaseFlowingFluid.Properties(LIQUID_OXYGEN_TYPE, LIQUID_OXYGEN, FLOWING_LIQUID_OXYGEN); }
    private static BaseFlowingFluid.Properties monopropellant() { return new BaseFlowingFluid.Properties(MONOPROPELLANT_TYPE, MONOPROPELLANT, FLOWING_MONOPROPELLANT); }

    private static BlockBehaviour.Properties tank(MapColor colour) {
        return BlockBehaviour.Properties.of().mapColor(colour).strength(2, 6).sound(SoundType.METAL).requiresCorrectToolForDrops();
    }
    public static final DeferredBlock<RocketTankBlock> FUEL_TANK = BLOCKS.register("fuel_tank", () -> new RocketTankBlock(Propellant.HYDROGEN, tank(MapColor.SNOW)));
    public static final DeferredBlock<RocketTankBlock> OXIDIZER_TANK = BLOCKS.register("oxidizer_tank", () -> new RocketTankBlock(Propellant.OXYGEN, tank(MapColor.COLOR_LIGHT_BLUE)));
    public static final DeferredBlock<RocketTankBlock> MONOPROPELLANT_TANK = BLOCKS.register("monopropellant_tank", () -> new RocketTankBlock(Propellant.MONOPROPELLANT, tank(MapColor.COLOR_YELLOW)));
    public static final DeferredItem<BlockItem> FUEL_TANK_ITEM = ITEMS.registerSimpleBlockItem(FUEL_TANK);
    public static final DeferredItem<BlockItem> OXIDIZER_TANK_ITEM = ITEMS.registerSimpleBlockItem(OXIDIZER_TANK);
    public static final DeferredItem<BlockItem> MONOPROPELLANT_TANK_ITEM = ITEMS.registerSimpleBlockItem(MONOPROPELLANT_TANK);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RocketTankBlockEntity>> TANK_ENTITY = BLOCK_ENTITIES.register("rocket_tank",
            () -> BlockEntityType.Builder.of(RocketTankBlockEntity::new, FUEL_TANK.get(), OXIDIZER_TANK.get(), MONOPROPELLANT_TANK.get()).build(null));

    public static RocketTankBlock tankFor(Propellant propellant) {
        return switch (propellant) {
            case HYDROGEN -> FUEL_TANK.get();
            case OXYGEN -> OXIDIZER_TANK.get();
            case MONOPROPELLANT -> MONOPROPELLANT_TANK.get();
        };
    }

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SimpleFluidContent>> CANISTER_CONTENT = COMPONENTS.register("canister_propellant",
            () -> DataComponentType.<SimpleFluidContent>builder().persistent(SimpleFluidContent.CODEC).networkSynchronized(SimpleFluidContent.STREAM_CODEC).build());
    public static final DeferredItem<PropellantCanisterItem> CANISTER = ITEMS.register("propellant_canister",
            () -> new PropellantCanisterItem(new Item.Properties().stacksTo(1)));

    public static void addToTab(CreativeModeTab.Output output) {
        output.accept(FUEL_TANK_ITEM.get());
        output.accept(OXIDIZER_TANK_ITEM.get());
        output.accept(MONOPROPELLANT_TANK_ITEM.get());
        output.accept(CANISTER.get());
        for (Propellant each : Propellant.values()) {
            var full = new ItemStack(CANISTER.get());
            full.set(CANISTER_CONTENT.get(), SimpleFluidContent.copyOf(each.stack(PropellantCanisterItem.CAPACITY)));
            output.accept(full);
        }
    }

    public static void register(IEventBus bus) {
        FLUID_TYPES.register(bus);
        FLUIDS.register(bus);
        COMPONENTS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        bus.addListener(FuelContent::capabilities);
    }
    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, TANK_ENTITY.get(), (tank, side) -> tank.handler());
        event.registerItem(Capabilities.FluidHandler.ITEM, (stack, context) -> new PropellantCanisterItem.Content(stack), CANISTER.get());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, RocketryContent.THRUSTER_ENTITY.get(),
                (engine, side) -> engine.fusion() == null ? null : engine.fusion().inlet());
    }
    private FuelContent() {}
}
