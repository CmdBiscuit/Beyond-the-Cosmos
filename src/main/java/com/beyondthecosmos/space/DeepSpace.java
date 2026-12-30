package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.sable.CraftShift;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;

/** Deep space's rules: which group goes into which slot of space's dimension, and when. */
public final class DeepSpace {
    private static final boolean OFF = "false".equalsIgnoreCase(System.getProperty("beyondthecosmos.deepSpace", "true"));
    public static volatile boolean inGameTests;
    public static volatile boolean paused;
    static final double TOGETHER = 512;
    static final double JOIN = 50_000;
    public static final double OUT = 1.02;
    public static volatile double SLIDE = 800_000;
    public static volatile int letGoAfter = 1200;
    private static final int EVERY = 5;
    private static int ticks;

    static boolean on(MinecraftServer server) {
        return !OFF && !paused && (inGameTests || !(server instanceof GameTestServer));
    }
    public static int lastGroups, wanted;

    private record Member(@Nullable ServerPlayer player, List<UUID> crafts, Vec3 local, Vec3 place, SpaceFrame.Slot slot, boolean held, @Nullable UUID aboard) {
        UUID key() { return player != null ? player.getUUID() : crafts.get(0); }
    }
    private record Found(List<Member> members, UUID key, Set<SpaceFrame.Slot> slots, int players) {
        boolean held() { for (var member : members) if (member.held()) return true; return false; }
    }

