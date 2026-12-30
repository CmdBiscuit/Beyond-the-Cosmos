package com.beyondthecosmos.mixin;

import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ClientLevel.class)
public interface HeldWorldLevelAccess {
    @Accessor("levelRenderer") LevelRenderer cosmos$levelRenderer();
    @Invoker("getAllMapData") Map<MapId, MapItemSavedData> cosmos$maps();
    @Invoker("addMapData") void cosmos$addMaps(Map<MapId, MapItemSavedData> maps);
}
