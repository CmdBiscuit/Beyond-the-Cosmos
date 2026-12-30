package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.CelestialBodies;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StreamTagVisitor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Looking in space's files makes none. */
@Mixin(RegionFileStorage.class)
abstract class SpaceReadsMakeNoFilesMixin {
    @Shadow @Final private Long2ObjectLinkedOpenHashMap<RegionFile> regionCache;
    @Shadow @Final private Path folder;

    @Unique private boolean cosmos$space;
    @Unique private final LongLinkedOpenHashSet cosmos$noFile = new LongLinkedOpenHashSet();

    @Inject(method = "<init>", at = @At("RETURN"))
    private void cosmos$whose(RegionStorageInfo info, Path folder, boolean sync, CallbackInfo callback) {
        cosmos$space = CelestialBodies.SPACE.equals(info.dimension()) && switch (info.type()) {
            case "chunk", "entities", "poi" -> true;
            default -> false;
        };
    }

    @Inject(method = "read", at = @At("HEAD"), cancellable = true)
    private void cosmos$nothingToRead(ChunkPos pos, CallbackInfoReturnable<CompoundTag> callback) {
        if (cosmos$noFile(pos)) callback.setReturnValue(null);
    }

    @Inject(method = "scanChunk", at = @At("HEAD"), cancellable = true)
    private void cosmos$nothingToScan(ChunkPos pos, StreamTagVisitor visitor, CallbackInfo callback) {
        if (cosmos$noFile(pos)) callback.cancel();
    }

    @Inject(method = "write", at = @At("HEAD"), cancellable = true)
    private void cosmos$written(ChunkPos pos, CompoundTag tag, CallbackInfo callback) {
        if (!cosmos$space) return;
        if (tag == null) {
            if (cosmos$noFile(pos)) callback.cancel();
        } else cosmos$noFile.remove(ChunkPos.asLong(pos.getRegionX(), pos.getRegionZ()));
    }

    @Unique
    private boolean cosmos$noFile(ChunkPos pos) {
        if (!cosmos$space) return false;
        long region = ChunkPos.asLong(pos.getRegionX(), pos.getRegionZ());
        if (regionCache.containsKey(region)) return false;
        if (cosmos$noFile.contains(region)) return true;
        if (!Files.notExists(folder.resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + RegionFileStorage.ANVIL_EXTENSION))) return false;
        if (cosmos$noFile.size() >= 1024) cosmos$noFile.removeFirstLong();
        cosmos$noFile.add(region);
        return true;
    }
}