    static void decide(MinecraftServer server, ServerLevel space, long time) {
        if (!on(server) || ++ticks % EVERY != 0) return;
        List<Found> groups = groups(members(space, time));
        lastGroups = groups.size();
        boolean rails = Rails.wanted(), allOn = true;
        int waiting = Rails.WAIT;
        String waitingFor = "";
        List<Rails.Riding> riding = new ArrayList<>();
        for (Found group : groups) {
            if (through(space, group, time)) {
                if (rails) allOn = false;
                continue;
            }
            SpaceFrame.Slot current = group.slots().size() == 1 ? group.slots().iterator().next() : null;
            boolean railed = current != null && current.rail() != null && !RockSlots.is(current);
            boolean alone = group.players() == 0;
            Member falls = rails || railed ? falls(group) : null;
            if (group.held()) {
                SpaceShift.drop(group.key());
                if (rails && falls != null) {
                    var rail = falls.slot().rail();
                    Vec3 goes = falls.player() != null ? falls.player().getKnownMovement() : CraftShift.velocity(space, falls.crafts()).scale(1 / 20.0);
                    boolean on = rail != null && goes.distanceTo(rail.drift()) < 0.025;
                    if (on) riding.add(new Rails.Riding(falls.slot(), group.players() > 0, name(space, group)));
                    else allOn = false;
                    StringBuilder in = new StringBuilder();
                    for (var slot : group.slots()) in.append(in.isEmpty() ? "" : ", ").append(slot.id());
                    String stands = name(space, group) + ": just moved, in " + in + ", going by " + (falls.player() != null ? "a player" : "a craft") + " in " + falls.slot().id()
                            + (on ? ": on its rail" : rail == null ? ": not on a rail" : String.format(Locale.ROOT, ": %.3f blocks a tick off its slot's going", goes.distanceTo(rail.drift())));
                    if (!stands.equals(STANDS.put(group.key(), stands))) BeyondTheCosmos.LOGGER.info("Rails: {}", stands);
                }
                continue;
            }
            if (current == null) {
                if (rails && falls != null) allOn = false;
                falls = null;
            }
            if (RockSlots.is(current) && RockSlots.keeps(current, places(group), OUT, time)) {
                Vec3 goes = falls == null ? Vec3.ZERO : falls.player() != null ? falls.player().getKnownMovement()
                        : CraftShift.velocity(space, falls.crafts()).scale(1 / 20.0);
                if (!rails || goes.length() < 0.025) {
                    if (rails) riding.add(new Rails.Riding(current, group.players() > 0, name(space, group)));
                    Rails.forget(group.key());
                    SpaceShift.drop(group.key());
                    continue;
                }
            }
            SpaceFrame.Slot target = null;
            if (falls != null) {
                Vec3 local = falls.player() != null ? falls.player().getKnownMovement().scale(20) : CraftShift.velocity(space, falls.crafts());
                Vec3 velocity = falls.slot().trueVelocity(local, time);
                boolean leftBe = false;
                boolean onIt = railed && local.scale(1 / 20.0).distanceTo(current.rail().drift()) < 0.025;
                if (onIt && rails && !Rails.riding(current) && local.scale(1 / 20.0).distanceTo(current.rail().drift()) >= Rails.EXACT) onIt = false;
                boolean slid = false;
                if (railed) for (var member : group.members())
                    slid |= Math.abs(member.local().x - current.middle().x) > SLIDE || Math.abs(member.local().z - current.middle().z) > SLIDE;
                SpaceFrame.Slot byRock = null;
                if (railed && !rails) {
                    int rock = RockSlots.near(group.key(), places(group), time);
                    if (rock >= 0) byRock = RockSlots.open(server, rock, time);
                }
                if (byRock != null) {
                    target = byRock;
                    Rails.forget(group.key());
                } else if (railed && !slid && (onIt || !rails)) {
                    target = current;
                    Rails.forget(group.key());
                } else if (railed && slid && (onIt || !rails)) {
                    SpaceFrame.Slot already = SpaceShift.wanted(group.key());
                    target = already != null && already.rail() != null ? already
                            : onIt ? SpaceSlots.openRail(server, current.rail(), falls.place(), time) : rail(server, group, falls, velocity, local, time);
                } else {
                    Boolean pushed = Rails.pushed(group.key(), time, falls.place(), velocity);
                    boolean air = false;
                    for (var kind : Atmosphere.KINDS) air |= Atmosphere.inAir(kind.body(), falls.place(), time);
                    if (air) {
                        allOn = false;
                        if (waiting != Rails.AIR || !alone) waitingFor = alone ? name(space, group) : "";
                        waiting = Rails.AIR;
                    } else if (pushed == null) allOn = false;
                    else if (pushed && alone) leftBe = true;
                    else if (pushed) { allOn = false; waiting = Math.max(waiting, Rails.THRUST); }
                    else target = rail(server, group, falls, velocity, local, time);
                    if (target == null && railed && !slid) target = current;
                    else if (target == null && railed) target = rail(server, group, falls, velocity, local, time);
                }
                boolean on = rails && onIt && target != null && (target == current || slid);
                if (on) riding.add(new Rails.Riding(current, group.players() > 0, name(space, group)));
                else if (rails && !leftBe) allOn = false;
                if (rails) {
                    int crafts = 0;
                    for (var member : group.members()) crafts += member.crafts().size();
                    StringBuilder in = new StringBuilder();
                    for (var slot : group.slots()) in.append(in.isEmpty() ? "" : ", ").append(slot.id());
                    String stands = name(space, group) + ": " + group.players() + " player(s), " + crafts + " craft(s) in " + in + ", going by " + (falls.player() != null ? "a player" : "a craft")
                            + (on && target != current ? ": on its rail, sliding on into " + target.id() : on ? ": on its rail" : target != null && target != current ? ": going onto " + target.id()
                            : leftBe ? ": pushed, nobody near: left as it is" : waiting == Rails.AIR ? ": in air" : waiting == Rails.THRUST ? ": pushed" : ": not seen long enough");
                    if (!stands.equals(STANDS.put(group.key(), stands))) BeyondTheCosmos.LOGGER.info("Rails: {} ({} blocks a second in its slot)", stands,
                            String.format(Locale.ROOT, "%.2f", local.length()));
                }
            } else Rails.forget(group.key());
            if (target == null && current == null) target = meeting(group);
            if (target == null) target = target(server, group, groups, time);
            if (target == null) continue;
            boolean there = group.slots().size() == 1 && group.slots().contains(target);
            if (there) { SpaceShift.drop(group.key()); continue; }
            if (!target.equals(SpaceShift.wanted(group.key()))) wanted++;
            SpaceShift.want(shifted(group), target, time);
        }
        if (rails) Rails.found(riding, allOn, waiting, waitingFor);
        if (ticks % 20 == 0) letGo(server, space, time);
    }

