package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.rocketry.RocketControlClient;
import com.beyondthecosmos.client.rocketry.sable.SableCraftView;
import com.beyondthecosmos.client.space.PackSkyLayer;
import com.beyondthecosmos.client.space.SpaceSunlight;
import com.beyondthecosmos.fuel.Fuel;
import com.beyondthecosmos.fuel.FuelContent;
import com.beyondthecosmos.fuel.FuelGauges;
import com.beyondthecosmos.fuel.FuelSupply;
import com.beyondthecosmos.fuel.Propellant;
import com.beyondthecosmos.fuel.PropellantCanisterItem;
import com.beyondthecosmos.fuel.RocketTankBlock;
import com.beyondthecosmos.fuel.RocketTankBlockEntity;
import com.beyondthecosmos.rocketry.ControlPanelBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.DecouplerBlock;
import com.beyondthecosmos.rocketry.RcsThrusterBlock;
import com.beyondthecosmos.rocketry.RcsThrusterBlockEntity;
import com.beyondthecosmos.rocketry.RocketControl;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.ThrusterBlock;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosCommand;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.sable.CraftGravity;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

final class FuelSmoke {
    private static int step, ticks, mark, at;
    private static final List<String> FAILURES = new ArrayList<>();
    private static volatile String serverFailure;
    private static ArmorStand camera;
    private static Vec3 sun = new Vec3(1, 0, 0);
    private static boolean onDeck;
    private static final Set<UUID> MINE = ConcurrentHashMap.newKeySet();

    private record Tank(Propellant kind, int x, int z, int wide, int high, int amount) {}
    private static final Tank[] TANKS = {
            new Tank(Propellant.HYDROGEN, -8, -4, 1, 2, 12_000), new Tank(Propellant.OXYGEN, -6, -4, 1, 2, 10_000),
            new Tank(Propellant.MONOPROPELLANT, -4, -4, 1, 2, 6_000), new Tank(Propellant.HYDROGEN, -1, -5, 2, 3, 56_000),
            new Tank(Propellant.OXYGEN, 2, -6, 3, 3, 100_000), new Tank(Propellant.MONOPROPELLANT, 6, -5, 2, 2, 60_000)};
    private static final int LOWER_FUEL = 1_600, LOWER_OXIDIZER = 800, UPPER_FUEL = 8_000, UPPER_OXIDIZER = 4_000, MONOPROPELLANT = 6_000;
    private static final int[] FIRST_GAUGES = {LOWER_FUEL, 8_000, LOWER_OXIDIZER, 8_000, MONOPROPELLANT, 8_000};

    private static volatile boolean built, filled, fillAsked;
    private static volatile BlockPos origin, panelAt;
    private static volatile UUID rocket, network;
    private static volatile Vec3 pilotFeet, panelCentre;
    private static volatile String tanksJoined = "", tanksSeen = "";
    private static volatile Set<UUID> before = Set.of();
    private static volatile int burning = -1, waiting = -1, dry = -1, firingFuel = -1, waitingFuel = -1;
    private static volatile int made = -1, noted, madeSince = -1;
    private static int expected;

    private static int[] gaugesFirst, stageFuelFirst;
    private static int litAt, dryAt, stagedAt, upperAtStaging, lowerAtIgnition;

