package com.beyondthecosmos.client.map;

import com.beyondthecosmos.client.space.BeltSky;
import com.beyondthecosmos.space.Belt;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/** The belt's rocks the map tracks. */
public final class BeltTracking {
    public static final int TRACKED = 24;
    public static final int NAMED = 3;
    private static volatile List<Integer> rocks = List.of();

    public static List<Integer> tracked(Vec3 player, double time) {
        BeltSky.look(player, time);
        List<Integer> list = new ArrayList<>();
        for (var near : BeltSky.near()) {
            if (list.size() >= TRACKED) break;
            list.add(near.rock());
        }
        rocks = list;
        return list;
    }
    public static List<Integer> last() { return rocks; }
    public static void forget() { rocks = List.of(); }

    static Component described(int rock) {
        return Component.translatable("map.beyondthecosmos.rock." + Belt.kind(rock).name().toLowerCase(Locale.ROOT),
                String.format(Locale.ROOT, "%,d", Math.round(Belt.size(rock))));
    }
    private BeltTracking() {}
}