    private static SpaceShift.Group shifted(Found group) {
        List<ServerPlayer> players = new ArrayList<>();
        List<UUID> crafts = new ArrayList<>();
        for (var member : group.members()) {
            if (member.player() != null) players.add(member.player());
            crafts.addAll(member.crafts());
        }
        return new SpaceShift.Group(group.key(), players, crafts);
    }
    private static boolean through(ServerLevel space, Found group, long time) {
        if (SpaceShift.goingThrough(group.key())) return true;
        if (group.held()) return false;
        for (var member : group.members()) {
            Vec3 local = member.player() != null ? member.player().getKnownMovement().scale(20)
                    : ModList.get().isLoaded("sable") ? CraftShift.velocity(space, member.crafts()) : Vec3.ZERO;
            CelestialBody mouth = WormholeTransit.goingInto(member.place(), member.slot().trueVelocity(local, time), time);
            if (mouth == null) continue;
            WormholeTransit.goThrough(shifted(group), mouth, member.place(), time, name(space, group));
            return true;
        }
        return false;
    }

    private static final Map<UUID, String> STANDS = new HashMap<>();
    @Nullable private static Member falls(Found group) {
        for (var member : group.members()) if (!member.crafts().isEmpty()) return member;
        for (var member : group.members())
            if (member.player() != null && !OtherFlight.flies(member.player()) && !member.player().isPassenger()) return member;
        return null;
    }
    @Nullable private static SpaceFrame.Slot rail(MinecraftServer server, Found group, Member falls, Vec3 velocity, Vec3 local, long time) {
        SpaceFrame.Slot already = SpaceShift.wanted(group.key());
        if (already != null && already.rail() != null) return already;
        return SpaceSlots.openRail(server, SpaceTime.at(time), falls.place(), velocity, CelestialBodies.dayAhead(time), time, local.scale(1 / 20.0));
    }
    private static String name(ServerLevel space, Found group) {
        for (var member : group.members()) if (member.player() != null) return member.player().getName().getString();
        if (ModList.get().isLoaded("sable"))
            for (var member : group.members()) {
                String name = CraftShift.name(space, member.crafts());
                if (name != null) return name;
            }
        return "a craft";
    }
    @Nullable private static SpaceFrame.Slot meeting(Found group) {
        Map<SpaceFrame.Slot, Integer> players = new LinkedHashMap<>();
        for (var member : group.members()) players.merge(member.slot(), member.player() != null ? 1 : 0, Integer::sum);
        SpaceFrame.Slot best = null;
        int most = 0;
        for (var entry : players.entrySet()) most = Math.max(most, entry.getValue());
        for (var entry : players.entrySet())
            if (best == null && entry.getKey().rail() != null && entry.getValue() == most) best = entry.getKey();
        return best;
    }

    @Nullable private static SpaceFrame.Slot target(MinecraftServer server, Found group, List<Found> groups, long time) {
        List<Vec3> places = places(group);
        for (var member : group.members())
            if (RockSlots.is(member.slot()) && RockSlots.keeps(member.slot(), places, OUT, time)) return member.slot();
        int rock = RockSlots.near(group.key(), places, time);
        if (rock >= 0) {
            SpaceFrame.Slot slot = RockSlots.open(server, rock, time);
            if (slot != null) return slot;
        }
        for (var member : group.members()) {
            CelestialBody world = SpaceFrame.world(member.slot());
            if (world != null && within(world, member.place(), OUT, time)) return member.slot();
        }
        for (var member : group.members()) {
            CelestialBody world = home(member.place(), time);
            if (world != null && crewed(group) && keepsDecksOut(world, member.slot(), time)) continue;
            if (world != null) return SpaceFrame.of(world);
        }
        SpaceFrame.Slot current = group.slots().size() == 1 ? group.slots().iterator().next() : null;
        if (current != null && current.rail() != null && !RockSlots.is(current)) return current;
        if (current != null && current.deep()) {
            for (var member : group.members())
                if (Math.abs(member.local().x - current.middle().x) > SLIDE || Math.abs(member.local().z - current.middle().z) > SLIDE)
                    return deep(server, group, groups, current, time);
            for (Found other : groups) {
                if (other == group || other.held() || other.slots().size() != 1) continue;
                SpaceFrame.Slot there = other.slots().iterator().next();
                if (!there.deep() || there.equals(current) || distance(group, other) > JOIN) continue;
                boolean goes = group.players() < other.players() || group.players() == other.players() && group.key().compareTo(other.key()) > 0;
                if (goes && fits(there, group, time)) return there;
            }
            return current;
        }
        return deep(server, group, groups, null, time);
    }

