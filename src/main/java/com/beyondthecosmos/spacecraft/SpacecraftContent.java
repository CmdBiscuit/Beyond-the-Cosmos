package com.beyondthecosmos.spacecraft;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.world.CosmosContent;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class SpacecraftContent {
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, BeyondTheCosmos.MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<PathfinderEntity>> PATHFINDER =
            ENTITIES.register("pathfinder_shuttle", () -> EntityType.Builder
                    .of(PathfinderEntity::new, MobCategory.MISC).sized(5, 3)
                    .clientTrackingRange(12).updateInterval(1)
                    .build(BeyondTheCosmos.MOD_ID + ":pathfinder_shuttle"));
    public static final DeferredItem<PathfinderItem> PATHFINDER_ITEM =
            CosmosContent.ITEMS.register("pathfinder_shuttle", () ->
                    new PathfinderItem(new Item.Properties().stacksTo(1)));

    public static void register(IEventBus bus) { ENTITIES.register(bus); }
    private SpacecraftContent() {}
}
