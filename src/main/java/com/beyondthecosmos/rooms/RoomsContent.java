package com.beyondthecosmos.rooms;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.suit.SuitContent;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The Oxygen Supply: the block that fills every closed room it touches with air. */
public final class RoomsContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, BeyondTheCosmos.MOD_ID);

    public static final DeferredBlock<OxygenSupplyBlock> OXYGEN_SUPPLY = BLOCKS.register("oxygen_supply", () -> new OxygenSupplyBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(3, 6).sound(SoundType.METAL).requiresCorrectToolForDrops()
                    .lightLevel(state -> state.getValue(OxygenSupplyBlock.LAMP) == OxygenSupplyBlock.Lamp.OFF ? 0 : 4)));
    public static final DeferredItem<BlockItem> OXYGEN_SUPPLY_ITEM = ITEMS.register("oxygen_supply",
            () -> new BlockItem(OXYGEN_SUPPLY.get(), new Item.Properties().component(SuitContent.OXYGEN, 0)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<OxygenSupplyBlockEntity>> OXYGEN_SUPPLY_ENTITY = BLOCK_ENTITIES.register("oxygen_supply",
            () -> BlockEntityType.Builder.of(OxygenSupplyBlockEntity::new, OXYGEN_SUPPLY.get()).build(null));

    public static void addToTab(CreativeModeTab.Output output) {
        var full = new ItemStack(OXYGEN_SUPPLY_ITEM.get());
        full.set(SuitContent.OXYGEN.get(), Rooms.STORE_FULL);
        output.accept(full);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        bus.addListener(RoomsContent::capabilities);
    }
    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, OXYGEN_SUPPLY_ENTITY.get(), (supply, side) -> supply.inlet());
    }
    private RoomsContent() {}
}