    public static final double MOST_DECK_DV = 40;
    public static boolean keepsDecksOut(CelestialBody world, SpaceFrame.Slot from, double time) {
        if (CelestialBodies.planetMoon(world) || CelestialBodies.gargantuaPlanet(world)) return true;
        SpaceFrame.Slot to = SpaceFrame.of(world);
        return to.follows() != null && from.velocity(time).subtract(to.velocity(time)).length() > MOST_DECK_DV;
    }

    private static boolean crewed(Found group) {
        for (var member : group.members()) if (member.player() != null && member.aboard() != null) return true;
        return false;
    }

    @Nullable private static SpaceFrame.Slot deep(MinecraftServer server, Found group, List<Found> groups, @Nullable SpaceFrame.Slot leaving, long time) {
        SpaceFrame.Slot already = SpaceShift.wanted(group.key());
        if (already != null && already.deep() && !already.equals(leaving) && holds(already, group, time)) return already;
        for (Found other : groups) {
            if (other == group || other.slots().size() != 1) continue;
            SpaceFrame.Slot there = other.slots().iterator().next();
            if (there.deep() && !there.equals(leaving) && distance(group, other) <= JOIN && fits(there, group, time)) return there;
        }
        Vec3 sum = Vec3.ZERO;
        for (var member : group.members()) sum = sum.add(member.place());
        return SpaceSlots.open(server, sum.scale(1.0 / group.members().size()));
    }

    private static boolean fits(SpaceFrame.Slot slot, Found group, long time) {
        for (var member : group.members()) {
            Vec3 local = slot.toLocal(member.place(), time);
            if (Math.abs(local.x - slot.middle().x) > 0.9 * SLIDE || Math.abs(local.z - slot.middle().z) > 0.9 * SLIDE) return false;
        }
        return true;
    }

    private static boolean holds(SpaceFrame.Slot slot, Found group, long time) {
        for (var member : group.members()) if (!slot.holds(slot.toLocal(member.place(), time))) return false;
        return true;
    }

    public static double hold(CelestialBody world, double time) {
        double far = Gravity.far(world, time);
        var slot = SpaceFrame.of(world);
        if (CelestialBodies.planetMoon(world)) far = Math.max(far, MOON_VIEW * world.halfSize());
        if (world == CelestialBodies.EARTH) return Math.min(far, SpaceFrame.EARTH_HOLD);
        return slot.follows() == null ? far : Math.min(far, SpaceFrame.hold(slot));
    }
    public static final double MOON_VIEW = 12;
    public static boolean within(CelestialBody world, Vec3 place, double factor, double time) {
        double far = hold(world, time) * factor;
        return world.center(time).distanceToSqr(place) < far * far;
    }
    @Nullable public static CelestialBody home(Vec3 place, double time) {
        if (Gargantua.holds(place)) {
            for (var world : GARGANTUA_HOMES) if (within(world, place, 1, time)) return world;
            return null;
        }
        if (within(CelestialBodies.WORMHOLE, place, 1, time)) return CelestialBodies.WORMHOLE;
        CelestialBody moon = nearMoonOf(CelestialBodies.SATURN, MoonsKeep.SATURN, place, time);
        if (moon == null) moon = nearMoonOf(CelestialBodies.JUPITER, MoonsKeep.JUPITER, place, time);
        if (moon != null) return moon;
        CelestialBody best = null;
        double strongest = 0;
        for (var body : Gravity.PLANETS) {
            double far = hold(body, time), distance2 = body.center(time).distanceToSqr(place);
            if (distance2 >= far * far) continue;
            double pull = Gravity.mu(body) / Math.max(1, distance2);
            if (pull > strongest) { strongest = pull; best = body; }
        }
        return best;
    }

