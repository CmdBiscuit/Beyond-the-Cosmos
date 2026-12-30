package com.beyondthecosmos;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class Shelf {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue PATHFINDER, SOLAR_SYSTEM_MAP;
    public static final ModConfigSpec.BooleanValue BLUEPRINTS_NEEDED;
    private static final boolean TESTING = Boolean.getBoolean("beyondthecosmos.smoke");

    static {
        var builder = new ModConfigSpec.Builder();
        builder.push("shelf");
        PATHFINDER = builder.comment("Leaves the Pathfinder ship out of the creative tab. Ships already",
                        "in a world stay and still fly. Set to false to show it again.")
                .define("pathfinderShelved", true);
        SOLAR_SYSTEM_MAP = builder.comment("Hides the older solar system map; the M key opens the newer orbit map. Set to false to use it again.")
                .define("solarSystemMapShelved", true);
        builder.pop();
        builder.push("recipes");
        BLUEPRINTS_NEEDED = builder.comment("The 13 advanced parts (medium, heavy and fusion thrusters, the solid booster, the pressure hull, the carbon heat shield, airbags,",
                        "the heat liner, the electrolysis kit, magnetic boots, the fusion pack, the tracking solar panel, the fusion reactor) are made with their",
                        "blueprint, found in the lost missions. Off, each is made without one. Needs a restart.")
                .define("blueprintsNeeded", true);
        builder.pop();
        SPEC = builder.build();
    }

    public static boolean blueprintsNeeded() {
        try {
            return BLUEPRINTS_NEEDED.get();
        } catch (IllegalStateException notLoaded) {
            return true;
        }
    }
    public static boolean pathfinderShelved() { return !TESTING && PATHFINDER.get(); }
    public static boolean solarSystemMapShelved() { return !TESTING && SOLAR_SYSTEM_MAP.get(); }
    private Shelf() {}
}
