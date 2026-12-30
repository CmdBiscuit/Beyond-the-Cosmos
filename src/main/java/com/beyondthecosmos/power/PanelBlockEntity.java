package com.beyondthecosmos.power;

import com.beyondthecosmos.power.sable.SablePower;
import com.beyondthecosmos.space.CosmosConfig;
import java.util.Locale;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/** A solar panel of either kind. */
public abstract class PanelBlockEntity extends PowerNode {
    private static final boolean SABLE = ModList.get().isLoaded("sable");
    private double rate, carry;
    private long nextLook = Long.MIN_VALUE;
    private double strength, angle, shade;
    private String why = "";
    private boolean onCraft;

    protected PanelBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    public abstract double rating();
    protected abstract double angleShare(Vec3 toSun, Vec3 facing);
    protected abstract Vec3 cells();
    protected void seen(Vec3 toSun, boolean lit) {}

    protected Vec3 facing() {
        Direction facing = getBlockState().hasProperty(BlockStateProperties.FACING) ? getBlockState().getValue(BlockStateProperties.FACING) : Direction.UP;
        return Vec3.atLowerCornerOf(facing.getNormal());
    }

    int produce(ServerLevel level) {
        long now = level.getGameTime();
        if (now >= nextLook || now < nextLook - 40) {
            look(level);
            nextLook = now + (onCraft ? 10 : 20);
        }
        carry += rate;
        int whole = (int) carry;
        carry -= whole;
        return whole;
    }

    public void look(ServerLevel level) {
        Vec3 point = cells(), place = point;
        UnaryOperator<Vec3> toBlock = UnaryOperator.identity();
        onCraft = false;
        if (SABLE) {
            var placed = SablePower.placed(level, worldPosition, point);
            if (placed != null) {
                place = placed.place();
                toBlock = placed.toCraft();
                onCraft = true;
            }
        }
        Sunlight.Light light = Sunlight.at(level, place);
        Vec3 toSun = toBlock.apply(light.toSun()).normalize(), face = facing();
        strength = light.strength();
        why = light.why();
        if (strength <= 0) {
            rate = angle = shade = 0;
            seen(toSun, false);
            return;
        }
        if (light.diffuse()) {
            Vec3 up = toBlock.apply(new Vec3(0, 1, 0)).normalize();
            angle = Math.max(0, (1 + face.dot(up)) / 2);
            shade = Shade.toward(level, worldPosition, point, up);
        } else {
            angle = angleShare(toSun, face);
            shade = angle > 0 ? Shade.toward(level, worldPosition, point, toSun) : 0;
            if (angle <= 0) why = "faces_away";
            else if (shade <= 0) why = "shaded";
        }
        rate = rating() * strength * angle * shade * CosmosConfig.get(CosmosConfig.SOLAR_OUTPUT);
        seen(toSun, true);
    }

    public double rate() { return rate; }
    public double strength() { return strength; }
    public double angle() { return angle; }
    public double shade() { return shade; }
    public String why() { return why; }
    public boolean onCraft() { return onCraft; }

    Component says() {
        String key = getBlockState().getBlock().getDescriptionId();
        if (strength <= 0 || rate <= 0 && !why.isEmpty())
            return Component.translatable("message.beyondthecosmos.solar_panel." + (why.isEmpty() ? "dark" : why), Component.translatable(key));
        return Component.translatable("message.beyondthecosmos.solar_panel.making", Component.translatable(key), fe(rate),
                percent(strength), percent(angle * shade));
    }
    static String fe(double rate) { return rate >= 100 ? Long.toString(Math.round(rate)) : String.format(Locale.ROOT, "%.1f", rate); }
    static String percent(double share) {
        double p = 100 * share;
        return p >= 10 ? Long.toString(Math.round(p)) : String.format(Locale.ROOT, p >= 1 ? "%.1f" : "%.2f", p);
    }
}
