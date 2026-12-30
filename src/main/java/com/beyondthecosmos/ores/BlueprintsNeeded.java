package com.beyondthecosmos.ores;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.Shelf;
import com.mojang.serialization.MapCodec;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Whether the advanced parts are made with their blueprints. */
public final class BlueprintsNeeded implements ICondition {
    public static final BlueprintsNeeded INSTANCE = new BlueprintsNeeded();
    public static final MapCodec<BlueprintsNeeded> CODEC = MapCodec.unit(INSTANCE);
    private static final DeferredRegister<MapCodec<? extends ICondition>> CONDITIONS = DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS, BeyondTheCosmos.MOD_ID);
    static { CONDITIONS.register("blueprints_needed", () -> CODEC); }

    public static void register(IEventBus bus) { CONDITIONS.register(bus); }

    @Override public boolean test(IContext context) { return Shelf.blueprintsNeeded(); }
    @Override public MapCodec<? extends ICondition> codec() { return CODEC; }
    @Override public String toString() { return "blueprints_needed"; }

    private BlueprintsNeeded() {}
}
