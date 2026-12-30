package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.workbench.WorkbenchScreen;
import com.beyondthecosmos.ores.OresContent;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.workbench.WorkbenchBlock;
import com.beyondthecosmos.workbench.WorkbenchContent;
import com.beyondthecosmos.workbench.WorkbenchRecipe;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class WorkbenchSmoke {
    private static int step, ticks;
    private static long shownAt;
    private static volatile BlockPos bench;
    private static volatile boolean built;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        WorkbenchScreen screen = game.screen instanceof WorkbenchScreen open ? open : null;
        var inventory = game.player.getInventory();
        switch (step) {
            case 0 -> {
                if (ticks == 20) {
                    built = false;
                    CosmosClientSmoke.server(WorkbenchSmoke::build);
                }
                if (ticks > 20 && built) next();
                CosmosClientSmoke.require(ticks < 600, "The bench was never set up");
            }
            case 1 -> {
                if (ticks == 60) CosmosClientSmoke.capture("workbench-world.png");
                if (ticks > 63 && !CosmosClientSmoke.capturing()) next();
                CosmosClientSmoke.require(ticks < 600, "The picture of the bench was never taken");
            }
            case 2 -> {
                if (ticks == 10) picture(game, "hand");
                if (ticks == 14) next();
            }
            case 3 -> {
                if (ticks == 1) inventory.selected = 8;
                if (ticks == 6) {
                    var hit = new BlockHitResult(Vec3.atCenterOf(bench).add(0, 0.5, 0), Direction.UP, bench, false);
                    var result = game.gameMode.useItemOn(game.player, InteractionHand.MAIN_HAND, hit);
                    CosmosClientSmoke.require(game.screen instanceof WorkbenchScreen, "Right-clicked, the bench must open its parts list: " + result + ", " + game.screen);
                    mark();
                    next();
                }
            }
            case 4 -> {
                if (!drawn()) break;
                CosmosClientSmoke.require(screen != null, "The parts list must stay open");
                var parts = screen.parts();
                CosmosClientSmoke.require(screen.tab() == WorkbenchRecipe.Tab.ENGINES && parts.contains(id("medium_thruster")) && !parts.contains(id("heavy_thruster")) && screen.locked() > 0,
                        "The list must open on its engines, the medium thruster shown for its blueprint held, the heavy one not: " + parts + ", " + screen.locked() + " more locked");
                picture(game, "01-engines");
                click(screen, screen.partAt(parts.indexOf(id("medium_thruster"))));
                CosmosClientSmoke.require(id("medium_thruster").equals(screen.pickedPart()), "Clicked, the medium thruster must be picked: " + screen.pickedPart());
                mark();
                next();
            }
            case 5 -> {
                if (!drawn()) break;
                CosmosClientSmoke.require(screen != null, "The parts list must stay open");
                picture(game, "02-picked");
                Button make = buttons(screen).get(0);
                CosmosClientSmoke.require(make.visible && make.active, "With what it takes in the inventory, Make must be pressable");
                click(screen, new int[] {make.getX() + 4, make.getY() + 4});
                next();
            }
            case 6 -> {
                int titanium = inventory.countItem(OresContent.TITANIUM_INGOT.get()), basic = inventory.countItem(RocketryContent.BASIC_THRUSTER_ITEM.get());
                boolean made = inventory.countItem(RocketryContent.MEDIUM_THRUSTER_ITEM.get()) > 0;
                if (!made || titanium > 0 || basic > 0) {
                    CosmosClientSmoke.require(ticks < 100, made ? "Made, it must have taken the titanium and the basic thruster: " + titanium + " titanium and " + basic
                            + " basic thrusters left" : "The medium thruster was never made");
                    break;
                }
                CosmosClientSmoke.require(inventory.countItem(OresContent.BLUEPRINT_MEDIUM_THRUSTER.get()) == 1,
                        "Made, it must have kept the blueprint: " + inventory.countItem(OresContent.BLUEPRINT_MEDIUM_THRUSTER.get()));
                mark();
                next();
            }
            case 7 -> {
                if (!drawn()) break;
                CosmosClientSmoke.require(screen != null, "The parts list must stay open");
                picture(game, "03-made");
                click(screen, screen.tabAt(WorkbenchRecipe.Tab.POWER));
                var parts = screen.parts();
                CosmosClientSmoke.require(screen.tab() == WorkbenchRecipe.Tab.POWER && parts.contains(id("power_cable")), "Clicked, the power tab must open, the cable in it: " + parts);
                click(screen, screen.partAt(parts.indexOf(id("power_cable"))));
                mark();
                next();
            }
            case 8 -> {
                if (!drawn()) break;
                CosmosClientSmoke.require(screen != null, "The parts list must stay open");
                picture(game, "04-power");
                Button many = buttons(screen).get(1);
                CosmosClientSmoke.require(many.visible && many.active, "With enough for three makings, the stack's button must be pressable: " + many.getMessage().getString());
                click(screen, new int[] {many.getX() + 4, many.getY() + 4});
                next();
            }
            case 9 -> {
                Item cable = BuiltInRegistries.ITEM.get(id("power_cable"));
                if (inventory.countItem(cable) < 36 || inventory.countItem(Items.DRIED_KELP) > 0 || inventory.countItem(Items.COPPER_INGOT) > 0) {
                    CosmosClientSmoke.require(ticks < 100, "The cables were never made, taking the kelp and copper: " + inventory.countItem(cable) + " cables, "
                            + inventory.countItem(Items.DRIED_KELP) + " kelp, " + inventory.countItem(Items.COPPER_INGOT) + " copper");
                    break;
                }
                CosmosClientSmoke.require(inventory.countItem(cable) == 36 && inventory.countItem(Items.DRIED_KELP) == 0 && inventory.countItem(Items.COPPER_INGOT) == 0,
                        "A stack's worth must make as many as there is for (36 cables), taking it all: " + inventory.countItem(cable));
                mark();
                next();
            }
            case 10 -> {
                if (!drawn()) break;
                CosmosClientSmoke.require(screen != null, "The parts list must stay open");
                picture(game, "05-cables");
                click(screen, screen.tabAt(WorkbenchRecipe.Tab.SUIT));
                CosmosClientSmoke.require(screen.tab() == WorkbenchRecipe.Tab.SUIT && screen.locked() > 0, "The suit's tab must open, its blueprints' parts waiting: " + screen.locked());
                mark();
                next();
            }
            case 11 -> {
                if (!drawn()) break;
                CosmosClientSmoke.require(screen != null, "The parts list must stay open");
                picture(game, "06-suit");
                click(screen, screen.tabAt(WorkbenchRecipe.Tab.BLUEPRINTS));
                CosmosClientSmoke.require(screen.parts().equals(List.of(id("blueprint_medium_thruster_copy"))) && screen.locked() == 12,
                        "Of the blueprints' copies only the one held must show, twelve waiting: " + screen.parts() + ", " + screen.locked());
                mark();
                next();
            }
            case 12 -> {
                if (!drawn()) break;
                picture(game, "07-blueprints");
                CosmosClientSmoke.server(player -> player.connection.teleport(player.getX() + 30, player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
                next();
            }
            case 13 -> {
                if (game.screen instanceof WorkbenchScreen) {
                    CosmosClientSmoke.require(ticks < 100, "Walked away from, the parts list must close");
                    break;
                }
                System.out.println("COSMOS_SMOKE: workbench: placed and seen, its parts list opened by a right click, a medium thruster made with its blueprint kept, "
                        + "36 cables as a stack's worth, the suit's and the blueprints' tabs seen, the list closed on walking away");
                step = 0;
                ticks = 0;
                return true;
            }
            default -> { return true; }
        }
        return false;
    }

    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        BlockPos feet = player.blockPosition();
        BlockPos vise = feet.offset(-1, 0, -3);
        for (int x = -4; x <= 4; x++) for (int z = -6; z <= 2; z++) {
            for (int y = 0; y <= 4; y++) level.setBlock(feet.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(feet.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        var state = WorkbenchContent.WORKBENCH.get().defaultBlockState().setValue(WorkbenchBlock.FACING, Direction.SOUTH);
        level.setBlock(vise, state.setValue(WorkbenchBlock.HALF, WorkbenchBlock.Half.VISE), Block.UPDATE_CLIENTS);
        level.setBlock(vise.east(), state.setValue(WorkbenchBlock.HALF, WorkbenchBlock.Half.PRINT), Block.UPDATE_ALL);
        bench = vise.immutable();
        level.setDayTime(6000);
        level.setWeatherParameters(6000, 0, false, false);
        var inventory = player.getInventory();
        inventory.clearContent();
        inventory.setItem(0, new ItemStack(WorkbenchContent.WORKBENCH_ITEM.get()));
        inventory.setItem(1, new ItemStack(OresContent.TITANIUM_INGOT.get(), 5));
        inventory.setItem(2, new ItemStack(RocketryContent.BASIC_THRUSTER_ITEM.get()));
        inventory.setItem(3, new ItemStack(OresContent.BLUEPRINT_MEDIUM_THRUSTER.get()));
        inventory.setItem(4, new ItemStack(Items.DRIED_KELP, 18));
        inventory.setItem(5, new ItemStack(Items.COPPER_INGOT, 9));
        inventory.setItem(6, new ItemStack(Items.IRON_INGOT, 12));
        inventory.selected = 0;
        player.connection.teleport(vise.getX() + 1.0, feet.getY(), vise.getZ() + 3.6, 180, 15);
        built = true;
    }

    private static void picture(Minecraft game, String name) {
        String file = "workbench-" + name + ".png";
        Screenshot.grab(game.gameDirectory, file, game.getMainRenderTarget(), message -> {
            CosmosClientSmoke.CAPTURES.incrementAndGet();
            System.out.println("COSMOS_SMOKE: captured " + file);
        });
    }
    private static void click(WorkbenchScreen screen, int[] at) { screen.mouseClicked(at[0], at[1], 0); }
    private static List<Button> buttons(WorkbenchScreen screen) {
        var buttons = new ArrayList<Button>();
        for (var child : screen.children()) if (child instanceof Button button) buttons.add(button);
        return buttons;
    }
    private static ResourceLocation id(String name) { return CelestialBodies.id(name); }
    private static void mark() { shownAt = CosmosClientSmoke.framesDrawn(); }
    private static boolean drawn() { return ticks >= 3 && CosmosClientSmoke.framesDrawn() >= shownAt + 4; }
    private static void next() { step++; ticks = 0; System.out.println("COSMOS_SMOKE: workbench step " + step); }

    private WorkbenchSmoke() {}
}