    private static final List<CelestialBody> GARGANTUA_HOMES = List.of(CelestialBodies.FAR_WORMHOLE, CelestialBodies.PANTAGRUEL,
            CelestialBodies.PANURGE, CelestialBodies.THELEME);
    private static final class MoonsKeep {
        static final double SATURN = out(CelestialBodies.SATURN_MOONS), JUPITER = out(CelestialBodies.JUPITER_MOONS);
        private static double out(List<CelestialBody> moons) {
            double most = 0;
            for (var moon : moons) most = Math.max(most, CelestialBodies.moonOrbit(moon.id()).farthest() + hold(moon, 0));
            return 1.01 * most;
        }
    }
    @Nullable private static CelestialBody nearMoonOf(CelestialBody planet, double most, Vec3 place, double time) {
        Vec3 from = place.subtract(planet.center(time));
        double out2 = from.lengthSqr();
        if (out2 > most * most) return null;
        double out = Math.sqrt(out2);
        for (var moon : CelestialBodies.moonsOf(planet)) {
            MoonOrbit orbit = CelestialBodies.moonOrbit(moon.id());
            double far = hold(moon, time);
            if (out < orbit.nearest() - far || out > orbit.farthest() + far) continue;
            if (orbit.fromParent(time).distanceToSqr(from) < far * far) return moon;
        }
        return null;
    }

    @Nullable public static SpaceFrame.Slot slotFor(MinecraftServer server, Vec3 place, double time) {
        CelestialBody world = home(place, time);
        if (world != null) return SpaceFrame.of(world);
        for (SpaceFrame.Slot open : SpaceFrame.deepSlots()) {
            Vec3 local = open.toLocal(place, time);
            if (Math.abs(local.x - open.middle().x) <= 0.9 * SLIDE && Math.abs(local.z - open.middle().z) <= 0.9 * SLIDE) return open;
        }
        SpaceFrame.Slot opened = SpaceSlots.open(server, place);
        if (opened != null) SpaceSlots.entered(opened);
        return opened;
    }

    private static List<Vec3> places(Found group) {
        List<Vec3> places = new ArrayList<>();
        for (var member : group.members()) places.add(member.place());
        return places;
    }
    private static double distance(Found one, Found other) {
        double nearest = Double.POSITIVE_INFINITY;
        for (var a : one.members()) for (var b : other.members()) nearest = Math.min(nearest, a.place().distanceTo(b.place()));
        return nearest;
    }

    private static List<Member> members(ServerLevel space, long time) {
        List<Member> members = new ArrayList<>();
        for (ServerPlayer player : space.players()) {
            if (!player.isAlive()) continue;
            Vec3 local = player.position();
            var slot = SpaceFrame.at(local);
            boolean held = player.isPassenger() && !SpaceShift.ridesAlong(player) || SpaceShift.asked(player) || slot.equals(SpaceFrame.TEST)
                    || SpaceShift.justMoved(player.getUUID(), time);
            UUID aboard = ModList.get().isLoaded("sable") ? CraftShift.aboard(player) : null;
            members.add(new Member(player, List.of(), local, slot.toTrue(local, time), slot, held, aboard));
        }
        if (ModList.get().isLoaded("sable"))
            for (var craft : CraftShift.all(space)) {
                var slot = SpaceFrame.at(craft.local());
                boolean held = slot.equals(SpaceFrame.TEST);
                for (UUID id : craft.crafts()) held |= SpaceShift.justMoved(id, time);
                members.add(new Member(null, craft.crafts(), craft.local(), slot.toTrue(craft.local(), time), slot, held, null));
            }
        return members;
    }