    static boolean walking() { return onDeck; }

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (serverFailure != null) {
            String failure = serverFailure;
            serverFailure = null;
            CosmosClientSmoke.require(false, "fuel: " + failure);
        }
        if (game.player == null || game.level == null) return false;
        switch (step) {
            case 0 -> {
                if (ticks == 1 && !CosmosClientSmoke.worldChecked()) { ticks = 0; return false; }
                CosmosClientSmoke.require(ModList.get().isLoaded("sable"), "The fuel test needs Sable (its crafts)");
                if (ticks == 10) CosmosClientSmoke.server(FuelSmoke::lineup);
                if (ticks >= 20 && built && !filled && !fillAsked) {
                    fillAsked = true;
                    CosmosClientSmoke.server(FuelSmoke::fillLineup);
                }
                if (ticks > 20 && filled) {
                    say("the tanks set out on Earth: %s", tanksSeen);
                    if (!tanksJoined.equals(wanted())) fail("The tanks must join as built and hold what was poured in: " + tanksJoined + " (" + wanted() + " wanted)");
                    next("the tanks pictured");
                }
                CosmosClientSmoke.require(ticks < 600, "The tanks were never set out (joined as: " + tanksSeen + ")");
            }
            case 1 -> {
                if (ticks == 60) CosmosClientSmoke.capture("fuel-tanks.png");
                if (ticks == 70) CosmosClientSmoke.server(p -> face(p, byTanks(-5.5, 0, -0.2), byTanks(-5.5, 1.0, -3.5)));
                if (ticks == 100) CosmosClientSmoke.capture("fuel-tanks-close.png");
                if (ticks == 110) CosmosClientSmoke.server(p -> face(p, byTanks(-2.5, 3.4, 1.5), byTanks(2, 1.2, -4.5)));
                if (ticks == 140) CosmosClientSmoke.capture("fuel-tanks-big.png");
                if (ticks == 150) CosmosClientSmoke.server(p -> face(p, byTanks(0.5, 8, 2.5), byTanks(0.5, 0, -5)));
                if (ticks == 180) CosmosClientSmoke.capture("fuel-tanks-top.png");
                if (ticks == 190) CosmosClientSmoke.server(p -> face(p, byTanks(0.5, 1.5, 5), byTanks(0.5, 1.2, -5)));
                if (ticks == 220) CosmosClientSmoke.captureWithGui("fuel-icons.png");
                if (ticks == 222) say("the player is in %s mode (creative pilots burn fuel unless the setting gives them endless fuel)", game.gameMode.getPlayerMode());
                if (ticks > 226 && !CosmosClientSmoke.capturing()) next("into space");
            }
            case 2 -> {
                if (ticks == 1) {
                    mark = 0;
                    Fuel.forced = true;
                    game.player.getInventory().selected = 8;
                    CosmosClientSmoke.server(FuelSmoke::intoSpace);
                }
                if (!arrived()) break;
                int t = ticks - mark;
                if (t == 40) {
                    sun = sunWay(game);
                    CosmosClientSmoke.server(FuelSmoke::buildRocket);
                }
                if (t == 50) {
                    onDeck = true;
                    CosmosClientSmoke.server(p -> board(p, rocket, pilotFeet, panelCentre));
                }
                if (t == 64) CosmosClientSmoke.server(FuelSmoke::takeControls);
                if (t > 64 && RocketControlClient.panel() != null) next("at the rocket's controls");
                CosmosClientSmoke.require(t < 400, "The player never got to the rocket's controls");
            }
            case 3 -> {
                var panel = panel(game);
                if (gaugesFirst == null) {
                    int[] stageFuel = panel == null ? new int[0] : panel.stageFuel();
                    if (panel != null && panel.fuelMode() == ControlPanelBlockEntity.FUEL_NEEDED && Arrays.equals(panel.gauges(), FIRST_GAUGES)
                            && stageFuel.length == 1 && Math.abs(FuelGauges.liquid(stageFuel[0]) - 0.2f) < 0.01f && FuelGauges.mono(stageFuel[0]) < 0) {
                        gaugesFirst = panel.gauges();
                        stageFuelFirst = stageFuel;
                        at = ticks;
                    }
                    CosmosClientSmoke.require(ticks < 400, "The instruments must show the fuel (" + Arrays.toString(FIRST_GAUGES) + " in the gauges, the stage a fifth full): "
                            + (panel == null ? "no panel" : "mode " + panel.fuelMode() + ", gauges " + Arrays.toString(panel.gauges()) + ", the stages' fuel " + stageFuel(stageFuel)));
                    break;
                }
                int since = ticks - at;
                if (since == 4) CosmosClientSmoke.captureWithGui("fuel-1-instruments.png");
                RocketControlClient.THROTTLE_UP.setDown(since >= 10 && since < 18);
                game.options.keyJump.setDown(since >= 24 && since < 26);
                if (since >= 30 && since % 4 == 0) CosmosClientSmoke.server(FuelSmoke::poll);
                if (since > 34 && burning == 1 && waiting == 2) {
                    litAt = ticks;
                    lowerAtIgnition = firingFuel;
                    say("the instruments showed gauges %s and the stage %s; Shift took the throttle to %.2f, and Space lit %d engine, %d waiting for their stage"
                            + " (the lower stage's fuel %d mB, the upper's %d)", Arrays.toString(gaugesFirst), stageFuel(stageFuelFirst), RocketControlClient.throttle(),
                            burning, waiting, firingFuel, waitingFuel);
                    next("the lower stage burning dry");
                }
                CosmosClientSmoke.require(since < 200, "Space must light the lower stage's engine alone, the upper two waiting for their stage: " + burning + " burning, "
                        + waiting + " waiting, the ignition " + RocketControlClient.ignition() + ", the throttle " + RocketControlClient.throttle());
            }
            case 4 -> {
                if (ticks % 4 == 0) CosmosClientSmoke.server(FuelSmoke::poll);
                var panel = panel(game);
                if (dryAt == 0 && dry == 1 && burning == 0 && panel != null && panel.dryEngines() == 1) dryAt = ticks;
                if (dryAt > 0) {
                    int since = ticks - dryAt;
                    if (since == 6) CosmosClientSmoke.captureWithGui("fuel-2-no-fuel.png");
                    if (since > 12 && !CosmosClientSmoke.capturing()) {
                        say("the lower engine ran dry %d ticks after it lit: its stage's fuel %d mB, then %d; the upper stage's %d; NO FUEL shown (%d engine out)",
                                dryAt, lowerAtIgnition, firingFuel, waitingFuel, panel == null ? -1 : panel.dryEngines());
                        if (firingFuel > 2) fail("The dry engine's tanks must be empty: " + firingFuel + " mB of fuel left");
                        if (waitingFuel != UPPER_FUEL) fail("The upper stage's fuel must be untouched while it waits for its stage: " + waitingFuel + " mB (" + UPPER_FUEL + " wanted)");
                        next("Space for the lower stage");
                    }
                }
                CosmosClientSmoke.require(ticks < 1200, "The lower stage's engine must run dry and NO FUEL show: " + burning + " burning, " + dry + " dry, " + firingFuel
                        + " mB left, " + (panel == null ? "no panel" : panel.dryEngines() + " out on the instruments"));
            }
            case 5 -> {
                if (ticks == 2) {
                    expected = noted + 1;
                    CosmosClientSmoke.server(FuelSmoke::noteCrafts);
                }
                game.options.keyJump.setDown(ticks >= 8 && ticks < 10);
                if (ticks >= 12 && ticks % 4 == 0) CosmosClientSmoke.server(FuelSmoke::poll);
                if (stagedAt == 0 && madeSince == expected && made >= 1 && burning == 2 && waiting == 0) {
                    stagedAt = ticks;
                    upperAtStaging = firingFuel;
                }
                if (stagedAt == 0) {
                    CosmosClientSmoke.require(ticks < 300, "Space must drop the lower stage and light the upper engines: " + made + " crafts made, " + burning + " burning, "
                            + waiting + " waiting");
                    break;
                }
                int since = ticks - stagedAt;
                Vec3 panel = panelAt == null ? null : SableCraftView.position(game.level, panelAt);
                if (since >= 20 && since <= 26 && panel != null) chase(game, panel, 12, 2, 5, new Vec3(0, -2, 0));
                if (since == 24) CosmosClientSmoke.capture("fuel-3-staged.png");
                if (since == 32) game.setCameraEntity(game.player);
                if (since == 40) CosmosClientSmoke.captureWithGui("fuel-4-instruments.png");
                if (since > 46 && !CosmosClientSmoke.capturing()) {
                    var shown = panel(game);
                    say("Space dropped %d craft; %d engines burn, %d waiting, %d out; the upper stage's fuel %d mB as they lit, %d now; the instruments' gauges %s",
                            made, burning, waiting, dry, upperAtStaging, firingFuel, shown == null ? "none" : Arrays.toString(shown.gauges()));
                    if (made != 1) fail("Space must drop the lower stage as a craft of its own: " + made + " crafts made");
                    if (dry != 0) fail("With the dry stage dropped no engine may be out of fuel: " + dry);
                    if (!(firingFuel < upperAtStaging)) fail("The upper engines must burn their own stage's fuel: " + upperAtStaging + " mB, then " + firingFuel);
                    if (shown != null && shown.dryEngines() != 0) fail("NO FUEL must go once the dry stage is dropped: " + shown.dryEngines() + " out on the instruments");
                    next("let go");
                }
            }
            case 6 -> {
                RocketControlClient.THROTTLE_CUT.setDown(ticks >= 2 && ticks < 4);
                RocketControlClient.LEAVE.setDown(ticks >= 8 && ticks < 10);
                if (ticks >= 14) {
                    CosmosClientSmoke.require(RocketControlClient.panel() == null, "Backspace must let go of the controls");
                    next("cleaned up");
                }
            }
            case 7 -> {
                if (ticks == 2) CosmosClientSmoke.server(FuelSmoke::cleanUp);
                if (ticks < 8) break;
                if (camera != null) game.setCameraEntity(game.player);
                camera = null;
                onDeck = false;
                Fuel.forced = null;
                System.out.println("COSMOS_SMOKE: fuel: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
                CosmosClientSmoke.require(FAILURES.isEmpty(), "Fuel: " + String.join("; ", FAILURES));
                return true;
            }
            default -> { return true; }
        }
        return false;
    }

