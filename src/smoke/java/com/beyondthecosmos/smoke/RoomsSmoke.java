package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.rooms.RoomsClient;
import com.beyondthecosmos.client.rooms.SableHead;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.SpaceCarry;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.client.suit.SuitHud;
import com.beyondthecosmos.rooms.OxygenSupplyBlock;
import com.beyondthecosmos.rooms.OxygenSupplyBlockEntity;
import com.beyondthecosmos.rooms.Room;
import com.beyondthecosmos.rooms.Rooms;
import com.beyondthecosmos.rooms.RoomsContent;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosCommand;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.sable.CraftGravity;
import com.beyondthecosmos.suit.Oxygen;
import com.beyondthecosmos.suit.Suit;
import com.beyondthecosmos.suit.SuitContent;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

final class RoomsSmoke {
    private static int step = -1, ticks, mark;
    private static final List<String> FAILURES = new ArrayList<>();
    private static volatile int sAir = 300, sStore = -1, sOxygen = -1, sTank = -1, sCells;
    private static volatile float sHealth = 20, sPressure = -1;
    private static volatile int sRoom;
    private static volatile boolean sBreathes;
    private static volatile String sLamp = "?";
    private static volatile BlockPos supplyAt, base;
    private static volatile UUID craft;
    private static volatile String serverFailure;
    private static int leakAt, storeBefore, airBefore;

    private static void read(ServerPlayer player) {
        sAir = player.getAirSupply();
        sHealth = player.getHealth();
        Room room = Rooms.roomOf(player);
        sRoom = room == null ? 0 : room.draining() ? 2 : 1;
        sPressure = room == null ? -1 : room.pressure();
        sCells = room == null ? 0 : room.size();
        sBreathes = Rooms.air(player);
        BlockPos at = supplyAt;
        if (at != null && player.serverLevel().getBlockEntity(at) instanceof OxygenSupplyBlockEntity supply) {
            sStore = supply.oxygen();
            sLamp = supply.getBlockState().getValue(OxygenSupplyBlock.LAMP).getSerializedName() + "/" + supply.getBlockState().getValue(OxygenSupplyBlock.LEVEL);
        }
        ItemStack torso = Suit.torso(player);
        sOxygen = torso.isEmpty() ? -1 : Suit.oxygen(torso);
        int tank = -1;
        for (int slot = 0; slot < 36; slot++) if (player.getInventory().getItem(slot).is(SuitContent.OXYGEN_TANK.get())) tank = Suit.oxygen(player.getInventory().getItem(slot));
        sTank = tank;
    }
    private static void strip(ServerPlayer player) {
        for (var slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) player.setItemSlot(slot, ItemStack.EMPTY);
        player.getInventory().clearContent();
    }
    private static boolean arrived(ResourceKey<Level> dimension, int from) {
        if (mark == 0 && ticks > from && CosmosClientSmoke.ready(dimension)) { mark = ticks; return false; }
        CosmosClientSmoke.require(mark > 0 || ticks < from + 900, "rooms step " + step + ": the player never got to " + dimension.location());
        return mark > 0;
    }

