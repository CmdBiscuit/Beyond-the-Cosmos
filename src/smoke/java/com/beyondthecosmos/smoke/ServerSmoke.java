package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.ores.OreVeins;
import com.beyondthecosmos.ores.OresContent;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.SpaceEnvironment;
import com.beyondthecosmos.space.SpaceTravel;
import com.beyondthecosmos.spacecraft.SpacecraftContent;
import com.beyondthecosmos.world.CosmosContent;
import com.beyondthecosmos.world.MarsGeography;
import com.beyondthecosmos.world.MercuryGeography;
import com.beyondthecosmos.world.VenusGeography;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Dedicated-server check: on a real server. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.DEDICATED_SERVER)
public final class ServerSmoke {
    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        if (!Boolean.getBoolean("beyondthecosmos.serverSmoke")) return;
        MinecraftServer server = event.getServer();
        int checks = 0;
        try {
            var mars = server.getLevel(CelestialBodies.MARS_DIMENSION);
            require(mars != null, "Mars must exist on a dedicated server");
            checks++;
            double[][] sites = {{42, 118}, {19, -126}, {-11, -70}, {86, 20}};
            for (double[] site : sites) {
                Vec3 at = MarsGameTests.surfaceAt(site[0], site[1]);
                var pos = BlockPos.containing(at);
                mars.getChunk(pos);
                int ground = mars.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
                var column = MarsGeography.at(pos.getX(), pos.getZ());
                var top = mars.getBlockState(new BlockPos(pos.getX(), ground - 1, pos.getZ()));
                System.out.println("COSMOS_SERVER_SMOKE: Mars " + site[0] + "," + site[1] + " ground " + ground + " mapped " + column.height() + " " + column.region() + " top " + top.getBlock());
                require(Math.abs(ground - column.height()) < 3, "Mars ground must follow its map");
                boolean icy = top.is(Blocks.SNOW_BLOCK) || top.is(Blocks.PACKED_ICE);
                boolean martian = top.is(CosmosContent.MARTIAN_SAND.get()) || top.is(CosmosContent.MARTIAN_STONE.get());
                require(column.region() == MarsGeography.Region.POLAR ? icy : martian, "Wrong Mars surface: " + top);
                checks += 2;
            }
            var body = CelestialBodies.MARS;
            Vec3 site = MarsGameTests.surfaceAt(42, 118);
            var stand = EntityType.ARMOR_STAND.create(mars);
            stand.moveTo(site.x, body.exitAltitude(), site.z, 0, 0);
            stand.setNoGravity(true);
            mars.addFreshEntity(stand);
            SpaceEnvironment.update(stand);
            require(Math.abs(stand.getAttributeValue(Attributes.GRAVITY) - stand.getAttributeBaseValue(Attributes.GRAVITY) * CelestialBodies.MARS_GRAVITY) < 1.0E-8, "Mars gravity must be 0.38 g");
            Entity current = SpaceTravel.launch(stand, body);
            require(current != null && current.level().dimension().equals(CelestialBodies.SPACE), "Mars launch failed");
            current = SpaceTravel.land(current, body);
            require(current != null && current.level().dimension().equals(CelestialBodies.MARS_DIMENSION)
                    && Math.abs(current.getX() - site.x) < 1.0E-6, "Mars landing failed");
            current.discard();
            checks += 3;
            var craft = SpacecraftContent.PATHFINDER.get().create(mars);
            craft.moveTo(site.x, 200, site.z, 0, 0);
            require(mars.addFreshEntity(craft), "The Pathfinder must spawn on Mars");
            craft.discard();
            checks++;
            checks += venus(server);
            checks += mercury(server);
            System.out.println("COSMOS_SERVER_SMOKE: PASS - " + checks + " checks on a dedicated server");
        } catch (Throwable failure) {
            System.out.println("COSMOS_SERVER_SMOKE: FAIL - " + failure);
            failure.printStackTrace(System.out);
        }
        server.halt(false);
    }
    private static int venus(MinecraftServer server) {
        int checks = 0;
        var venus = server.getLevel(CelestialBodies.VENUS_DIMENSION);
        require(venus != null, "Venus must exist on a dedicated server");
        checks++;
        for (int i = 0; i < VenusGameTests.SITES.length; i++) {
            double[] site = VenusGameTests.SITES[i];
            var pos = BlockPos.containing(VenusGameTests.surfaceAt(site[0], site[1]));
            venus.getChunk(pos);
            int ground = venus.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
            var column = VenusGeography.at(pos.getX(), pos.getZ());
            var top = venus.getBlockState(new BlockPos(pos.getX(), ground - 1, pos.getZ()));
            System.out.println("COSMOS_SERVER_SMOKE: Venus " + site[0] + "," + site[1] + " ground " + ground + " mapped " + column.height() + " " + column.region() + " top " + top.getBlock());
            require(Math.abs(ground - column.height()) < 3, "Venus ground must follow its map");
            boolean frost = top.is(OresContent.METAL_FROST.get()) && ground - 1 >= OreVeins.FROST_LINE;
            require(column.region() == VenusGameTests.SITE_REGIONS[i] && (VenusGameTests.rightTop(column.region(), top) || frost), "Wrong Venus surface: " + top);
            checks += 2;
        }
        var body = CelestialBodies.VENUS;
        Vec3 site = VenusGameTests.surfaceAt(22, -35);
        var stand = EntityType.ARMOR_STAND.create(venus);
        stand.moveTo(site.x, body.exitAltitude(), site.z, 0, 0);
        stand.setNoGravity(true);
        venus.addFreshEntity(stand);
        SpaceEnvironment.update(stand);
        require(Math.abs(stand.getAttributeValue(Attributes.GRAVITY) - stand.getAttributeBaseValue(Attributes.GRAVITY) * CelestialBodies.VENUS_GRAVITY) < 1.0E-8, "Venus gravity must be 0.9 g");
        Entity current = SpaceTravel.launch(stand, body);
        require(current != null && current.level().dimension().equals(CelestialBodies.SPACE), "Venus launch failed");
        current = SpaceTravel.land(current, body);
        require(current != null && current.level().dimension().equals(CelestialBodies.VENUS_DIMENSION)
                && Math.abs(current.getX() - site.x) < 1.0E-6, "Venus landing failed");
        current.discard();
        checks += 3;
        var craft = SpacecraftContent.PATHFINDER.get().create(venus);
        craft.moveTo(site.x, 200, site.z, 0, 0);
        require(venus.addFreshEntity(craft), "The Pathfinder must spawn on Venus");
        craft.discard();
        return checks + 1;
    }
    private static int mercury(MinecraftServer server) {
        int checks = 0;
        var mercury = server.getLevel(CelestialBodies.MERCURY_DIMENSION);
        require(mercury != null, "Mercury must exist on a dedicated server");
        checks++;
        for (int i = 0; i < MercuryGameTests.SITES.length; i++) {
            double[] site = MercuryGameTests.SITES[i];
            var pos = BlockPos.containing(MercuryGameTests.surfaceAt(site[0], site[1]));
            mercury.getChunk(pos);
            int ground = mercury.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
            var column = MercuryGeography.at(pos.getX(), pos.getZ());
            var top = mercury.getBlockState(new BlockPos(pos.getX(), ground - 1, pos.getZ()));
            System.out.println("COSMOS_SERVER_SMOKE: Mercury " + site[0] + "," + site[1] + " ground " + ground + " mapped " + column.height() + " " + column.region() + " top " + top.getBlock());
            require(Math.abs(ground - column.height()) < 3, "Mercury ground must follow its map");
            require(column.region() == MercuryGameTests.SITE_REGIONS[i] && MercuryGameTests.rightTop(column.region(), top), "Wrong Mercury surface: " + top);
            checks += 2;
        }
        var body = CelestialBodies.MERCURY;
        Vec3 site = MercuryGameTests.surfaceAt(24, 170);
        var stand = EntityType.ARMOR_STAND.create(mercury);
        stand.moveTo(site.x, body.exitAltitude(), site.z, 0, 0);
        stand.setNoGravity(true);
        mercury.addFreshEntity(stand);
        SpaceEnvironment.update(stand);
        require(Math.abs(stand.getAttributeValue(Attributes.GRAVITY) - stand.getAttributeBaseValue(Attributes.GRAVITY) * CelestialBodies.MERCURY_GRAVITY) < 1.0E-8, "Mercury gravity must be 0.38 g");
        Entity current = SpaceTravel.launch(stand, body);
        require(current != null && current.level().dimension().equals(CelestialBodies.SPACE), "Mercury launch failed");
        current = SpaceTravel.land(current, body);
        require(current != null && current.level().dimension().equals(CelestialBodies.MERCURY_DIMENSION)
                && Math.abs(current.getX() - site.x) < 1.0E-6, "Mercury landing failed");
        current.discard();
        checks += 3;
        var craft = SpacecraftContent.PATHFINDER.get().create(mercury);
        craft.moveTo(site.x, 120, site.z, 0, 0);
        require(mercury.addFreshEntity(craft), "The Pathfinder must spawn on Mercury");
        craft.discard();
        return checks + 1;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    private ServerSmoke() {}
}
