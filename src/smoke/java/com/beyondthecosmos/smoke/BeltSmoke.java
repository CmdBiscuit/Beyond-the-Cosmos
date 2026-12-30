package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.map.BeltTracking;
import com.beyondthecosmos.client.map.MapWorld;
import com.beyondthecosmos.client.map.OrbitMapScreen;
import com.beyondthecosmos.client.space.BeltSky;
import com.beyondthecosmos.client.space.PackSkyLayer;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.space.Belt;
import com.beyondthecosmos.space.BeltOrbit;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CosmosCommand;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.RockBlocks;
import com.beyondthecosmos.space.RockPull;
import com.beyondthecosmos.space.RockSlots;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.sable.CraftCrash;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;

final class BeltSmoke {
    private static int step = -1, ticks, phase;
    private static final List<String> FAILURES = new ArrayList<>();
    private static volatile double[] facts;
    private static volatile boolean ran;
    private static double[] seenAt;
    private static volatile int rock = -1;
    private static volatile Vec3 middle;
    private static volatile int top = Integer.MIN_VALUE;
    private static double stoodAt, jumpFrom, highest, walkedFrom;
    private static int landedAt;
    private static int crashesBefore;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (step < 0) {
            if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next();
            CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            return false;
        }
        switch (step) {
            case 0, 1, 2, 3 -> view(game, CelestialBodies.BELT_WORLDS.get(step));
            case 4 -> night(game);
            case 5 -> far(game);
            case 6 -> near(game);
            case 7 -> land(game);
            case 8 -> walk(game);
            case 9 -> jump(game);
            case 10 -> mine(game);
            case 11 -> crash(game, 120, true);
            case 12 -> crash(game, 6, false);
            case 13 -> map(game);
            default -> { return finish(game); }
        }
        return false;
    }

    private static void view(Minecraft game, CelestialBody world) {
        String command = "cosmos view " + world.id();
        if (ticks == 1) {
            ran = false;
            facts = null;
            seenAt = null;
            CosmosClientSmoke.server(player -> {
                player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(2), command);
                ran = true;
            });
            return;
        }
        if (phase == 0) {
            if (ran && ticks > 30 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) {
                phase = 1;
                ticks = 100;
                if (PackSkyLayer.edition()) CosmosClientSmoke.server(player -> {
                    double time = player.level().getGameTime();
                    Vec3 centre = world.center(time);
                    CosmosClientSmoke.lookTrue(player, centre.add(shoulder(sunFrom(centre, time)).scale(CosmosCommand.RADII * world.halfSize())), centre);
                });
            }
            CosmosClientSmoke.require(ticks < 900, "/" + command + ": the player never got into space");
            return;
        }
        if (ticks == 160) CosmosClientSmoke.server(player -> {
            long time = player.level().getGameTime();
            Vec3 place = SpaceFrame.toTrue(player.position(), time);
            var slot = SpaceFrame.at(player.position());
            facts = new double[] {place.distanceTo(world.center(time)), slot.follows() == world ? 1 : 0, Gravity.ruler(place, time).body() == world ? 1 : 0,
                    Gravity.surfaceGravity(world) / 11.0, Gravity.far(world, time)};
        });
        if (ticks == 165) CosmosClientSmoke.capture("belt-view-" + world.id() + ".png");
        if (ticks > 165 && seenAt == null && !CosmosClientSmoke.capturing()) seenAt = onScreen(game, world.center(game.level.getGameTime()), world.halfSize());
        if (ticks >= 185 && facts != null) {
            BufferedImage image = shot(game, "belt-view-" + world.id() + ".png");
            if (image == null) return;
            double[] f = facts;
            double radii = f[0] / world.halfSize();
            double offX = seenAt == null ? Double.NaN : (seenAt[0] - image.getWidth() / 2.0) / image.getWidth(), offY = seenAt == null ? Double.NaN : (seenAt[1] - image.getHeight() / 2.0) / image.getHeight();
            double lit = seenAt == null ? 0 : mean(image, image.getWidth() / 2.0, image.getHeight() / 2.0, Math.max(4, seenAt[2] * 0.3));
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: belt: %s from space: %.3f half widths from its middle (%.0f blocks; %.0f across), in its own slot %s, its pull ruling %s, %.4f g at its ground, its reach %.0f; %.0f px in radius, %.3f, %.3f of the view off its middle, %.1f bright (of 255)",
                    world.id(), radii, f[0], 2 * world.halfSize(), f[1] > 0 ? "yes" : "no", f[2] > 0 ? "yes" : "no", f[3], f[4], seenAt == null ? Double.NaN : seenAt[2], offX, offY, lit));
            if (!(Math.abs(radii - CosmosCommand.RADII) < 0.05)) fail(world.id() + ": /cosmos view must put the player " + CosmosCommand.RADII + " half widths off: " + radii);
            if (f[1] == 0) fail(world.id() + ": the player beside it must be in its own slot of space");
            if (f[2] == 0) fail(world.id() + ": beside it its pull must rule");
            if (!(Math.abs(offX) < 0.04 && Math.abs(offY) < 0.04)) fail(world.id() + " must be in the middle of the view: " + offX + ", " + offY);
            if (lit < 20) fail(world.id() + " must be sunlit in the middle of the view: " + lit);
            next();
        }
        CosmosClientSmoke.require(ticks < 600, "/" + command + " was never checked");
    }

    private static void night(Minecraft game) {
        var ceres = CelestialBodies.CERES;
        if (ticks == 1) CosmosClientSmoke.server(player -> {
            long time = player.level().getGameTime() + 20;
            Vec3 centre = ceres.center(time), away = sunFrom(centre, time).scale(-1);
            CosmosClientSmoke.lookTrue(player, centre.add(away.scale(3 * ceres.halfSize())), centre);
        });
        if (ticks == 120) CosmosClientSmoke.capture("belt-ceres-night.png");
        if (ticks > 125 && seenAt == null && !CosmosClientSmoke.capturing()) seenAt = onScreen(game, ceres.center(game.level.getGameTime()), ceres.halfSize());
        if (ticks >= 140) {
            BufferedImage image = shot(game, "belt-ceres-night.png");
            if (image == null || seenAt == null) return;
            double dark = mean(image, seenAt[0], seenAt[1], seenAt[2] * 0.5);
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: belt: Ceres's night side, %.0f px in radius: %.2f bright in its middle half (of 255)", seenAt[2], dark));
            if (dark > 4) fail("Ceres's night side must be black: " + dark);
            next();
        }
    }

    private static Vec3 sunFrom(Vec3 centre, double time) {
        return CosmosClientSmoke.nightSunAt(PackSkyLayer.edition(), time, 0, centre).normalize();
    }
    private static Vec3 shoulder(Vec3 sun) {
        Vec3 side = sun.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 0.01 ? sun.cross(new Vec3(1, 0, 0)).normalize() : side.normalize();
        return sun.scale(Math.cos(0.5)).add(side.scale(Math.sin(0.5))).add(0, 0.2, 0).normalize();
    }

    private static int chosen() {
        for (int i = 0; i < Belt.COUNT; i++) if (Belt.kind(i) == Belt.Kind.STONE && Belt.size(i) > 180 && Belt.size(i) < 260) return i;
        return 0;
    }
    private static void far(Minecraft game) {
        if (ticks == 1) {
            rock = chosen();
            CosmosClientSmoke.server(player -> {
                long time = player.level().getGameTime() + 20;
                Vec3 at = Belt.center(rock, time), sun = CelestialBodies.sunPosition(time).subtract(at).normalize();
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: belt: rock %d (%s), %s, %.0f blocks across, %.2f Earth distances from the Sun", rock, Belt.designation(rock),
                        Belt.kind(rock), Belt.size(rock), at.distanceTo(CelestialBodies.sunPosition(time)) / BeltOrbit.au()));
                CosmosClientSmoke.lookTrue(player, at.add(sun.scale(20_000)), at);
                fly(player, true);
            });
            return;
        }
        var slot = SpaceFrame.at(game.player.position());
        if (phase == 0) {
            if (RockSlots.is(slot)) {
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: belt: moved into %s after %d ticks (its rock %d)", slot.id(), ticks, RockSlots.rock(slot)));
                if (RockSlots.rock(slot) != rock) fail("the slot moved into must be the rock's: " + RockSlots.rock(slot) + ", not " + rock);
                middle = slot.middle();
                phase = 1; ticks = 100;
                CosmosClientSmoke.server(player -> face(player, player.position(), middle));
            } else if (ticks > 1200) { fail("20,000 blocks from a rock the player must be moved into its slot of space: still in " + slot.id()); next(); }
            return;
        }
        if (ticks == 160) CosmosClientSmoke.capture("belt-rock-far.png");
        if (ticks >= 185 && !CosmosClientSmoke.capturing()) {
            BufferedImage image = shot(game, "belt-rock-far.png");
            if (image == null) return;
            double[] at = onScreen(game, Belt.center(rock, game.level.getGameTime()), Belt.size(rock) / 2);
            double lit = mean(image, at[0], at[1], Math.max(2, at[2] * 0.6));
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: belt: the rock from 20,000 blocks: %d shape(s) and %d point(s) drawn, %.1f px in radius, %.1f bright there (of 255)",
                    BeltSky.shapesDrawn, BeltSky.pointsDrawn, at[2], lit));
            if (BeltSky.shapesDrawn < 1) fail("a rock some 200 blocks across must be drawn as its shape 20,000 blocks off");
            if (lit < 12) fail("the rock must be seen sunlit 20,000 blocks off: " + lit);
            next();
        }
    }
    private static void near(Minecraft game) {
        if (ticks == 1) CosmosClientSmoke.server(player -> {
            long time = player.level().getGameTime();
            Vec3 sun = CelestialBodies.sunPosition(time).subtract(Belt.center(rock, time)).normalize();
            face(player, middle.add(sun.scale(300)), middle);
        });
        if (ticks == 160) CosmosClientSmoke.server(player -> {
            var level = player.serverLevel();
            int solid = 0, kinds = 0;
            Vec3 from = player.position();
            for (int k = 0; k < 300; k++) {
                Vec3 on = from.add(middle.subtract(from).scale(k / 300.0));
                var state = level.getBlockState(BlockPos.containing(on));
                if (!state.isAir()) solid++;
                if (RockBlocks.rockBlock(state)) kinds++;
            }
            facts = new double[] {solid, kinds};
        });
        if (ticks == 170) CosmosClientSmoke.capture("belt-rock-near.png");
        if (ticks >= 190 && facts != null && !CosmosClientSmoke.capturing()) {
            BufferedImage image = shot(game, "belt-rock-near.png");
            if (image == null) return;
            double lit = mean(image, image.getWidth() / 2.0, image.getHeight() / 2.0, image.getHeight() * 0.1);
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: belt: 300 blocks from the rock's middle: %.0f of 300 looks along the way to it in a block (%.0f of the rock's own), the middle of the view %.1f bright",
                    facts[0], facts[1], lit));
            if (facts[1] < 40) fail("the rock's blocks must be made round its slot's middle: " + facts[1] + " of 300 looks toward its middle in one");
            if (lit < 4) fail("the rock must be seen close by: " + lit);
            facts = null;
            next();
        }
    }
    private static void land(Minecraft game) {
        if (ticks == 1) game.player.getAbilities().flying = false;
        if (ticks == 1) CosmosClientSmoke.server(player -> {
            var level = player.serverLevel();
            int x = (int) Math.floor(middle.x), z = (int) Math.floor(middle.z);
            int y = (int) (Belt.size(rock) * 0.7) + 8;
            while (y > -1000 && level.getBlockState(new BlockPos(x, y, z)).isAir()) y--;
            top = y;
            player.setGameMode(GameType.SURVIVAL);
            player.getAbilities().flying = false;
            player.getAbilities().mayfly = false;
            player.onUpdateAbilities();
            player.connection.teleport(x + 0.5, top + 26, z + 0.5, player.getYRot(), 30);
            player.setDeltaMovement(Vec3.ZERO);
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: belt: the rock's top over its middle at Y %d; the player put 25 blocks over it", top));
        });
        if (ticks == 40 || ticks == 200) {
            var own = game.player;
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: belt: the player's game: at %s in %s, its gravity %.5f, over a rock %s, flying %s, on the ground %s, moving %s",
                    own.position(), SpaceFrame.at(own.position()).id(), own.getAttributeValue(Attributes.GRAVITY),
                    RockPull.over(own.position()), own.getAbilities().flying, own.onGround(), own.getDeltaMovement()));
            CosmosClientSmoke.server(player -> System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: belt: the server: the player at %s in %s, its gravity %.5f (%s), the rock's pull there %.2f",
                    player.position(), SpaceFrame.at(player.position()).id(), player.getAttributeValue(Attributes.GRAVITY),
                    player.getAttribute(Attributes.GRAVITY).getModifiers(), RockPull.share(player.position()))));
        }
        if (ticks > 20 && top > Integer.MIN_VALUE) {
            var player = game.player;
            if (phase == 0 && player.onGround() && Math.abs(player.getY() - (top + 1)) < 1.6) {
                stoodAt = player.getY();
                landedAt = ticks;
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: belt: on the rock after %d ticks, at Y %.2f (its top at %d), the pull %.2f of Earth's", ticks, stoodAt, top,
                        RockPull.share(player.position())));
                phase = 1;
                CosmosClientSmoke.capture("belt-on-rock.png");
            }
            if (phase == 1 && ticks > landedAt + 40 && !CosmosClientSmoke.capturing()) {
                if (!player.onGround() || Math.abs(player.getY() - stoodAt) > 0.6) fail("standing on the rock, the player must stay there: at Y " + player.getY() + ", " + stoodAt + " before");
                next();
                return;
            }
            if (ticks > 900) { fail("over a rock the player must come down onto it: at Y " + player.getY() + ", its top " + top); next(); }
        }
    }
    private static void walk(Minecraft game) {
        var player = game.player;
        if (ticks == 1) walkedFrom = player.getX();
        if (ticks < 40) {
            Vec3 now = player.getDeltaMovement();
            player.setDeltaMovement(0.18, now.y, now.z);
        }
        if (ticks == 100) {
            double moved = player.getX() - walkedFrom;
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: belt: walked %.1f blocks along the rock, on it %s, at Y %.2f", moved, player.onGround() ? "yes" : "no", player.getY()));
            if (moved < 2) fail("on a rock the player must walk: " + moved + " blocks");
            if (!player.onGround()) fail("walking on the rock the player must stay on it");
            next();
        }
    }
    private static void jump(Minecraft game) {
        var player = game.player;
        if (ticks == 1) { jumpFrom = player.getY(); highest = jumpFrom; player.jumpFromGround(); }
        highest = Math.max(highest, player.getY());
        if (ticks > 20 && player.onGround()) {
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: belt: a jump on the rock rose %.1f blocks and came down in %d ticks", highest - jumpFrom, ticks));
            if (!(highest - jumpFrom > 3 && highest - jumpFrom < 30)) fail("a jump on a rock must rise some blocks under its gentle pull: " + (highest - jumpFrom));
            next();
        } else if (ticks > 600) { fail("a jump on a rock must come down again"); next(); }
    }
    private static void mine(Minecraft game) {
        if (ticks == 1) {
            facts = null;
            CosmosClientSmoke.server(player -> {
                var level = player.serverLevel();
                player.getInventory().setItem(player.getInventory().selected, new ItemStack(Items.DIAMOND_PICKAXE));
                BlockPos at = player.blockPosition().east(2);
                for (int down = 0; down < 8 && level.getBlockState(at).isAir(); down++) at = at.below();
                var state = level.getBlockState(at);
                boolean rockBlock = RockBlocks.rockBlock(state);
                boolean broken = player.gameMode.destroyBlock(at);
                boolean changed = level.getChunkAt(at).isUnsaved();
                facts = new double[] {rockBlock ? 1 : 0, broken ? 1 : 0, level.getBlockState(at).isAir() ? 1 : 0, changed ? 1 : 0,
                        level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(2)).size()};
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: belt: mined %s at %s: %s", state, at.toShortString(), broken ? "broken" : "not broken"));
            });
            return;
        }
        if (ticks >= 20 && facts != null) {
            double[] f = facts;
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: belt: a block of the rock mined: of the rock %s, broken %s, gone %s, its chunk marked changed %s, %.0f thing(s) dropped",
                    f[0] > 0 ? "yes" : "no", f[1] > 0 ? "yes" : "no", f[2] > 0 ? "yes" : "no", f[3] > 0 ? "yes" : "no", f[4]));
            if (f[0] == 0) fail("the block mined must be the rock's");
            if (f[1] == 0 || f[2] == 0) fail("a block of a rock must be mined out");
            if (f[3] == 0) fail("a rock's chunk mined into must be marked changed (and so saved)");
            if (f[4] < 1) fail("a block of a rock mined in survival must drop");
            next();
        }
    }
    private static void crash(Minecraft game, int over, boolean hard) {
        if (ticks == 1) {
            facts = null;
            CraftCrash.inTests = true;
            crashesBefore = CraftCrash.crashes;
            CosmosClientSmoke.server(player -> facts = drop(player, 0, over, hard ? 6 : -6));
            return;
        }
        if (facts == null) return;
        boolean hit = CraftCrash.crashes > crashesBefore;
        if (phase == 0 && (hard ? hit && ticks > 40 || ticks > 900 : ticks > 200)) { phase = 1; ticks = 199; }
        if (phase == 1 && ticks == 200) CosmosClientSmoke.server(player -> {
            double[] f = facts;
            var level = player.serverLevel();
            var pig = level.getEntity(pigId);
            facts = new double[] {f[0], 0, 0, pig instanceof LivingEntity living ? living.getHealth() : 0,
                    pig instanceof LivingEntity living ? living.getMaxHealth() : 0};
        });
        if (phase == 1 && ticks >= 220 && facts != null && facts.length == 5) {
            int crashes = CraftCrash.crashes - crashesBefore;
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: belt: a slab let fall %d blocks onto the rock: %d crash(es), the last at %.1f blocks a second breaking %d block(s); the pig's health %.1f of %.1f",
                    over, crashes, CraftCrash.lastSpeed, CraftCrash.lastBroken, facts[3], facts[4]));
            if (hard) {
                if (crashes < 1 || CraftCrash.lastBroken < 1) fail("a craft let fall " + over + " blocks onto a rock must crash and lose blocks");
                if (!(facts[3] < facts[4])) fail("a creature aboard a craft crashing onto a rock must be hurt");
            } else {
                if (crashes > 0) fail("a craft let down " + over + " blocks onto a rock must not crash: " + crashes + " crash(es), " + CraftCrash.lastBroken + " block(s)");
                if (facts[3] < facts[4]) fail("a creature aboard a craft let down softly must not be hurt");
            }
            CraftCrash.inTests = false;
            next();
        }
    }
    private static double[] drop(ServerPlayer player, double speed, int over, int along) {
        var level = player.serverLevel();
        int x = player.getBlockX() + along, z = player.getBlockZ();
        int y = player.getBlockY() + 30;
        while (y > -1000 && level.getBlockState(new BlockPos(x + 1, y, z + 1)).isAir()) y--;
        BlockPos at = new BlockPos(x, y + over, z);
        for (int dx = 0; dx < 3; dx++) for (int dz = 0; dz < 3; dz++) level.setBlockAndUpdate(at.offset(dx, 0, dz), Blocks.OAK_PLANKS.defaultBlockState());
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        var container = SubLevelContainer.getContainer(level);
        var before = new HashSet<>(container.getAllSubLevels());
        level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                at.getX(), at.getY(), at.getZ(), at.getX() + 2, at.getY(), at.getZ() + 2));
        ServerSubLevel made = null;
        for (var subLevel : container.getAllSubLevels()) if (!before.contains(subLevel) && subLevel instanceof ServerSubLevel server) made = server;
        var pig = EntityType.PIG.create(level);
        pig.moveTo(at.getX() + 1.5, at.getY() + 1.05, at.getZ() + 1.5, 0, 0);
        var legs = pig.getAttribute(Attributes.MOVEMENT_SPEED);
        if (legs != null) legs.setBaseValue(0);
        level.addFreshEntity(pig);
        if (made != null) {
            var handle = RigidBodyHandle.of(made);
            handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
            handle.addLinearAndAngularVelocity(new Vector3d(0, -speed, 0).sub(handle.getLinearVelocity(new Vector3d())), new Vector3d());
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: belt: a slab of oak made a craft %d blocks over the rock (Y %d), %s, sent down at %.0f blocks a second", over, at.getY(),
                made == null ? "NOT MADE" : "made", speed));
        if (made == null) fail("the slab must be made a craft");
        pigId = pig.getUUID();
        return new double[] {9, 0, 0};
    }
    private static volatile UUID pigId;

    private static void map(Minecraft game) {
        if (ticks == 1) {
            CosmosClientSmoke.server(player -> { player.setGameMode(GameType.CREATIVE); fly(player, true); });
            game.setScreen(new OrbitMapScreen());
        }
        if (ticks == 60) OrbitMapScreen.viewRock(rock, Belt.size(rock) * 40, 0.5, 0.8);
        if (ticks == 90) {
            var tracked = BeltTracking.last();
            float[] at = OrbitMapScreen.rockShown(rock);
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: belt: the map tracks %d rock(s), the one visited %s; its mark %s",
                    tracked.size(), tracked.contains(rock) ? "among them" : "NOT among them", at == null ? "not drawn" : String.format(Locale.ROOT, "at %.0f, %.0f", at[0], at[1])));
            if (!tracked.contains(rock)) fail("the rock beside the player must be tracked on the map");
            if (at == null) fail("the rock followed must be marked on the map");
            else {
                game.screen.mouseClicked(at[0], at[1], GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                game.screen.mouseReleased(at[0], at[1], GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                if (OrbitMapScreen.menuShown() == null) fail("a right click on a rock must offer the way to it");
            }
        }
        if (ticks == 95) shoot(game, "belt-map-rock.png");
        if (ticks == 110) {
            game.screen.mouseClicked(4, 4, GLFW.GLFW_MOUSE_BUTTON_LEFT);
            game.screen.mouseReleased(4, 4, GLFW.GLFW_MOUSE_BUTTON_LEFT);
            OrbitMapScreen.view(MapWorld.SUN, BeltOrbit.au() * 9, 0.5, 1.25);
        }
        if (ticks == 150) shoot(game, "belt-map-band.png");
        if (ticks == 160) {
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: belt: from far out the map draws %d of the belt's points", OrbitMapScreen.beltDrawn));
            if (OrbitMapScreen.beltDrawn < 2000) fail("from far out the map must draw the belt as a band of points: " + OrbitMapScreen.beltDrawn);
            game.setScreen(null);
            next();
        }
    }

    private static void face(ServerPlayer player, Vec3 at, Vec3 target) {
        Vec3 direction = target.subtract(at).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-direction.x, direction.z)), pitch = (float) -Math.toDegrees(Math.asin(direction.y));
        player.connection.teleport(at.x, at.y, at.z, yaw, pitch);
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.send(new ClientboundSetEntityMotionPacket(player));
    }
    private static void fly(ServerPlayer player, boolean flying) {
        player.getAbilities().mayfly = true;
        player.getAbilities().flying = flying;
        player.onUpdateAbilities();
    }
    private static boolean finish(Minecraft game) {
        CraftCrash.inTests = false;
        System.out.println("COSMOS_SMOKE: belt: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
        CosmosClientSmoke.require(FAILURES.isEmpty(), "The asteroid belt: " + String.join("; ", FAILURES));
        return true;
    }
    static boolean walks() { return step >= 7 && step <= 10; }
    private static void next() {
        step++; ticks = 0; phase = 0;
        System.out.println("COSMOS_SMOKE: belt step " + step);
    }
    private static void fail(String what) {
        FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: belt FAILURE: " + what);
    }
    private static void shoot(Minecraft game, String file) {
        Screenshot.grab(game.gameDirectory, file, game.getMainRenderTarget(), message -> {});
        System.out.println("COSMOS_SMOKE: belt shot " + file);
    }
    private static BufferedImage shot(Minecraft game, String file) {
        Path path = game.gameDirectory.toPath().resolve("screenshots").resolve(file);
        if (!Files.exists(path)) return null;
        try { return ImageIO.read(path.toFile()); } catch (Exception partial) { return null; }
    }
    private static double mean(BufferedImage image, double cx, double cy, double radius) {
        double sum = 0;
        int count = 0;
        for (int y = (int) (cy - radius); y <= cy + radius; y++) for (int x = (int) (cx - radius); x <= cx + radius; x++) {
            if (x < 0 || y < 0 || x >= image.getWidth() || y >= image.getHeight() || Math.hypot(x - cx, y - cy) > radius) continue;
            int rgb = image.getRGB(x, y);
            sum += (((rgb >> 16) & 255) + ((rgb >> 8) & 255) + (rgb & 255)) / 3.0;
            count++;
        }
        return count == 0 ? 0 : sum / count;
    }
    private static double[] onScreen(Minecraft game, Vec3 place, double radius) {
        var camera = game.gameRenderer.getMainCamera();
        long time = game.level.getGameTime();
        Vec3 offset = place.subtract(CosmosClientSmoke.truly(camera.getPosition(), time));
        var view = new Vector3f((float) offset.x, (float) offset.y, (float) offset.z).normalize().rotate(new Quaternionf(camera.rotation()).conjugate());
        double fov = HyperdriveSmoke.shownFov();
        var clip = game.gameRenderer.getProjectionMatrix(fov).transform(new Vector4f(view, 1));
        var target = game.getMainRenderTarget();
        double seen = Math.asin(Math.min(1, radius / offset.length()));
        return new double[] {(clip.x / clip.w + 1) / 2 * target.width, (1 - clip.y / clip.w) / 2 * target.height,
                target.height / 2.0 * Math.tan(seen) / Math.tan(Math.toRadians(fov) / 2)};
    }

    private BeltSmoke() {}
}
