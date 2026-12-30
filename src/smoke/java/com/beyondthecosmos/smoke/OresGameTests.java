package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.ores.FloatingCluster;
import com.beyondthecosmos.ores.LostMission;
import com.beyondthecosmos.ores.MissionPiece;
import com.beyondthecosmos.ores.Missions;
import com.beyondthecosmos.ores.OreVeins;
import com.beyondthecosmos.ores.OresContent;
import com.beyondthecosmos.ores.SurveyScannerItem;
import com.beyondthecosmos.rocketry.CarbonHeatShieldBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.HeatShieldBlock;
import com.beyondthecosmos.rocketry.ParachuteBlock;
import com.beyondthecosmos.rocketry.RcsThrusterBlockEntity;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.SolidBoosterBlock;
import com.beyondthecosmos.rocketry.ThrusterBlock;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import com.beyondthecosmos.space.Belt;
import com.beyondthecosmos.space.BlockHeat;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.Crush;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.Rock;
import com.beyondthecosmos.suit.Suit;
import com.beyondthecosmos.suit.SuitContent;
import com.beyondthecosmos.workbench.Workbench;
import com.beyondthecosmos.workbench.WorkbenchRecipe;
import com.beyondthecosmos.world.CosmosContent;
import com.beyondthecosmos.world.IcyMoonLandforms;
import com.beyondthecosmos.world.JupiterMoonLandforms;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The worlds' own ores, the lost missions and what they unlock, on the server. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class OresGameTests {
    private static final String BATCH = "ores";

    private static ServerLevel world(GameTestHelper helper, ResourceKey<Level> dimension) {
        ServerLevel level = helper.getLevel().getServer().getLevel(dimension);
        helper.assertTrue(level != null, "No world " + dimension.location());
        return level;
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void the_new_things_are_all_there_and_their_data_reads(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var missing = new ArrayList<String>();
        for (String recipe : List.of("titanium_ingot_from_smelting", "titanium_ingot_from_blasting", "titanium_ingot_from_ore_from_smelting", "lead_ingot_from_smelting",
                "iridium_ingot_from_blasting", "carbon_fibre", "aerogel", "tholin_resin", "oxygen_candle", "survey_scanner", "titanium_tanks", "cryogenic_tanks",
                "medium_thruster", "heavy_thruster", "fusion_torch", "solid_rocket_booster", "titanium_rcs", "carbon_heat_shield", "supersonic_drogue_chute",
                "large_main_chute", "small_landing_strut", "landing_strut", "large_landing_strut", "small_side_landing_strut", "medium_side_landing_strut",
                "large_side_landing_strut", "pressure_hull", "aerogel_panel", "superalloy_ingot",
                "gunpowder_from_sulphur", "blueprint_fusion_torch_copy",
                "forsterite_ceramic_from_smelting", "forsterite_ceramic_from_ore_from_blasting", "magnesium_ingot_from_smelting", "magnesium_ingot_from_blasting",
                "magnetic_iron_ingot_from_smelting", "magnetic_iron_ingot_from_ore_from_blasting", "deuterium_from_smelting", "deuterium_from_blasting",
                "plastic_sheet_from_smelting", "plastic_sheet_from_ore_from_smelting", "heat_liner", "electrolysis_kit", "magnetic_boots", "fusion_pack",
                "landing_airbags", "blueprint_heat_liner_copy", "blueprint_electrolysis_kit_copy", "blueprint_magnetic_boots_copy", "blueprint_fusion_pack_copy",
                "blueprint_landing_airbags_copy"))
            if (RecipeGameTests.recipe(server.getRecipeManager(), recipe).isEmpty()) missing.add("recipe " + recipe);
        for (var part : List.of(Map.entry("heat_liner", OresContent.BLUEPRINT_HEAT_LINER), Map.entry("electrolysis_kit", OresContent.BLUEPRINT_ELECTROLYSIS_KIT),
                Map.entry("magnetic_boots", OresContent.BLUEPRINT_MAGNETIC_BOOTS), Map.entry("fusion_pack", OresContent.BLUEPRINT_FUSION_PACK),
                Map.entry("landing_airbags", OresContent.BLUEPRINT_LANDING_AIRBAGS))) {
            var holder = server.getRecipeManager().byKey(CelestialBodies.id(part.getKey()));
            if (holder.isPresent() && !(holder.get().value() instanceof WorkbenchRecipe recipe
                    && recipe.blueprint().filter(blueprint -> blueprint == part.getValue().get()).isPresent()))
                missing.add("the blueprint in the recipe of " + part.getKey());
        }
        var blocks = List.of("ilmenite_ore", "perchlorate_crust", "metal_frost", "graphite_ore", "iridium_ore", "meteoric_iron", "ammonia_ice", "sulphur_crystals",
                "helium3_frost", "oxygen_frost", "silica_frost", "tholin_crust", "medium_thruster", "heavy_thruster", "fusion_torch", "solid_rocket_booster",
                "titanium_rcs", "carbon_heat_shield", "supersonic_drogue_chute", "large_main_chute", "small_landing_strut", "landing_strut", "large_landing_strut",
                "small_side_landing_strut", "medium_side_landing_strut", "large_side_landing_strut", "pressure_hull", "aerogel_panel", "forsterite_ore", "salt_crust", "magnetite_ore", "deuterium_ice", "hydrocarbon_crust", "landing_airbags");
        for (String block : blocks) {
            var table = ResourceKey.create(Registries.LOOT_TABLE, CelestialBodies.id("blocks/" + block));
            if (server.reloadableRegistries().getLootTable(table) == LootTable.EMPTY) missing.add("block loot " + block);
            if (!BuiltInRegistries.BLOCK.containsKey(CelestialBodies.id(block))) missing.add("block " + block);
        }
        for (var kind : Missions.Kind.values()) {
            if (kind != Missions.Kind.METEORITE_CRATER && server.reloadableRegistries().getLootTable(MissionPiece.loot(kind)) == LootTable.EMPTY) missing.add("chest loot " + kind.id);
            if (kind != Missions.Kind.MINING_RIG && !server.registryAccess().registryOrThrow(Registries.STRUCTURE).containsKey(CelestialBodies.id(kind.id))) missing.add("structure " + kind.id);
        }
        for (String structure : List.of("cluster_top", "cluster_middle", "cluster_deep"))
            if (!server.registryAccess().registryOrThrow(Registries.STRUCTURE).containsKey(CelestialBodies.id(structure))) missing.add("structure " + structure);
        for (String set : List.of("old_lander", "buried_habitat", "crushed_lander", "scorched_observatory", "frozen_lander", "cloud_stations", "meteorite_crater", "jupiter_clusters", "saturn_clusters",
                "volcano_lander", "cryobot_station", "field_station", "valhalla_base", "airbag_lander"))
            if (!server.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).containsKey(CelestialBodies.id(set))) missing.add("structure set " + set);
        helper.assertTrue(missing.isEmpty(), "Missing or unreadable: " + missing);
        helper.succeed();
    }

    private record Site(String what, ResourceKey<Level> world, Supplier<Vec3> where, Supplier<? extends Block> ore, int least) {}
    private static List<Site> sites() {
        return List.of(
                new Site("ilmenite in Mare Imbrium's basalt", CelestialBodies.MOON_DIMENSION, () -> MoonGameTests.surfaceAt(29, -22), OresContent.ILMENITE_ORE, 20),
                new Site("perchlorate under the sand of the northern plains of Mars", CelestialBodies.MARS_DIMENSION, () -> MarsGameTests.surfaceAt(45, 60), OresContent.PERCHLORATE_CRUST, 20),
                new Site("metal frost on Maxwell Montes", CelestialBodies.VENUS_DIMENSION, () -> VenusGameTests.surfaceAt(65.2, 4.2), OresContent.METAL_FROST, 12),
                new Site("graphite in Caloris's rock", CelestialBodies.MERCURY_DIMENSION, () -> MercuryGameTests.surfaceAt(24, 170), OresContent.GRAPHITE_ORE, 20),
                new Site("oxygen frost in Rhea's ice", CelestialBodies.RHEA_DIMENSION, () -> IcyMoonsGameTests.surfaceAt(CelestialBodies.RHEA, 10, IcyMoonLandforms.west(80)), OresContent.OXYGEN_FROST, 20),
                new Site("silica frost on Dione's plains", CelestialBodies.DIONE_DIMENSION, () -> IcyMoonsGameTests.surfaceAt(CelestialBodies.DIONE, 0, IcyMoonLandforms.west(90)), OresContent.SILICA_FROST, 12),
                new Site("tholin crust on Iapetus's dark side", CelestialBodies.IAPETUS_DIMENSION, () -> IcyMoonsGameTests.surfaceAt(CelestialBodies.IAPETUS, 20, IcyMoonLandforms.west(90)), OresContent.THOLIN_CRUST, 12),
                new Site("forsterite in the basalt floor of Pillan's caldera", CelestialBodies.IO_DIMENSION,
                        () -> found("Pillan's caldera", JupiterMoonWorldsGameTests.find(JupiterMoonLandforms.IO, -12.3, JupiterMoonLandforms.west(242.3), JupiterMoonLandforms.Region.LAVA_FLOWS, 1.0)), OresContent.FORSTERITE_ORE, 12),
                new Site("salt crust in Thera Macula's broken ice", CelestialBodies.EUROPA_DIMENSION,
                        () -> found("Thera Macula", JupiterMoonWorldsGameTests.find(JupiterMoonLandforms.EUROPA, -46.7, JupiterMoonLandforms.west(181.2), JupiterMoonLandforms.Region.CHAOS, 1.5)), OresContent.SALT_CRUST, 12),
                new Site("magnetite in Galileo Regio's dark ground", CelestialBodies.GANYMEDE_DIMENSION,
                        () -> found("Galileo Regio", JupiterMoonWorldsGameTests.find(JupiterMoonLandforms.GANYMEDE, 35.6, JupiterMoonLandforms.west(137.6), JupiterMoonLandforms.Region.DARK_TERRAIN, 3.0)), OresContent.MAGNETITE_ORE, 20),
                new Site("deuterium ice in Callisto's dirty ice", CelestialBodies.CALLISTO_DIMENSION,
                        () -> found("Callisto's dark plains", JupiterMoonWorldsGameTests.find(JupiterMoonLandforms.CALLISTO, 0, JupiterMoonLandforms.west(200), JupiterMoonLandforms.Region.DARK_PLAINS, 2.0)), OresContent.DEUTERIUM_ICE, 20),
                new Site("hydrocarbon crust on Kraken Mare's west shore", CelestialBodies.TITAN_DIMENSION,
                        () -> found("Kraken Mare's west shore", TitanGameTests.krakenShoreWest()), OresContent.HYDROCARBON_CRUST, 8));
    }
    private static Vec3 found(String what, BlockPos at) {
        if (at == null) throw new IllegalStateException("No place found for " + what);
        return Vec3.atCenterOf(at);
    }
    private static int seafloorSalt(ServerLevel level, BlockPos at) {
        int salt = 0;
        var pos = new BlockPos.MutableBlockPos();
        for (int cx = (at.getX() >> 4) - 1; cx <= (at.getX() >> 4) + 1; cx++) for (int cz = (at.getZ() >> 4) - 1; cz <= (at.getZ() >> 4) + 1; cz++) {
            var chunk = level.getChunk(cx, cz);
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = OreVeins.EUROPA_SEA_FROM; y >= OreVeins.EUROPA_SEA_TO; y--)
                if (chunk.getBlockState(pos.set(x, y, z)).is(OresContent.SALT_CRUST.get())) salt++;
        }
        return salt;
    }
    private static Map<Block, Integer> oresAround(ServerLevel level, BlockPos at, List<BlockPos> frostFound) {
        var found = new LinkedHashMap<Block, Integer>();
        var pos = new BlockPos.MutableBlockPos();
        for (int cx = (at.getX() >> 4) - 1; cx <= (at.getX() >> 4) + 1; cx++) for (int cz = (at.getZ() >> 4) - 1; cz <= (at.getZ() >> 4) + 1; cz++) {
            var chunk = level.getChunk(cx, cz);
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                for (int y = top; y > Math.max(level.getMinBuildHeight(), top - 90); y--) {
                    BlockState state = chunk.getBlockState(pos.set(x, y, z));
                    if (!state.is(SurveyScannerItem.WORLD_ORES)) continue;
                    found.merge(state.getBlock(), 1, Integer::sum);
                    if (frostFound != null && state.is(OresContent.METAL_FROST.get())) frostFound.add(new BlockPos(cx * 16 + x, y, cz * 16 + z));
                }
            }
        }
        return found;
    }
    private static String counts(Map<Block, Integer> found) {
        var text = new StringBuilder();
        found.forEach((block, n) -> text.append(text.isEmpty() ? "" : ", ").append(BuiltInRegistries.BLOCK.getKey(block).getPath()).append(" ").append(n));
        return text.isEmpty() ? "none" : text.toString();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 2400)
    public static void each_world_lays_its_own_ore_in_new_ground_in_either_shape(GameTestHelper helper) {
        PlanetShape before = PlanetShape.current();
        boolean pending = PlanetShape.pending();
        try {
            for (PlanetShape shape : List.of(PlanetShape.CUBE, PlanetShape.ROUND)) {
                PlanetShape.setServer(shape, false);
                for (Site site : sites()) {
                    ServerLevel level = world(helper, site.world());
                    Vec3 where = site.where().get();
                    BlockPos at = BlockPos.containing(where.x, 0, where.z);
                    var frost = new ArrayList<BlockPos>();
                    var found = oresAround(level, at, frost);
                    int own = found.getOrDefault(site.ore().get(), 0), others = found.values().stream().mapToInt(Integer::intValue).sum() - own;
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: ores: %s (%s, %s): %s", site.what(), shape, at.toShortString(), counts(found)));
                    helper.assertTrue(own >= site.least(), "There must be " + site.what() + " (" + shape + ", at " + at.toShortString() + "): " + counts(found));
                    helper.assertTrue(others == 0, "Only " + site.what() + " there, no other world's ore (" + shape + "): " + counts(found));
                    for (BlockPos f : frost) helper.assertTrue(f.getY() >= OreVeins.FROST_LINE, "Metal frost only from the frost line up: one at " + f.toShortString());
                }
                Vec3 plains = VenusGameTests.surfaceAt(22, -35);
                var low = oresAround(world(helper, CelestialBodies.VENUS_DIMENSION), BlockPos.containing(plains.x, 0, plains.z), null);
                helper.assertTrue(low.isEmpty(), "Venus's low plains must have no metal frost (" + shape + "): " + counts(low));
                Vec3 sea = found("Europa's bright plains", JupiterMoonWorldsGameTests.find(JupiterMoonLandforms.EUROPA, 10, JupiterMoonLandforms.west(60), JupiterMoonLandforms.Region.ICE_PLAINS, 3.0));
                int salt = seafloorSalt(world(helper, CelestialBodies.EUROPA_DIMENSION), BlockPos.containing(sea.x, 0, sea.z));
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: ores: salt crust on Europa's sea floor under its plains (%s): %d", shape, salt));
                helper.assertTrue(salt >= 10, "Salt crust must lie on Europa's sea floor (" + shape + "): " + salt);
            }
        } finally {
            PlanetShape.setServer(before, pending);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 2400)
    public static void the_giants_cloud_decks_hold_floating_ore(GameTestHelper helper) {
        boolean natural = helper.getLevel().getServer().getWorldData().worldGenOptions().generateStructures();
        for (var giant : List.of(CelestialBodies.JUPITER_DIMENSION, CelestialBodies.SATURN_DIMENSION)) {
            ServerLevel level = world(helper, giant);
            for (FloatingCluster.Deck deck : FloatingCluster.Deck.values()) {
                BlockPos at = new BlockPos(giant == CelestialBodies.JUPITER_DIMENSION ? 3_000 : 5_000, 0, 1_000 + deck.ordinal() * 400);
                for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++) level.getChunk((at.getX() >> 4) + cx, (at.getZ() >> 4) + cz);
                var source = level.getServer().createCommandSourceStack().withLevel(level).withPosition(Vec3.atCenterOf(at)).withPermission(4).withSuppressedOutput();
                level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "place structure beyondthecosmos:cluster_%s %d %d %d",
                        deck.name().toLowerCase(Locale.ROOT), at.getX(), 0, at.getZ()));
                Block ore = deck == FloatingCluster.Deck.TOP ? OresContent.AMMONIA_ICE.get() : deck == FloatingCluster.Deck.MIDDLE ? OresContent.SULPHUR_CRYSTALS.get() : OresContent.HELIUM3_FROST.get();
                int own = 0, host = 0, lowest = Integer.MAX_VALUE, highest = Integer.MIN_VALUE;
                int mx = (at.getX() & ~15) + 8, mz = (at.getZ() & ~15) + 8;
                var pos = new BlockPos.MutableBlockPos();
                for (int x = mx - 14; x <= mx + 14; x++) for (int z = mz - 14; z <= mz + 14; z++) for (int y = deck.low - 14; y <= deck.high + 14; y++) {
                    BlockState state = level.getBlockState(pos.set(x, y, z));
                    if (state.isAir()) continue;
                    if (state.is(ore)) own++;
                    else host++;
                    lowest = Math.min(lowest, y);
                    highest = Math.max(highest, y);
                }
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: ores: a %s cluster in %s: %d of its ore and %d of its ice, from Y %d to %d",
                        deck, giant.location(), own, host, lowest, highest));
                helper.assertTrue(own > 0 && host > 0, "A cluster of " + deck + " deck ore must float in " + giant.location() + ": " + own + " ore, " + host + " ice");
                helper.assertTrue(lowest >= deck.low - 14 && highest <= deck.high + 14, "It must float within its deck: Y " + lowest + " to " + highest);
            }
            if (natural) {
                int found = 0;
                for (int cx = 96; cx <= 104; cx++) for (int cz = 96; cz <= 104; cz++) for (var section : level.getChunk(cx, cz).getSections())
                    if (!section.hasOnlyAir()) found++;
                helper.assertTrue(found > 0, "In a world that makes structures, clusters must come by themselves in " + giant.location());
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 2400)
    public static void every_lost_mission_builds_with_its_loot_and_log(GameTestHelper helper) {
        record Place(Missions.Kind kind, ResourceKey<Level> world, Supplier<Vec3> where, Supplier<? extends ItemLike> blueprint,
                     Supplier<? extends ItemLike> material) {}
        var places = List.of(
                new Place(Missions.Kind.OLD_LANDER, CelestialBodies.MOON_DIMENSION, () -> MoonGameTests.surfaceAt(30, -20), OresContent.BLUEPRINT_MEDIUM_THRUSTER, OresContent.TITANIUM_INGOT),
                new Place(Missions.Kind.BURIED_HABITAT, CelestialBodies.MARS_DIMENSION, () -> MarsGameTests.surfaceAt(44, 62), OresContent.BLUEPRINT_SOLID_ROCKET_BOOSTER, OresContent.PERCHLORATE),
                new Place(Missions.Kind.CRUSHED_LANDER, CelestialBodies.VENUS_DIMENSION, () -> VenusGameTests.surfaceAt(22, -35), OresContent.BLUEPRINT_PRESSURE_HULL, OresContent.LEAD_INGOT),
                new Place(Missions.Kind.SCORCHED_OBSERVATORY, CelestialBodies.MERCURY_DIMENSION, () -> MercuryGameTests.surfaceAt(25, 168), OresContent.BLUEPRINT_CARBON_HEAT_SHIELD, OresContent.GRAPHITE),
                new Place(Missions.Kind.FROZEN_LANDER, CelestialBodies.RHEA_DIMENSION, () -> IcyMoonsGameTests.surfaceAt(CelestialBodies.RHEA, 12, IcyMoonLandforms.west(82)), null, OresContent.FROZEN_OXYGEN),
                new Place(Missions.Kind.FROZEN_LANDER, CelestialBodies.IAPETUS_DIMENSION, () -> IcyMoonsGameTests.surfaceAt(CelestialBodies.IAPETUS, 18, IcyMoonLandforms.west(92)), null, OresContent.THOLIN),
                new Place(Missions.Kind.CLOUD_STATION, CelestialBodies.JUPITER_DIMENSION, () -> new Vec3(4_000, 0, 4_000), OresContent.BLUEPRINT_FUSION_TORCH, OresContent.HELIUM3),
                new Place(Missions.Kind.VOLCANO_LANDER, CelestialBodies.IO_DIMENSION, () -> found("Io's sulphur plains",
                        JupiterMoonWorldsGameTests.find(JupiterMoonLandforms.IO, 9, JupiterMoonLandforms.west(24), JupiterMoonLandforms.Region.SULPHUR_PLAINS, 2.0)), OresContent.BLUEPRINT_HEAT_LINER, OresContent.FORSTERITE_CERAMIC),
                new Place(Missions.Kind.CRYOBOT_STATION, CelestialBodies.EUROPA_DIMENSION, () -> found("Europa's bright plains",
                        JupiterMoonWorldsGameTests.find(JupiterMoonLandforms.EUROPA, 14, JupiterMoonLandforms.west(64), JupiterMoonLandforms.Region.ICE_PLAINS, 3.0)), OresContent.BLUEPRINT_ELECTROLYSIS_KIT, OresContent.MAGNESIUM_INGOT),
                new Place(Missions.Kind.FIELD_STATION, CelestialBodies.GANYMEDE_DIMENSION, () -> found("Galileo Regio",
                        JupiterMoonWorldsGameTests.find(JupiterMoonLandforms.GANYMEDE, 39, JupiterMoonLandforms.west(141), JupiterMoonLandforms.Region.DARK_TERRAIN, 3.0)), OresContent.BLUEPRINT_MAGNETIC_BOOTS, OresContent.MAGNETIC_IRON_INGOT),
                new Place(Missions.Kind.VALHALLA_BASE, CelestialBodies.CALLISTO_DIMENSION, () -> found("Callisto's dark plains",
                        JupiterMoonWorldsGameTests.find(JupiterMoonLandforms.CALLISTO, 4, JupiterMoonLandforms.west(204), JupiterMoonLandforms.Region.DARK_PLAINS, 2.0)), OresContent.BLUEPRINT_FUSION_PACK, OresContent.DEUTERIUM),
                new Place(Missions.Kind.AIRBAG_LANDER, CelestialBodies.TITAN_DIMENSION, () -> found("Kraken Mare's east shore",
                        TitanGameTests.krakenShoreEast()), OresContent.BLUEPRINT_LANDING_AIRBAGS, OresContent.PLASTIC_SHEET),
                new Place(Missions.Kind.METEORITE_CRATER, CelestialBodies.MARS_DIMENSION, () -> MarsGameTests.surfaceAt(40, 70), null, null));
        LostMission.anywhere = true;
        try {
            for (Place place : places) {
                ServerLevel level = world(helper, place.world());
                Vec3 where = place.where().get();
                BlockPos at = BlockPos.containing(where.x, 0, where.z);
                for (int cx = -2; cx <= 2; cx++) for (int cz = -2; cz <= 2; cz++) level.getChunk((at.getX() >> 4) + cx, (at.getZ() >> 4) + cz);
                var source = level.getServer().createCommandSourceStack().withLevel(level).withPosition(Vec3.atCenterOf(at)).withPermission(4).withSuppressedOutput();
                level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "place structure beyondthecosmos:%s %d %d %d", place.kind().id, at.getX(), 100, at.getZ()));
                int cx0 = (at.getX() & ~15) + 8, cz0 = (at.getZ() & ~15) + 8;
                int built = 0;
                RandomizableContainerBlockEntity chest = null;
                var pos = new BlockPos.MutableBlockPos();
                int yFrom = place.kind() == Missions.Kind.CLOUD_STATION ? place.kind().floatY - 2 : level.getMinBuildHeight() + 10, yTo = place.kind() == Missions.Kind.CLOUD_STATION ? place.kind().floatY + 20 : level.getMaxBuildHeight() - 1;
                for (int x = cx0 - 12; x <= cx0 + 12; x++) for (int z = cz0 - 12; z <= cz0 + 12; z++) {
                    int top = place.kind() == Missions.Kind.CLOUD_STATION ? yTo : Math.min(yTo, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 2);
                    for (int y = Math.max(yFrom, top - 24); y <= top; y++) {
                        BlockState state = level.getBlockState(pos.set(x, y, z));
                        if (isMissionBlock(state)) built++;
                        if (level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity container && MissionPiece.loot(place.kind()).equals(container.getLootTable())) chest = container;
                    }
                }
                System.out.println("COSMOS_TEST: missions: " + place.kind().id + " in " + place.world().location() + " at " + at.toShortString() + ": " + built + " of its blocks, chest " + (chest != null));
                helper.assertTrue(built >= 8, "The " + place.kind().id + " must be built in " + place.world().location() + ": " + built + " of its blocks found");
                if (place.kind() == Missions.Kind.METEORITE_CRATER) continue;
                helper.assertTrue(chest != null, "The " + place.kind().id + " must have its chest, with its loot");
                chest.unpackLootTable(null);
                var items = new ArrayList<ItemStack>();
                for (int slot = 0; slot < chest.getContainerSize(); slot++) if (!chest.getItem(slot).isEmpty()) items.add(chest.getItem(slot));
                String listed = items.stream().map(s -> s.getCount() + " " + BuiltInRegistries.ITEM.getKey(s.getItem()).getPath()).toList().toString();
                System.out.println("COSMOS_TEST: missions: its chest holds " + listed);
                if (place.blueprint() != null) helper.assertTrue(items.stream().anyMatch(s -> s.is(place.blueprint().get().asItem())), "The chest must hold its blueprint: " + listed);
                helper.assertTrue(place.material() == null || items.stream().anyMatch(s -> s.is(place.material().get().asItem())), "The chest must hold its world's material: " + listed);
                helper.assertTrue(items.stream().anyMatch(s -> s.is(Items.WRITTEN_BOOK)), "The chest must hold the mission's log: " + listed);
            }
        } finally {
            LostMission.anywhere = false;
        }
        helper.succeed();
    }
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 2400)
    public static void missions_and_clusters_come_by_themselves_where_worlds_make_structures(GameTestHelper helper) {
        record Check(ResourceKey<Level> world, String set, double least) {}
        var checks = List.of(new Check(CelestialBodies.MOON_DIMENSION, "old_lander", 0.25), new Check(CelestialBodies.MARS_DIMENSION, "buried_habitat", 0.25),
                new Check(CelestialBodies.VENUS_DIMENSION, "crushed_lander", 0.25), new Check(CelestialBodies.MERCURY_DIMENSION, "scorched_observatory", 0.2),
                new Check(CelestialBodies.RHEA_DIMENSION, "frozen_lander", 0.2), new Check(CelestialBodies.DIONE_DIMENSION, "frozen_lander", 0.2),
                new Check(CelestialBodies.IAPETUS_DIMENSION, "frozen_lander", 0.2), new Check(CelestialBodies.JUPITER_DIMENSION, "cloud_stations", 0.99),
                new Check(CelestialBodies.JUPITER_DIMENSION, "jupiter_clusters", 0.99), new Check(CelestialBodies.SATURN_DIMENSION, "saturn_clusters", 0.99),
                new Check(CelestialBodies.SATURN_DIMENSION, "cloud_stations", 0.99), new Check(Level.OVERWORLD, "meteorite_crater", 0.5),
                new Check(CelestialBodies.IO_DIMENSION, "volcano_lander", 0.2), new Check(CelestialBodies.EUROPA_DIMENSION, "cryobot_station", 0.2),
                new Check(CelestialBodies.GANYMEDE_DIMENSION, "field_station", 0.2), new Check(CelestialBodies.CALLISTO_DIMENSION, "valhalla_base", 0.2),
                new Check(CelestialBodies.TITAN_DIMENSION, "airbag_lander", 0.1));
        var sets = helper.getLevel().registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        var failures = new ArrayList<String>();
        for (Check check : checks) {
            ServerLevel level = world(helper, check.world());
            var source = level.getChunkSource();
            var state = source.getGeneratorState();
            var holder = sets.getHolderOrThrow(ResourceKey.create(Registries.STRUCTURE_SET, CelestialBodies.id(check.set())));
            if (check.world() == Level.OVERWORLD && source.getGenerator() instanceof FlatLevelSource) continue;
            helper.assertTrue(state.possibleStructureSets().contains(holder), check.world().location() + " must count " + check.set() + " among its structures");
            var placement = (RandomSpreadStructurePlacement) holder.value().placement();
            int tried = 0, came = 0;
            for (int i = 0; i < 6; i++) for (int j = 0; j < 6; j++) {
                var chunk = placement.getPotentialStructureChunk(state.getLevelSeed(), 50 + (i - 3) * 23 * placement.spacing(), 50 + (j - 3) * 23 * placement.spacing());
                for (var entry : holder.value().structures()) {
                    var structure = entry.structure().value();
                    var start = structure.generate(level.registryAccess(), source.getGenerator(), source.getGenerator().getBiomeSource(), source.randomState(),
                            level.getStructureManager(), state.getLevelSeed(), chunk, 0, level, biome -> structure.biomes().contains(biome));
                    tried++;
                    if (start.isValid()) came++;
                    else if (i == 0 && j < 3) {
                        var heights = new ArrayList<Integer>();
                        for (int[] c : new int[][] {{0, 0}, {16, 0}, {0, 13}, {16, 13}, {8, 7}})
                            heights.add(source.getGenerator().getFirstFreeHeight(chunk.getMiddleBlockX() - 8 + c[0], chunk.getMiddleBlockZ() - 7 + c[1],
                                    Heightmap.Types.WORLD_SURFACE_WG, level, source.randomState()));
                        var biome = source.getGenerator().getBiomeSource().getNoiseBiome(chunk.getMiddleBlockX() >> 2, heights.get(4) >> 2, chunk.getMiddleBlockZ() >> 2,
                                source.randomState().sampler());
                        System.out.println("COSMOS_TEST: by themselves: " + check.set() + " did not come at " + chunk + ": ground " + heights + ", biome "
                                + biome.unwrapKey().map(k -> k.location().toString()).orElse("?"));
                    }
                    break;
                }
            }
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: by themselves: %s in %s: %d of %d places their spread picks", check.set(), check.world().location(), came, tried));
            if (came < check.least() * tried) failures.add(check.set() + " in " + check.world().location() + ": " + came + " of " + tried);
        }
        helper.assertTrue(failures.isEmpty(), "Each mission and cluster must come by itself at most places its spread picks: " + failures);
        helper.succeed();
    }

    private static boolean isMissionBlock(BlockState state) {
        return state.is(Blocks.IRON_BLOCK) || state.is(Blocks.YELLOW_CONCRETE) || state.is(Blocks.LIGHT_GRAY_CONCRETE) || state.is(Blocks.WHITE_CONCRETE)
                || state.is(Blocks.LIGHT_BLUE_CONCRETE) || state.is(Blocks.WHITE_WOOL) || state.is(Blocks.ORANGE_WOOL) || state.is(Blocks.SMOOTH_STONE)
                || state.is(Blocks.POLISHED_BLACKSTONE) || state.is(Blocks.CHEST) || state.is(Blocks.IRON_BARS) || state.is(Blocks.IRON_TRAPDOOR)
                || state.is(OresContent.METEORIC_IRON.get()) || state.is(Blocks.DAYLIGHT_DETECTOR) || state.is(Blocks.GLASS) || state.is(Blocks.BLACKSTONE);
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void belt_metal_rocks_hold_iridium_and_some_carry_a_mining_rig(GameTestHelper helper) {
        int metal = 0, iridium = 0, rigged = 0;
        Rock withRig = null;
        for (int index = 0; index < 64_000 && (metal < 4 || withRig == null); index++) {
            if (Belt.size(index) < Rock.RIG_SIZE || Belt.size(index) > 120) continue;
            Rock rock = Rock.of(index);
            if (rock.rig != null) { rigged++; if (withRig == null) withRig = rock; }
            if (rock.kind != Belt.Kind.METAL || metal >= 4) continue;
            metal++;
            int r = (int) rock.farthest;
            for (int x = -r; x <= r; x += 2) for (int y = -r; y <= r; y += 2) for (int z = -r; z <= r; z += 2)
                if (rock.blockAt(x, y, z).is(OresContent.IRIDIUM_ORE.get())) iridium++;
        }
        System.out.println("COSMOS_TEST: belt: " + metal + " metal rocks sampled hold " + iridium + " iridium (every 8th block looked at); " + rigged + " rigged rocks met");
        helper.assertTrue(metal > 0 && iridium > 0, "The belt's metal rocks must hold iridium: " + iridium + " in " + metal);
        helper.assertTrue(withRig != null, "Some of the belt's bigger rocks must carry a mining rig");
        var chests = withRig.rigChests();
        helper.assertTrue(!chests.isEmpty(), "A rig must have its chest");
        int[] c = chests.get(0);
        var biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        var section = new LevelChunkSection(new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES),
                new PalettedContainer<>(biomes.asHolderIdMap(), biomes.getHolderOrThrow(Biomes.PLAINS), PalettedContainer.Strategy.SECTION_BIOMES));
        int x0 = Math.floorDiv(c[0], 16) * 16, y0 = Math.floorDiv(c[1], 16) * 16, z0 = Math.floorDiv(c[2], 16) * 16;
        withRig.fill(section, x0, y0, z0);
        BlockState there = section.getBlockState(c[0] - x0, c[1] - y0, c[2] - z0);
        helper.assertTrue(there.is(Blocks.CHEST), "The rig's chest must be among the rock's blocks as made: " + there);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void the_bigger_engines_push_harder_and_take_more_heat(GameTestHelper helper) {
        double basic = ((ThrusterBlock) RocketryContent.BASIC_THRUSTER.get()).maxThrust();
        double medium = ((ThrusterBlock) RocketryContent.MEDIUM_THRUSTER.get()).maxThrust(), heavy = ((ThrusterBlock) RocketryContent.HEAVY_THRUSTER.get()).maxThrust(),
                fusion = ((ThrusterBlock) RocketryContent.FUSION_TORCH.get()).maxThrust();
        helper.assertTrue(medium == 4 * basic && heavy == 12 * basic && fusion == 30 * basic, "The medium, heavy and fusion engines must push 4, 12 and 30 times the basic: "
                + medium + ", " + heavy + ", " + fusion + " against " + basic);
        helper.assertTrue(BlockHeat.limit(RocketryContent.HEAVY_THRUSTER.get().defaultBlockState()) > BlockHeat.ENGINE
                && BlockHeat.limit(RocketryContent.FUSION_TORCH.get().defaultBlockState()) > BlockHeat.limit(RocketryContent.HEAVY_THRUSTER.get().defaultBlockState())
                && BlockHeat.limit(RocketryContent.MEDIUM_THRUSTER.get().defaultBlockState()) == BlockHeat.ENGINE,
                "The superalloy engines must take more heat than the others, the torch the most");
        helper.assertTrue(((ThrusterBlock) RocketryContent.HEAVY_THRUSTER.get()).nozzleOut() > ((ThrusterBlock) RocketryContent.MEDIUM_THRUSTER.get()).nozzleOut(),
                "The heavy engine's plume must start farther out, past its longer bell");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 1000)
    public static void a_solid_booster_burns_full_till_spent_and_cannot_be_shut_off(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos panelAt = helper.absolutePos(new BlockPos(1, 2, 1)), boosterAt = helper.absolutePos(new BlockPos(3, 2, 1));
        level.setBlockAndUpdate(panelAt, RocketryContent.CONTROL_PANEL.get().defaultBlockState().setValue(ControlPanelBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(boosterAt, RocketryContent.SOLID_ROCKET_BOOSTER.get().defaultBlockState().setValue(ThrusterBlock.FACING, Direction.DOWN));
        var panel = (ControlPanelBlockEntity) level.getBlockEntity(panelAt);
        var booster = (ThrusterBlockEntity) level.getBlockEntity(boosterAt);
        helper.assertTrue(level.getBlockState(boosterAt).getValue(SolidBoosterBlock.FUEL) == SolidBoosterBlock.QUARTERS, "A booster must be made full");
        long[] lit = new long[1];
        helper.startSequence()
                .thenExecuteAfter(2, () -> {
                    booster.pair(panel.network());
                    panel.setControls(0.1f, true);
                })
                .thenExecuteAfter(12, () -> {
                    helper.assertTrue(booster.lit() && booster.power() > 0.99f, "Lit by a throttle only a tenth open, a booster must burn at full push: " + booster.power());
                    lit[0] = level.getGameTime();
                    panel.setControls(0, false);
                })
                .thenExecuteAfter(40, () -> helper.assertTrue(booster.power() > 0.99f, "A booster must not be shut off by cutting the throttle: " + booster.power()))
                .thenExecuteAfter(SolidBoosterBlock.BURN_TICKS, () -> {
                    BlockState state = level.getBlockState(boosterAt);
                    helper.assertTrue(state.getValue(SolidBoosterBlock.FUEL) == 0 && !booster.lit() && booster.power() < 0.01f && !state.getValue(ThrusterBlock.BURNING),
                            "Burned through, a booster must be spent and out: fill " + state.getValue(SolidBoosterBlock.FUEL) + ", power " + booster.power());
                    var player = helper.makeMockPlayer(GameType.SURVIVAL);
                    var stack = new ItemStack(OresContent.PERCHLORATE.get(), 3);
                    player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                    state.useItemOn(stack, level, player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(boosterAt), Direction.UP, boosterAt, false));
                    helper.assertTrue(level.getBlockState(boosterAt).getValue(SolidBoosterBlock.FUEL) == 1 && stack.getCount() == 2, "Perchlorate must fill a booster a quarter a time");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void the_titanium_rcs_carbon_shield_and_carbon_chutes_do_more(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos rcsAt = helper.absolutePos(new BlockPos(1, 2, 1));
        level.setBlockAndUpdate(rcsAt, RocketryContent.TITANIUM_RCS.get().defaultBlockState());
        var rcs = (RcsThrusterBlockEntity) level.getBlockEntity(rcsAt);
        helper.assertTrue(rcs.nozzleThrust() == 2 * RcsThrusterBlockEntity.NOZZLE_THRUST, "The titanium RCS must push twice as hard from each nozzle: " + rcs.nozzleThrust());
        BlockState carbon = RocketryContent.CARBON_HEAT_SHIELD.get().defaultBlockState(), plain = RocketryContent.HEAT_SHIELD.get().defaultBlockState();
        helper.assertTrue(BlockHeat.limit(carbon) > BlockHeat.limit(plain) && BlockHeat.limit(carbon.setValue(HeatShieldBlock.ABLATOR, 0)) > BlockHeat.limit(plain.setValue(HeatShieldBlock.ABLATOR, 0)),
                "The carbon shield must take more heat than the plain one, whole or burned through");
        helper.assertTrue(CarbonHeatShieldBlock.ablation(carbon) == 0.5 && CarbonHeatShieldBlock.ablation(plain) == 1, "The carbon shield's ablator must burn away at half the rate");
        helper.assertTrue(Crush.limit(carbon) == Crush.limit(plain), "Crushed as deep as the plain shield");
        helper.assertTrue(ParachuteBlock.Kind.LARGE_MAIN.area == 3 * ParachuteBlock.Kind.MAIN.area && ParachuteBlock.Kind.LARGE_MAIN.main(),
                "The large main must drag three times as hard as the main, and open as a main");
        helper.assertTrue(ParachuteBlock.Kind.SUPERSONIC_DROGUE.machMax > ParachuteBlock.Kind.DROGUE.machMax && !ParachuteBlock.Kind.SUPERSONIC_DROGUE.main(),
                "The supersonic drogue must open faster than the drogue, as a drogue");
        helper.assertTrue(Crush.limit(RocketryContent.PRESSURE_HULL.get().defaultBlockState()) > Crush.limit(Blocks.IRON_BLOCK.defaultBlockState())
                && Crush.limit(RocketryContent.PRESSURE_HULL.get().defaultBlockState()) < Crush.most(CelestialBodies.JUPITER_DIMENSION),
                "Pressure hull must be crushed deeper than iron, and still before the giant's bottom");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void suit_tanks_candles_and_resin_do_what_they_say(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "ores-suit"));
        player.getInventory().clearContent();
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(SuitContent.TORSO.get()));
        ItemStack torso = Suit.torso(player);
        Suit.oxygen(torso, 1_000);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(OresContent.TITANIUM_TANKS.get()));
        OresContent.TITANIUM_TANKS.get().use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(Suit.tanks(torso) == 1 && Suit.oxygenFull(torso) == Suit.TITANIUM_OXYGEN && Suit.oxygen(torso) == 1_000
                && player.getMainHandItem().isEmpty(), "Titanium tanks must be fitted (used up), the suit holding twice as much and keeping what it had: tanks "
                + Suit.tanks(torso) + ", " + Suit.oxygen(torso) + " of " + Suit.oxygenFull(torso));
        Suit.oxygen(torso, 999_999);
        helper.assertTrue(Suit.oxygen(torso) == Suit.TITANIUM_OXYGEN, "Titanium tanks must hold no more than an hour: " + Suit.oxygen(torso));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(OresContent.CRYOGENIC_TANKS.get()));
        OresContent.CRYOGENIC_TANKS.get().use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(Suit.tanks(torso) == 2 && Suit.propellantFull(torso) == Suit.CRYOGENIC_PROPELLANT, "Cryogenic tanks must be fitted: " + Suit.tanks(torso));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(OresContent.TITANIUM_TANKS.get()));
        OresContent.TITANIUM_TANKS.get().use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(Suit.tanks(torso) == 2 && !player.getMainHandItem().isEmpty(), "Smaller tanks must not replace bigger ones");
        Suit.oxygen(torso, 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(OresContent.OXYGEN_CANDLE.get(), 2));
        OresContent.OXYGEN_CANDLE.get().use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(Suit.oxygen(torso) == 12_000 && player.getMainHandItem().getCount() == 1, "A candle must give the suit ten minutes of oxygen: " + Suit.oxygen(torso));
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        ItemStack spare = new ItemStack(SuitContent.OXYGEN_TANK.get());
        Suit.oxygen(spare, 0);
        player.getInventory().setItem(5, spare);
        OresContent.OXYGEN_CANDLE.get().use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(Suit.oxygen(player.getInventory().getItem(5)) == 12_000, "Without a suit worn, a candle must fill a spare tank: " + Suit.oxygen(player.getInventory().getItem(5)));
        for (var shield : List.of(RocketryContent.HEAT_SHIELD.get(), RocketryContent.CARBON_HEAT_SHIELD.get())) {
            BlockPos at = helper.absolutePos(new BlockPos(2, 2, 2));
            level.setBlockAndUpdate(at, shield.defaultBlockState().setValue(HeatShieldBlock.ABLATOR, 0));
            var resin = new ItemStack(OresContent.THOLIN_RESIN.get(), 2);
            player.setItemInHand(InteractionHand.MAIN_HAND, resin);
            resin.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
            helper.assertTrue(level.getBlockState(at).getValue(HeatShieldBlock.ABLATOR) == HeatShieldBlock.FULL && resin.getCount() == 1,
                    "Resin must lay fresh ablator on a burned-through " + BuiltInRegistries.BLOCK.getKey(shield).getPath());
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void the_moons_suit_parts_do_what_they_say(GameTestHelper helper) {
        var level = helper.getLevel();
        var husk = EntityType.HUSK.create(level);
        helper.assertTrue(husk != null, "A husk must be made");
        husk.setNoAi(true);
        Vec3 huskAt = helper.absoluteVec(new Vec3(1.5, 2, 1.5));
        husk.moveTo(huskAt.x, huskAt.y, huskAt.z, 0, 0);
        level.addFreshEntity(husk);
        husk.setItemSlot(EquipmentSlot.HEAD, new ItemStack(SuitContent.HELMET.get()));
        husk.setItemSlot(EquipmentSlot.CHEST, new ItemStack(SuitContent.TORSO.get()));
        husk.setItemSlot(EquipmentSlot.LEGS, new ItemStack(SuitContent.LEGS.get()));
        husk.setItemSlot(EquipmentSlot.FEET, new ItemStack(SuitContent.MAGNETIC_BOOTS.get()));
        helper.assertTrue(Suit.sealed(husk) && Suit.magnetic(husk), "The magnetic boots must be the suit's boots: air-tight with them on");
        float[] lost = new float[3];
        for (int k = 0; k < 3; k++) {
            if (k == 1) Suit.torso(husk).set(SuitContent.HEAT_LINER.get(), true);
            if (k == 2) husk.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            husk.setHealth(husk.getMaxHealth());
            husk.invulnerableTime = 0;
            husk.hurt(level.damageSources().lava(), 8);
            lost[k] = husk.getMaxHealth() - husk.getHealth();
        }
        husk.discard();
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: lava's hurt in the whole suit: %.2f, with the heat liner %.2f, the liner with the helmet off %.2f", lost[0], lost[1], lost[2]));
        helper.assertTrue(lost[0] > 0 && lost[1] > 0 && lost[1] <= lost[0] * 0.4, "The heat liner must take most of lava's hurt: " + lost[1] + " against " + lost[0]);
        helper.assertTrue(lost[2] > lost[1] * 2, "Only in the whole suit: with the helmet off the lava hurts as before: " + lost[2]);
        var player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "moon-parts"));
        player.getInventory().clearContent();
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(SuitContent.TORSO.get()));
        ItemStack torso = Suit.torso(player);
        Suit.oxygen(torso, 100);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(OresContent.ELECTROLYSIS_KIT.get()));
        OresContent.ELECTROLYSIS_KIT.get().use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(Suit.oxygen(torso) == 100, "Without water the kit must do nothing: " + Suit.oxygen(torso));
        player.getCooldowns().removeCooldown(OresContent.ELECTROLYSIS_KIT.get());
        player.getInventory().setItem(7, new ItemStack(Items.WATER_BUCKET));
        OresContent.ELECTROLYSIS_KIT.get().use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(Suit.oxygen(torso) == Suit.oxygenFull(torso) && player.getInventory().getItem(7).is(Items.BUCKET) && player.getMainHandItem().is(OresContent.ELECTROLYSIS_KIT.get()),
                "A bucket of water must fill the suit with oxygen and be left empty, the kit kept: " + Suit.oxygen(torso) + " of " + Suit.oxygenFull(torso) + ", slot 7 " + player.getInventory().getItem(7));
        int before = Suit.propellantFull(torso);
        Suit.propellant(torso, 50);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(OresContent.FUSION_PACK.get()));
        OresContent.FUSION_PACK.get().use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(Suit.fusion(torso) && Suit.propellantFull(torso) == before * Suit.FUSION_TIMES && Suit.propellant(torso) == 50 && player.getMainHandItem().isEmpty(),
                "A fusion pack must be fitted (used up), the propellant held three times as much, what was there kept: " + Suit.propellantFull(torso) + " (" + before + " before)");
        torso.set(SuitContent.TANKS.get(), 2);
        helper.assertTrue(Suit.propellantFull(torso) == Suit.CRYOGENIC_PROPELLANT * Suit.FUSION_TIMES, "Over cryogenic tanks too: " + Suit.propellantFull(torso));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(OresContent.FUSION_PACK.get()));
        OresContent.FUSION_PACK.get().use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(!player.getMainHandItem().isEmpty(), "A second fusion pack must not be fitted");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(OresContent.HEAT_LINER.get()));
        OresContent.HEAT_LINER.get().use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(Suit.lined(torso) && player.getMainHandItem().isEmpty(), "The heat liner must be fitted to the torso (used up)");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void a_blueprint_stays_when_its_part_is_made_and_can_be_copied(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bench = WorkbenchGameTests.bench(helper, new BlockPos(2, 1, 2), Direction.NORTH);
        var maker = WorkbenchGameTests.maker(helper, bench, "ores-blueprint");
        var inventory = maker.getInventory();
        var thruster = CelestialBodies.id("medium_thruster");
        var recipe = (WorkbenchRecipe) level.getServer().getRecipeManager().byKey(thruster).orElseThrow().value();
        var blueprint = OresContent.BLUEPRINT_MEDIUM_THRUSTER.get();
        inventory.add(new ItemStack(OresContent.TITANIUM_INGOT.get(), 5));
        inventory.add(new ItemStack(RocketryContent.BASIC_THRUSTER_ITEM.get()));
        helper.assertTrue(!Workbench.shown(maker, recipe), "Without its blueprint the medium thruster must not show in the parts list");
        helper.assertTrue(Workbench.make(maker, bench, thruster, false) == Workbench.Result.NO_BLUEPRINT
                && WorkbenchGameTests.count(inventory, OresContent.TITANIUM_INGOT.get()) == 5, "Without its blueprint the part must not be made, nothing taken");
        inventory.add(new ItemStack(blueprint));
        helper.assertTrue(Workbench.shown(maker, recipe), "With its blueprint the medium thruster must show");
        helper.assertTrue(Workbench.make(maker, bench, thruster, false) == Workbench.Result.MADE,
                "Titanium, a basic thruster and the blueprint must make a medium thruster");
        helper.assertTrue(WorkbenchGameTests.count(inventory, RocketryContent.MEDIUM_THRUSTER_ITEM.get()) == 1 && WorkbenchGameTests.count(inventory, OresContent.TITANIUM_INGOT.get()) == 0
                && WorkbenchGameTests.count(inventory, RocketryContent.BASIC_THRUSTER_ITEM.get()) == 0 && WorkbenchGameTests.count(inventory, blueprint) == 1,
                "The medium thruster must be made of the titanium and the basic thruster, the blueprint kept");
        inventory.add(new ItemStack(Items.PAPER));
        inventory.add(new ItemStack(Items.INK_SAC));
        helper.assertTrue(Workbench.make(maker, bench, CelestialBodies.id("blueprint_medium_thruster_copy"), false) == Workbench.Result.MADE
                && WorkbenchGameTests.count(inventory, blueprint) == 2 && WorkbenchGameTests.count(inventory, Items.PAPER) == 0 && WorkbenchGameTests.count(inventory, Items.INK_SAC) == 0,
                "A blueprint must copy into two, of the paper and the ink sac");
        WorkbenchGameTests.gone(helper, maker);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 1200)
    public static void the_survey_scanner_points_to_the_nearest_mission_and_lists_the_ores(GameTestHelper helper) {
        ServerLevel moon = world(helper, CelestialBodies.MOON_DIMENSION);
        Vec3 site = MoonGameTests.surfaceAt(-20, 30);
        BlockPos at = BlockPos.containing(site.x, 0, site.z);
        for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++) moon.getChunk((at.getX() >> 4) + cx, (at.getZ() >> 4) + cz);
        int top = moon.getHeight(Heightmap.Types.WORLD_SURFACE, at.getX(), at.getZ());
        BlockPos standing = new BlockPos(at.getX(), top, at.getZ());
        for (int k = 0; k < 5; k++) moon.setBlockAndUpdate(standing.offset(3, -2, k), OresContent.ILMENITE_ORE.get().defaultBlockState());
        var lines = SurveyScannerItem.scan(moon, standing);
        String said = lines.stream().map(line -> line.getString()).toList().toString();
        System.out.println("COSMOS_TEST: scanner on the Moon at " + standing.toShortString() + ": " + said);
        boolean natural = moon.getServer().getWorldData().worldGenOptions().generateStructures();
        String wanted = natural ? "message.beyondthecosmos.scanner.mission" : "message.beyondthecosmos.scanner.no_mission";
        helper.assertTrue(lines.stream().anyMatch(line -> line.getContents() instanceof TranslatableContents t
                && t.getKey().equals(wanted)), (natural ? "The scanner must point to a lost mission on the Moon: " : "In a world making no structures the scanner must say so: ") + said);
        helper.assertTrue(said.contains("Ilmenite") || lines.stream().anyMatch(line -> line.getContents() instanceof TranslatableContents t
                && t.getKey().equals("message.beyondthecosmos.scanner.ore")), "The scanner must list the ilmenite round it: " + said);
        helper.succeed();
    }

    private OresGameTests() {}
}