    @Nullable private static ControlPanelBlockEntity panel(Minecraft game) {
        BlockPos at = RocketControlClient.panel();
        return at != null && game.level.getBlockEntity(at) instanceof ControlPanelBlockEntity panel ? panel : null;
    }
    private static boolean arrived() {
        if (mark == 0 && ticks > 5 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) { mark = ticks; return false; }
        CosmosClientSmoke.require(mark > 0 || ticks < 900, "fuel: the player never got to space");
        return mark > 0;
    }
    private static Vec3 sunWay(Minecraft game) {
        if (SpaceSunlight.on()) {
            var s = SpaceSunlight.sun();
            return new Vec3(s.x, s.y, s.z);
        }
        double time = game.level.getGameTime();
        Vec3 eye = SpaceFrame.toTrue(game.player.position(), time);
        return CosmosClientSmoke.nightSunAt(PackSkyLayer.edition(), time, game.level.getDayTime(), eye);
    }
    private static void chase(Minecraft game, Vec3 focus, double distance, double up, double side, Vec3 look) {
        Vec3 flat = new Vec3(sun.x, 0, sun.z);
        flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : flat.normalize();
        Vec3 across = new Vec3(-flat.z, 0, flat.x);
        Vec3 from = focus.add(flat.scale(distance)).add(0, up, 0).add(across.scale(side)), target = focus.add(look);
        if (camera == null || camera.level() != game.level) {
            camera = new ArmorStand(EntityType.ARMOR_STAND, game.level);
            camera.setInvisible(true);
            camera.setNoGravity(true);
        }
        Vec3 d = target.subtract(from).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.asin(d.y));
        camera.moveTo(from.x, from.y - camera.getEyeHeight(), from.z, yaw, pitch);
        camera.xo = camera.xOld = camera.getX();
        camera.yo = camera.yOld = camera.getY();
        camera.zo = camera.zOld = camera.getZ();
        camera.yRotO = yaw;
        camera.xRotO = pitch;
        camera.setYHeadRot(yaw);
        game.setCameraEntity(camera);
    }

    private static void lineup(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos feet = player.blockPosition();
        origin = feet;
        for (int x = -11; x <= 11; x++) for (int z = -9; z <= 10; z++) {
            for (int y = 0; y <= 11; y++) level.setBlock(feet.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(feet.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        for (Tank tank : TANKS) {
            var state = FuelContent.tankFor(tank.kind()).defaultBlockState();
            for (int x = 0; x < tank.wide(); x++) for (int z = 0; z < tank.wide(); z++) for (int y = 0; y < tank.high(); y++)
                level.setBlock(feet.offset(tank.x() + x, y, tank.z() + z), state, Block.UPDATE_ALL);
        }
        level.setDayTime(6000);
        level.setWeatherParameters(6000, 0, false, false);
        var inventory = player.getInventory();
        inventory.clearContent();
        inventory.setItem(0, new ItemStack(FuelContent.FUEL_TANK_ITEM.get(), 16));
        inventory.setItem(1, new ItemStack(FuelContent.OXIDIZER_TANK_ITEM.get(), 16));
        inventory.setItem(2, new ItemStack(FuelContent.MONOPROPELLANT_TANK_ITEM.get(), 8));
        inventory.setItem(3, new ItemStack(FuelContent.CANISTER.get()));
        int slot = 4;
        for (Propellant each : Propellant.values()) {
            var full = new ItemStack(FuelContent.CANISTER.get());
            full.set(FuelContent.CANISTER_CONTENT.get(), SimpleFluidContent.copyOf(each.stack(PropellantCanisterItem.CAPACITY)));
            inventory.setItem(slot++, full);
        }
        inventory.setItem(7, new ItemStack(RocketryContent.BASIC_THRUSTER_ITEM.get(), 4));
        inventory.selected = 0;
        face(player, byTanks(0, 2.6, 7.5), byTanks(0, 1.2, -4.5));
        built = true;
    }
    private static void fillLineup(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        StringBuilder joined = new StringBuilder(), seen = new StringBuilder();
        boolean all = true;
        for (Tank tank : TANKS) {
            BlockPos corner = origin.offset(tank.x(), 0, tank.z());
            if (!(level.getBlockEntity(corner) instanceof RocketTankBlockEntity block)) { serverFailure = "No tank block at " + corner.toShortString(); return; }
            String shape = block.group().shape();
            seen.append(seen.isEmpty() ? "" : ", ").append(shape);
            if (!shape.equals(tank.wide() + "×" + tank.wide() + "×" + tank.high())) all = false;
        }
        if (!all) {
            tanksSeen = seen.toString();
            fillAsked = false;
            return;
        }
        seen.setLength(0);
        for (Tank tank : TANKS) {
            BlockPos corner = origin.offset(tank.x(), 0, tank.z());
            if (!(level.getBlockEntity(corner) instanceof RocketTankBlockEntity block)) { serverFailure = "No tank block at " + corner.toShortString(); return; }
            var group = block.group();
            group.fill(tank.amount(), true);
            String one = group.propellant().name().toLowerCase(Locale.ROOT) + " " + group.shape() + " " + group.amount();
            StringBuilder fills = new StringBuilder();
            for (int y = 0; y < tank.high(); y++) fills.append(y == 0 ? "" : ",").append(level.getBlockState(corner.above(y)).getValue(RocketTankBlock.FILL));
            joined.append(joined.isEmpty() ? "" : ", ").append(one);
            seen.append(seen.isEmpty() ? "" : ", ").append(one).append(" (eighths full, bottom up: ").append(fills).append(')');
        }
        tanksJoined = joined.toString();
        tanksSeen = seen.toString();
        filled = true;
    }
    private static String wanted() {
        StringBuilder text = new StringBuilder();
        for (Tank tank : TANKS)
            text.append(text.isEmpty() ? "" : ", ").append(tank.kind().name().toLowerCase(Locale.ROOT)).append(' ').append(tank.wide()).append('×').append(tank.wide())
                    .append('×').append(tank.high()).append(' ').append(tank.amount());
        return text.toString();
    }
    private static Vec3 byTanks(double x, double y, double z) {
        return new Vec3(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
    }

    private static void intoSpace(ServerPlayer player) {
        long time = player.level().getGameTime();
        Vec3 middle = CelestialBodies.EARTH.center(time), from = CosmosCommand.before(CelestialBodies.EARTH, 20, time).subtract(middle);
        Vec3 flat = new Vec3(from.x, 0, from.z).normalize().scale(CelestialBodies.EARTH.halfSize() * 20);
        CosmosClientSmoke.toSpace(player, new Vec3(middle.x + flat.x, 100, middle.z + flat.z), 0, 0);
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
    }

    private static void buildRocket(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        origin = player.blockPosition();
        BlockPos r = origin.offset(2, -4, 2);
        for (BlockPos each : BlockPos.betweenClosed(r.offset(-3, -3, -4), r.offset(5, 5, 6))) level.setBlock(each, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
            level.setBlockAndUpdate(r.offset(x, 0, z), Blocks.OAK_PLANKS.defaultBlockState());
            level.setBlockAndUpdate(r.offset(x, 1, z), RocketryContent.STACK_DECOUPLER.get().defaultBlockState().setValue(DecouplerBlock.FACING, Direction.UP));
            level.setBlockAndUpdate(r.offset(x, 2, z), Blocks.OAK_PLANKS.defaultBlockState());
        }
        tank(level, r.offset(1, 0, 1), Propellant.HYDROGEN, LOWER_FUEL);
        tank(level, r.offset(1, 0, 0), Propellant.OXYGEN, LOWER_OXIDIZER);
        tank(level, r.offset(0, 2, 0), Propellant.HYDROGEN, UPPER_FUEL);
        tank(level, r.offset(2, 2, 0), Propellant.OXYGEN, UPPER_OXIDIZER);
        tank(level, r.offset(0, 2, 2), Propellant.MONOPROPELLANT, MONOPROPELLANT);
        BlockPos panel = r.offset(1, 3, 1);
        level.setBlockAndUpdate(panel, RocketryContent.CONTROL_PANEL.get().defaultBlockState().setValue(ControlPanelBlock.FACING, Direction.SOUTH));
        network = ((ControlPanelBlockEntity) level.getBlockEntity(panel)).network();
        thruster(level, r.offset(1, -1, 1));
        thruster(level, r.offset(-1, 2, 1));
        thruster(level, r.offset(3, 2, 1));
        BlockPos rcs = r.offset(1, 2, -1);
        level.setBlockAndUpdate(rcs, RocketryContent.RCS_THRUSTER.get().defaultBlockState().setValue(RcsThrusterBlock.FACING, Direction.NORTH));
        ((RcsThrusterBlockEntity) level.getBlockEntity(rcs)).pair(network);
        var made = assemble(level, r.offset(-1, -1, -1), r.offset(3, 3, 3));
        if (made == null) { serverFailure = "Sable did not make the rocket a craft"; return; }
        rocket = made.getUniqueId();
        pilotFeet = new Vec3(r.getX() + 1.5, r.getY() + 3, r.getZ() + 2.5);
        panelCentre = Vec3.atCenterOf(panel);
        say("the rocket built at %s and made craft %s", r.toShortString(), rocket);
    }
    private static void tank(ServerLevel level, BlockPos pos, Propellant kind, int amount) {
        level.setBlockAndUpdate(pos, FuelContent.tankFor(kind).defaultBlockState());
        if (level.getBlockEntity(pos) instanceof RocketTankBlockEntity block) block.group().fill(amount, true);
        else serverFailure = "No tank block at " + pos.toShortString();
    }
    private static void thruster(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos, RocketryContent.BASIC_THRUSTER.get().defaultBlockState().setValue(ThrusterBlock.FACING, Direction.DOWN));
        ((ThrusterBlockEntity) level.getBlockEntity(pos)).pair(network);
    }
    @Nullable private static ServerSubLevel assemble(ServerLevel level, BlockPos from, BlockPos to) {
        Set<UUID> was = ids(level);
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ()));
        for (var craft : crafts(level))
            if (!was.contains(craft.getUniqueId())) {
                CraftGravity.exempt(craft, true);
                MINE.add(craft.getUniqueId());
                return craft;
            }
        return null;
    }
    private static List<ServerSubLevel> crafts(ServerLevel level) {
        List<ServerSubLevel> all = new ArrayList<>();
        for (var sub : SubLevelContainer.getContainer(level).getAllSubLevels())
            if (sub instanceof ServerSubLevel craft && !craft.isRemoved()) all.add(craft);
        return all;
    }
    private static Set<UUID> ids(ServerLevel level) {
        Set<UUID> all = new HashSet<>();
        for (var craft : crafts(level)) all.add(craft.getUniqueId());
        return all;
    }
    @Nullable private static ServerSubLevel craft(ServerLevel level, @Nullable UUID id) {
        return id != null && SubLevelContainer.getContainer(level).getSubLevel(id) instanceof ServerSubLevel craft && !craft.isRemoved() ? craft : null;
    }
    private static void face(ServerPlayer player, Vec3 feet, Vec3 target) {
        Vec3 d = target.subtract(feet.add(0, player.getEyeHeight(), 0)).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.asin(d.y));
        player.connection.teleport(feet.x, feet.y, feet.z, yaw, pitch);
        player.setDeltaMovement(Vec3.ZERO);
    }
    private static void board(ServerPlayer player, UUID id, Vec3 feet, Vec3 target) {
        var craft = craft(player.serverLevel(), id);
        if (craft == null) { serverFailure = "The craft to board was not there"; return; }
        face(player, feet, target);
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        var spot = craft.logicalPose().transformPositionInverse(new Vector3d(feet.x, feet.y, feet.z));
        ((PlayerFreezeExtension) player).sable$freezeTo(id, spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(id, spot)));
    }
    private static void takeControls(ServerPlayer player) {
        var panel = RocketNetworks.panel(player.level(), network);
        if (panel == null) { serverFailure = "The rocket's control panel was lost"; return; }
        panelAt = panel.getBlockPos();
        if (!player.getUUID().equals(panel.pilot())) RocketControl.use(player, panel);
        say("the controls %s", player.getUUID().equals(panel.pilot()) ? "taken" : "NOT taken (out of reach?)");
    }
    private static void noteCrafts(ServerPlayer player) {
        before = ids(player.serverLevel());
        made = 0;
        noted++;
        madeSince = noted;
    }
    private static void poll(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        int lit = 0, held = 0, out = 0;
        long firing = 0, waitingFor = 0;
        Set<FuelSupply> firingSeen = Collections.newSetFromMap(new IdentityHashMap<>()), waitingSeen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (var thruster : RocketNetworks.thrustersOn(level, network)) {
            var feed = thruster.feed();
            if (thruster.power() > 0.05f) lit++;
            if (feed.waiting()) held++;
            if (feed.dry()) out++;
            var found = feed.found();
            if (found == null) continue;
            if (feed.waiting()) { if (waitingSeen.add(found.supply())) waitingFor += found.supply().amount(Propellant.HYDROGEN); }
            else if (firingSeen.add(found.supply())) firing += found.supply().amount(Propellant.HYDROGEN);
        }
        burning = lit;
        waiting = held;
        dry = out;
        firingFuel = (int) firing;
        waitingFuel = (int) waitingFor;
        if (noted > 0) {
            int count = 0;
            for (var craft : crafts(level))
                if (!before.contains(craft.getUniqueId())) {
                    count++;
                    MINE.add(craft.getUniqueId());
                }
            made = count;
            madeSince = noted;
        }
    }
    private static void cleanUp(ServerPlayer player) {
        var container = SubLevelContainer.getContainer(player.serverLevel());
        for (UUID id : new ArrayList<>(MINE)) {
            var craft = craft(player.serverLevel(), id);
            if (craft != null) container.removeSubLevel(craft, SubLevelRemovalReason.REMOVED);
        }
        MINE.clear();
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
    }

    private static String stageFuel(int[] packed) {
        StringBuilder text = new StringBuilder();
        for (int each : packed) text.append(text.isEmpty() ? "" : ", ").append(String.format(Locale.ROOT, "fuel %.3f mono %.3f", FuelGauges.liquid(each), FuelGauges.mono(each)));
        return "[" + text + "]";
    }
    private static void say(String format, Object... values) { System.out.println("COSMOS_SMOKE: fuel: " + String.format(Locale.ROOT, format, values)); }
    private static void fail(String what) {
        FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: fuel FAILURE: " + what);
    }
    private static void next(String what) {
        step++;
        ticks = 0;
        System.out.println("COSMOS_SMOKE: fuel step " + step + ": " + what);
    }
    private FuelSmoke() {}
}