    private static List<Found> groups(List<Member> members) {
        int n = members.size();
        int[] root = new int[n];
        for (int i = 0; i < n; i++) root[i] = i;
        for (int i = 0; i < n; i++)
            for (int j = i + 1; j < n; j++)
                if (members.get(i).place().distanceToSqr(members.get(j).place()) <= TOGETHER * TOGETHER || crewOf(members.get(i), members.get(j))
                        || crewOf(members.get(j), members.get(i))) root[find(root, i)] = find(root, j);
        Map<Integer, List<Member>> byRoot = new HashMap<>();
        for (int i = 0; i < n; i++) byRoot.computeIfAbsent(find(root, i), r -> new ArrayList<>()).add(members.get(i));
        List<Found> groups = new ArrayList<>();
        for (var list : byRoot.values()) {
            UUID key = null;
            int players = 0;
            Set<SpaceFrame.Slot> slots = new LinkedHashSet<>();
            for (var member : list) {
                slots.add(member.slot());
                if (member.player() != null) {
                    players++;
                    if (key == null || member.player().getUUID().compareTo(key) < 0) key = member.player().getUUID();
                }
            }
            if (key == null) for (var member : list) if (key == null || member.key().compareTo(key) < 0) key = member.key();
            groups.add(new Found(list, key, slots, players));
        }
        return groups;
    }
    private static boolean crewOf(Member one, Member other) {
        return one.aboard() != null && other.crafts().contains(one.aboard());
    }
    private static int find(int[] root, int i) {
        while (root[i] != i) { root[i] = root[root[i]]; i = root[i]; }
        return i;
    }

    private static final Map<String, Long> EMPTY = new HashMap<>();
    private static void letGo(MinecraftServer server, ServerLevel space, long time) {
        for (SpaceFrame.Slot slot : SpaceFrame.deepSlots()) {
            if (SpaceShift.goingInto(slot) || occupied(space, slot) || SpaceSlots.away(server, slot)) { EMPTY.remove(slot.id()); continue; }
            long since = EMPTY.computeIfAbsent(slot.id(), id -> time);
            if (time - since < letGoAfter) continue;
            if (kept(server, space, slot)) { EMPTY.put(slot.id(), time); continue; }
            EMPTY.remove(slot.id());
            SpaceSlots.close(server, slot);
        }
    }

    static boolean occupied(ServerLevel space, SpaceFrame.Slot slot) {
        for (ServerPlayer player : space.players()) if (slot.holds(player.position())) return true;
        for (Entity entity : space.getAllEntities()) if (entity != null && slot.holds(entity.position())) return true;
        if (ModList.get().isLoaded("sable"))
            for (var craft : CraftShift.all(space)) if (slot.holds(craft.local())) return true;
        return false;
    }

    private static final Pattern REGION_FILE = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.(mca|slvlr)");
    private static boolean kept(MinecraftServer server, ServerLevel space, SpaceFrame.Slot slot) {
        Path folder = DimensionType.getStorageFolder(space.dimension(), server.getWorldPath(LevelResource.ROOT));
        double minX = slot.middle().x - slot.reach(), maxX = slot.middle().x + slot.reach();
        double minZ = slot.middle().z - slot.reach(), maxZ = slot.middle().z + slot.reach();
        for (String kind : List.of("region", "entities", "sublevels")) {
            Path files = folder.resolve(kind);
            if (!Files.isDirectory(files)) continue;
            try (var list = Files.list(files)) {
                for (Path file : (Iterable<Path>) list::iterator) {
                    var match = REGION_FILE.matcher(file.getFileName().toString());
                    if (!match.matches()) continue;
                    double x = Integer.parseInt(match.group(1)) * 512.0, z = Integer.parseInt(match.group(2)) * 512.0;
                    if (!(x + 512 > minX && x < maxX && z + 512 > minZ && z < maxZ)) continue;
                    long size = Files.size(file);
                    if (size <= (match.group(3).equals("slvlr") ? 4096 : 8192)) continue;
                    BeyondTheCosmos.LOGGER.info("Deep space: slot {} kept: {} holds something ({} bytes)", slot.id(), folder.relativize(file), size);
                    return true;
                }
            } catch (IOException failed) {
                BeyondTheCosmos.LOGGER.warn("Deep space: could not look through {}; keeping slot {}", files, slot.id(), failed);
                return true;
            }
        }
        return false;
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
    static final class Events {
        @SubscribeEvent static void stopped(ServerStoppedEvent event) { EMPTY.clear(); }
        private Events() {}
    }

    private DeepSpace() {}
}