    private static void habitat(ServerLevel level, BlockPos in, boolean door, int store) {
        for (int x = -1; x <= 3; x++) for (int y = -1; y <= 3; y++) for (int z = -1; z <= 3; z++) {
            boolean shell = x == -1 || y == -1 || z == -1 || x == 3 || y == 3 || z == 3;
            BlockState state = !shell ? Blocks.AIR.defaultBlockState() : y == -1 ? Blocks.IRON_BLOCK.defaultBlockState()
                    : y == 3 ? (x == 1 && z == 1 ? Blocks.SEA_LANTERN.defaultBlockState() : Blocks.WHITE_CONCRETE.defaultBlockState())
                    : y == 1 ? Blocks.GLASS.defaultBlockState() : Blocks.WHITE_CONCRETE.defaultBlockState();
            level.setBlockAndUpdate(in.offset(x, y, z), state);
        }
        BlockPos at = in.offset(-1, 1, 1);
        level.setBlockAndUpdate(at, RoomsContent.OXYGEN_SUPPLY.get().defaultBlockState());
        ((OxygenSupplyBlockEntity) level.getBlockEntity(at)).set(store);
        supplyAt = at;
        if (door) door(level, in, false);
    }
    private static void door(ServerLevel level, BlockPos in, boolean open) {
        BlockPos foot = in.offset(3, 0, 1);
        var door = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST).setValue(DoorBlock.OPEN, open);
        level.setBlock(foot, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), Block.UPDATE_CLIENTS);
        level.setBlock(foot.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS);
    }

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (serverFailure != null) { fail(serverFailure); serverFailure = null; }
        var player = game.player;
        if (player == null || game.level == null) return false;
        if (step >= 0 && ticks % 4 == 2) CosmosClientSmoke.server(RoomsSmoke::read);
        int t = mark > 0 ? ticks - mark : -1;
        switch (step) {
            case -1 -> {
                if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next("the Moon, no suit: a closed room built round the player fills, and the breath comes back");
                CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            }
            case 0 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> {
                    Oxygen.forced = true;
                    p.setGameMode(GameType.SURVIVAL);
                    strip(p);
                    p.setHealth(p.getMaxHealth());
                    p.getFoodData().setFoodLevel(20);
                    p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2), "cosmos tp moon");
                });
                if (!arrived(CelestialBodies.MOON_DIMENSION, 5)) return false;
                if (t == 50) {
                    say("on the Moon, no suit, 50 ticks on: breath %d of %d, in need of air %s, told of a room: %d", player.getAirSupply(), player.getMaxAirSupply(), Oxygen.airless(player), Rooms.clientState);
                    if (player.getAirSupply() > 300 - 25 || !Oxygen.airless(player)) fail("On the Moon without a suit or a room the breath must run down: " + player.getAirSupply());
                    if (SuitHud.airBounds() != null) fail("With no room round the player the AIR plate must not show");
                    airBefore = player.getAirSupply();
                    CosmosClientSmoke.server(p -> {
                        BlockPos in = BlockPos.containing(p.position()).offset(-1, 0, -1);
                        base = in;
                        habitat(p.serverLevel(), in, true, Rooms.STORE_FULL / 2);
                        p.teleportTo(p.serverLevel(), in.getX() + 1.5, in.getY(), in.getZ() + 1.5, Set.of(), 90, 0);
                    });
                }
                if (t == 130) {
                    say("a room built round the player 80 ticks ago: their game told %d (1: air), breathable %s; breath %d (it was %d); on the server the room %d (%d blocks, %.2f full), the store %d of %d, the lamp %s",
                            Rooms.clientState, Rooms.clientBreathable, player.getAirSupply(), airBefore, sRoom, sCells, sPressure, sStore, Rooms.STORE_FULL / 2, sLamp);
                    if (Rooms.clientState != Rooms.AIR || !Rooms.clientBreathable || Oxygen.airless(player)) fail("In a closed room with a supply the player's game must have air: told " + Rooms.clientState);
                    if (player.getAirSupply() != player.getMaxAirSupply()) fail("In the room the breath must come back: " + player.getAirSupply());
                    if (sRoom != 1 || sCells != 27 || sPressure != 1) fail("The server must have the room closed, 27 blocks, full: " + sRoom + ", " + sCells + ", " + sPressure);
                    int cost = Rooms.STORE_FULL / 2 - sStore;
                    if (cost < 27 * Rooms.CELL_OXYGEN || cost > 27 * Rooms.CELL_OXYGEN + 400) fail("Filling the room (and a few seconds' breath) must cost some 16,300 of the store: " + cost);
                    if (!sLamp.equals("sealed/2")) fail("The supply's lamp must be green, its gauge at two lights: " + sLamp);
                    if (sHealth < 20) fail("Nothing must hurt in the room: health " + sHealth);
                    if (SuitHud.airBounds() == null) fail("In a room, with no torso worn, the AIR plate must show");
                    CosmosClientSmoke.captureWithGui("rooms-moon-base.png");
                }
                if (t >= 140) {
                    BufferedImage image = shot(game, "rooms-moon-base.png");
                    int[] at = SuitHud.airBounds();
                    if (image == null && t < 260) return false;
                    if (image != null && at != null) {
                        double scale = game.getWindow().getGuiScale();
                        int lamp = image.getRGB((int) ((at[0] + 7.5) * scale), (int) ((at[1] + 6.5) * scale)), rim = image.getRGB((int) ((at[0] + 1.5) * scale), (int) ((at[1] + 6.5) * scale));
                        say("the AIR plate at %d, %d (GUI): its lamp drawn %06X (46E06A wanted), its brass %06X (DDAE4E)", at[0], at[1], lamp & 0xFFFFFF, rim & 0xFFFFFF);
                        if (!near(lamp, 0x46E06A, 24)) fail("The AIR plate's lamp must be green: " + Integer.toHexString(lamp & 0xFFFFFF) + " there");
                        if (!near(rim, 0xDDAE4E, 24)) fail("The AIR plate's brass frame must be drawn: " + Integer.toHexString(rim & 0xFFFFFF) + " there");
                    } else fail("The plate's shot was not taken");
                    next("the door opened: the air goes out; closed again, it comes back");
                }
            }
            case 1 -> {
                if (ticks == 1) { leakAt = 0; storeBefore = sStore; CosmosClientSmoke.server(p -> door(p.serverLevel(), base, true)); }
                if (leakAt == 0 && Rooms.clientState == Rooms.LEAK) {
                    leakAt = ticks;
                    say("the door opened: the player's game told the room is losing air %d ticks on (still breathable %s)", ticks, Rooms.clientBreathable);
                    if (!Rooms.clientBreathable) fail("A room just opened must still have air to breathe for a moment");
                }
                CosmosClientSmoke.require(leakAt > 0 || ticks < 60, "The door opened, the player's game was never told the room is losing air: told " + Rooms.clientState);
                if (leakAt > 0 && ticks == leakAt + 6) CosmosClientSmoke.captureWithGui("rooms-leak.png");
                if (ticks == 150) {
                    say("150 ticks open: their game told %d (0: no room), breath %d; on the server the room %d, the lamp %s, the store %d (%d before)", Rooms.clientState, player.getAirSupply(), sRoom, sLamp, sStore, storeBefore);
                    if (Rooms.clientState != Rooms.NONE || Rooms.clientBreathable || !Oxygen.airless(player)) fail("Left open, the room must be gone with its air: told " + Rooms.clientState);
                    if (player.getAirSupply() > 300 - 40) fail("With the air gone the breath must run down: " + player.getAirSupply());
                    if (sRoom != 0 || !sLamp.startsWith("open")) fail("The server must have no room, the lamp amber: " + sRoom + ", " + sLamp);
                    if (storeBefore - sStore > 200) fail("A room losing its air must not be filled from the store: " + (storeBefore - sStore) + " went");
                    storeBefore = sStore;
                    CosmosClientSmoke.server(p -> door(p.serverLevel(), base, false));
                }
                if (ticks == 260) {
                    say("the door closed 110 ticks ago: their game told %d, breath %d; the room %d, %.2f full; the store %d less", Rooms.clientState, player.getAirSupply(), sRoom, sPressure, storeBefore - sStore);
                    if (Rooms.clientState != Rooms.AIR || player.getAirSupply() != player.getMaxAirSupply()) fail("Closed again, the room must fill and the breath come back: told " + Rooms.clientState + ", breath " + player.getAirSupply());
                    if (storeBefore - sStore < 27 * Rooms.CELL_OXYGEN - 100) fail("Filling the emptied room again must cost the store its 16,200: " + (storeBefore - sStore));
                    if (sHealth < 20) fail("Half a minute of this must not have hurt: health " + sHealth);
                    next("the suit on in the room: not breathed from, but filled");
                }
            }
            case 2 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> {
                    p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(SuitContent.HELMET.get()));
                    p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(SuitContent.TORSO.get()));
                    p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(SuitContent.LEGS.get()));
                    p.setItemSlot(EquipmentSlot.FEET, new ItemStack(SuitContent.BOOTS.get()));
                    Suit.oxygen(Suit.torso(p), 10_000);
                    var spare = new ItemStack(SuitContent.OXYGEN_TANK.get());
                    Suit.oxygen(spare, 0);
                    p.getInventory().setItem(8, spare);
                });
                if (ticks == 20) storeBefore = sStore;
                if (ticks == 100) {
                    say("the suit on in the room for 100 ticks: its tank %d (10,000 put in), a spare %d (0 put in), breathing from the tank %s; the store %d less in the last 80",
                            sOxygen, sTank, Oxygen.onTank(player), storeBefore - sStore);
                    if (Oxygen.onTank(player)) fail("In a room's air the suit's tank must not be breathed from");
                    if (sOxygen < 10_000 + 3 * Rooms.TANK_FILL || sTank < 3 * Rooms.TANK_FILL) fail("In a room the suit's tank and a spare must fill, a minute's worth a second: " + sOxygen + ", " + sTank);
                    if (storeBefore - sStore < 3 * 2 * Rooms.TANK_FILL) fail("What fills them must come out of the store: " + (storeBefore - sStore));
                    if (SuitHud.bounds() == null) fail("The suit's gauges must show");
                    CosmosClientSmoke.captureWithGui("rooms-gauges.png");
                }
                if (ticks >= 110) {
                    BufferedImage image = shot(game, "rooms-gauges.png");
                    int[] at = SuitHud.bounds();
                    if (image == null && ticks < 230) return false;
                    if (image != null && at != null) {
                        double scale = game.getWindow().getGuiScale();
                        int air = image.getRGB((int) ((at[0] + 33.5) * scale), (int) ((at[1] + 29.5) * scale)), suit = image.getRGB((int) ((at[0] + 7.5) * scale), (int) ((at[1] + 29.5) * scale));
                        say("the gauges at %d, %d (GUI): the AIR lamp drawn %06X, the SUIT lamp %06X (46E06A wanted for both)", at[0], at[1], air & 0xFFFFFF, suit & 0xFFFFFF);
                        if (!near(air, 0x46E06A, 24)) fail("The gauges' AIR lamp must be green in a room: " + Integer.toHexString(air & 0xFFFFFF) + " there");
                        if (!near(suit, 0x46E06A, 24)) fail("The gauges' SUIT lamp must be green: " + Integer.toHexString(suit & 0xFFFFFF) + " there");
                    } else fail("The gauges' shot was not taken");
                    next("pictures: the block, the base from outside");
                }
            }
            case 3 -> {
                if (ticks == 5) CosmosClientSmoke.capture("rooms-block.png");
                if (ticks == 20) CosmosClientSmoke.server(p -> {
                    p.setGameMode(GameType.CREATIVE);
                    p.getAbilities().flying = true;
                    p.onUpdateAbilities();
                    Vec3 from = new Vec3(base.getX() + 8.5, base.getY() + 2.2, base.getZ() + 7.5), to = new Vec3(base.getX() + 1.5, base.getY() + 1.2, base.getZ() + 1.5);
                    Vec3 way = to.subtract(from.add(0, p.getEyeHeight(), 0));
                    float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)), pitch = (float) -Math.toDegrees(Math.atan2(way.y, Math.hypot(way.x, way.z)));
                    p.teleportTo(p.serverLevel(), from.x, from.y, from.z, Set.of(), yaw, pitch);
                });
                if (ticks == 50) CosmosClientSmoke.capture("rooms-moon-base-outside.png");
                if (ticks == 65) next("a cabin on a craft in space, going 100 blocks a second");
            }
            case 4 -> {
                if (ticks == 1) {
                    craft = null; supplyAt = null; leakAt = 0;
                    CosmosClientSmoke.server(p -> {
                        strip(p);
                        long time = p.level().getGameTime();
                        Vec3 middle = CelestialBodies.EARTH.center(time), from = CosmosCommand.before(CelestialBodies.EARTH, 20, time).subtract(middle);
                        Vec3 flat = new Vec3(from.x, 0, from.z).normalize().scale(CelestialBodies.EARTH.halfSize() * 20);
                        CosmosClientSmoke.toSpace(p, new Vec3(middle.x + flat.x, 100, middle.z + flat.z), 90, 0);
                        p.setDeltaMovement(Vec3.ZERO);
                        p.getAbilities().flying = true;
                        p.onUpdateAbilities();
                    });
                }
                if (ticks == 50) CosmosClientSmoke.server(p -> {
                    BlockPos in = BlockPos.containing(p.position()).offset(-1, 0, -1);
                    base = in;
                    habitat(p.serverLevel(), in, false, Rooms.STORE_FULL);
                });
                if (ticks == 115) CosmosClientSmoke.server(RoomsSmoke::assemble);
                if (ticks == 125) CosmosClientSmoke.server(RoomsSmoke::board);
                if (ticks == 150) { storeBefore = sStore; CosmosClientSmoke.server(p -> send(p, new Vec3(5, 0, 0))); }
                if (ticks == 240) {
                    long told = RoomsClient.told();
                    say("in the cabin of a craft going %.0f blocks a second, no suit: their game told the server their head is in %s of the craft; told back %d (1: air), breath %d, health %.1f; held to it %s; on the server the room %d (%d blocks, %.2f full), air %s, the lamp %s, the store %d less since it was sent",
                            SpaceCarry.drift().length() * 20, told == SableHead.NONE ? "no block" : BlockPos.of(told).toShortString(), Rooms.clientState, player.getAirSupply(), sHealth, SableCrew.onDeck(), sRoom, sCells, sPressure, sBreathes, sLamp, storeBefore - sStore);
                    if (told == SableHead.NONE) fail("Aboard a craft the player's game must tell the server which block of it their head is in");
                    if (Rooms.clientState != Rooms.AIR || !Rooms.clientBreathable || Oxygen.airless(player)) fail("In the cabin of a craft under way the player's game must have air: told " + Rooms.clientState);
                    if (sRoom != 1 || sCells != 27 || !sBreathes) fail("The server must have the player in the cabin's room, with air: " + sRoom + ", " + sCells + " blocks");
                    if (player.getAirSupply() != player.getMaxAirSupply() || sHealth < 20) fail("In the cabin the breath must be full and nothing hurt: " + player.getAirSupply() + ", health " + sHealth);
                    if (!(SpaceCarry.drift().length() * 20 > 80)) fail("The craft must be under way with the player: " + SpaceCarry.drift().length() * 20 + " blocks a second");
                    if (storeBefore - sStore > 400) fail("Made a craft, the cabin must keep its air: the store lost " + (storeBefore - sStore) + " besides a few seconds' breath");
                    CosmosClientSmoke.capture("rooms-cabin.png");
                }
                if (ticks == 340) {
                    say("200 ticks on (the deck's hold by now): told %d, breath %d, held %s; the server's room %d, air %s", Rooms.clientState, player.getAirSupply(), SableCrew.onDeck(), sRoom, sBreathes);
                    if (Rooms.clientState != Rooms.AIR || player.getAirSupply() != player.getMaxAirSupply() || !sBreathes) fail("Held by the cabin's deck the player must still have air: told " + Rooms.clientState + ", breath " + player.getAirSupply());
                    CosmosClientSmoke.server(p -> { if (supplyAt != null) p.serverLevel().setBlockAndUpdate(supplyAt.offset(4, 0, 0), Blocks.AIR.defaultBlockState()); });
                }
                if (ticks > 340 && leakAt == 0 && Rooms.clientState == Rooms.LEAK) {
                    leakAt = ticks;
                    say("a wall block out: told the cabin is losing air %d ticks on", ticks - 340);
                }
                CosmosClientSmoke.require(leakAt > 0 || ticks < 400, "A wall of the cabin out, the player's game was never told it is losing air: told " + Rooms.clientState);
                if (ticks == 490) {
                    say("150 ticks open: told %d, breath %d; the server's room %d, the lamp %s", Rooms.clientState, player.getAirSupply(), sRoom, sLamp);
                    if (Rooms.clientState != Rooms.NONE || !Oxygen.airless(player) || player.getAirSupply() > 300 - 40) fail("With the cabin open its air must be gone and the breath run down: told " + Rooms.clientState + ", breath " + player.getAirSupply());
                    if (sRoom != 0 || !sLamp.startsWith("open")) fail("The server must have no room in the open cabin, the lamp amber: " + sRoom + ", " + sLamp);
                    CosmosClientSmoke.server(p -> { if (supplyAt != null) p.serverLevel().setBlockAndUpdate(supplyAt.offset(4, 0, 0), Blocks.GLASS.defaultBlockState()); });
                }
                if (ticks == 600) {
                    say("the wall whole again 110 ticks: told %d, breath %d, health %.1f; the server's room %d, %.2f full", Rooms.clientState, player.getAirSupply(), sHealth, sRoom, sPressure);
                    if (Rooms.clientState != Rooms.AIR || player.getAirSupply() != player.getMaxAirSupply() || sRoom != 1) fail("Closed again, the cabin must fill and the breath come back: told " + Rooms.clientState + ", breath " + player.getAirSupply());
                    if (sHealth < 20) fail("None of this must have hurt: health " + sHealth);
                    next("done");
                }
            }
            default -> { return finish(game); }
        }
        return false;
    }

    private static void assemble(ServerPlayer player) {
        var level = player.serverLevel();
        BlockPos in = base;
        Room room = Rooms.at(level, in.offset(1, 1, 1));
        if (room == null || room.pressure() != 1) serverFailure = "Built in space, the cabin must be a full room before it is made a craft: " + (room == null ? "none" : room.pressure());
        var source = player.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        player.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                in.getX() - 1, in.getY() - 1, in.getZ() - 1, in.getX() + 3, in.getY() + 3, in.getZ() + 3));
    }
    private static void board(ServerPlayer player) {
        var level = player.serverLevel();
        var crafts = SubLevelContainer.getContainer(level);
        BlockPos in = base;
        ServerSubLevel sub = null;
        if (crafts != null) for (var any : crafts.getAllSubLevels())
            if (any instanceof ServerSubLevel found && found.logicalPose().position().distance(in.getX() + 1.5, in.getY() + 1.5, in.getZ() + 1.5) < 4) sub = found;
        if (sub == null) { serverFailure = "The cabin must have become a craft in space"; return; }
        craft = sub.getUniqueId();
        CraftGravity.exempt(sub, true);
        var blocks = sub.getPlot().getBoundingBox();
        if (blocks != null) for (BlockPos each : BlockPos.betweenClosed(blocks.minX(), blocks.minY(), blocks.minZ(), blocks.maxX(), blocks.maxY(), blocks.maxZ()))
            if (level.getBlockState(each).getBlock() instanceof OxygenSupplyBlock) supplyAt = each.immutable();
        if (supplyAt == null) { serverFailure = "The supply must be among the craft's blocks"; return; }
        Room room = Rooms.at(level, supplyAt.offset(2, 0, 0));
        System.out.println("COSMOS_SMOKE: rooms: the cabin made a craft ten ticks ago: its room " + (room == null ? "none" : room.size() + " blocks, " + room.pressure() + " full, on craft " + room.craft()));
        if (room == null || room.pressure() < 0.99f || !craft.equals(room.craft())) serverFailure = "Made a craft, the cabin must be the craft's room with the air it had: " + (room == null ? "none" : room.pressure() + " full");
        Vector3d at = new Vector3d(in.getX() + 1.5, in.getY(), in.getZ() + 1.5);
        player.setGameMode(GameType.SURVIVAL);
        player.setHealth(player.getMaxHealth());
        player.setAirSupply(player.getMaxAirSupply());
        player.teleportTo(level, at.x, at.y, at.z, Set.of(), 90, 0);
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        Vector3d spot = sub.logicalPose().transformPositionInverse(new Vector3d(at));
        ((PlayerFreezeExtension) player).sable$freezeTo(craft, spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(craft, spot)));
    }
    private static void send(ServerPlayer player, Vec3 velocity) {
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        if (crafts == null || craft == null || !(crafts.getSubLevel(craft) instanceof ServerSubLevel sub)) { serverFailure = "The craft must be in space to be sent along"; return; }
        var handle = RigidBodyHandle.of(sub);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(new Vector3d(velocity.x * 20, velocity.y * 20, velocity.z * 20), handle.getAngularVelocity(new Vector3d()).negate());
    }

    private static boolean finish(Minecraft game) {
        if (ticks == 1) CosmosClientSmoke.server(p -> {
            Oxygen.forced = null;
            p.setGameMode(GameType.CREATIVE);
            strip(p);
            p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2), "cosmos tp earth");
        });
        if (ticks < 80) return false;
        System.out.println("COSMOS_SMOKE: rooms: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
        CosmosClientSmoke.require(FAILURES.isEmpty(), "Sealed rooms: " + String.join("; ", FAILURES));
        return true;
    }
    private static void next(String what) {
        step++; ticks = 0; mark = 0;
        System.out.println("COSMOS_SMOKE: rooms step " + step + ": " + what);
    }
    private static void say(String format, Object... values) { System.out.println("COSMOS_SMOKE: rooms: " + String.format(Locale.ROOT, format, values)); }
    private static void fail(String what) {
        FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: rooms FAILURE: " + what);
    }
    private static boolean near(int rgb, int wanted, int by) {
        return Math.abs(((rgb >> 16) & 255) - ((wanted >> 16) & 255)) <= by && Math.abs(((rgb >> 8) & 255) - ((wanted >> 8) & 255)) <= by && Math.abs((rgb & 255) - (wanted & 255)) <= by;
    }
    private static BufferedImage shot(Minecraft game, String file) {
        Path path = game.gameDirectory.toPath().resolve("screenshots").resolve(file);
        if (!Files.exists(path)) return null;
        try { return ImageIO.read(path.toFile()); } catch (Exception partial) { return null; }
    }

    private RoomsSmoke() {}
}
