package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.workbench.Workbench;
import com.beyondthecosmos.workbench.WorkbenchRecipe;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.GameType;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RecipeGameTests {
    static final boolean CREATE = ModList.get().isLoaded("create");

    static Optional<RecipeHolder<?>> recipe(RecipeManager recipes, String name) {
        var own = recipes.byKey(CelestialBodies.id(name));
        return own.isPresent() || CREATE ? own : recipes.byKey(CelestialBodies.id("without_create/" + name));
    }

    private record Part(String recipe, String item, int count) {}
    private static final List<Part> PARTS = List.of(new Part("basic_thruster", "basic_thruster", 1), new Part("rcs_thruster", "rcs_thruster", 2),
            new Part("control_panel", "control_panel", 1), new Part("thruster_linker", "thruster_linker", 1), new Part("drogue_chute", "drogue_chute", 1),
            new Part("main_chute", "main_chute", 1), new Part("heat_shield", "heat_shield", 6), new Part("solid_rocket_booster", "solid_rocket_booster", 1));

    @GameTest(template = "empty", batch = "recipes")
    public static void the_parts_of_creates_parts_are_made_with_create_and_without_it(GameTestHelper helper) {
        var level = helper.getLevel();
        var recipes = level.getServer().getRecipeManager();
        Player maker = helper.makeMockPlayer(GameType.SURVIVAL);
        List<String> made = new ArrayList<>();
        for (Part part : PARTS) {
            var own = recipes.byKey(CelestialBodies.id(part.recipe()));
            var twin = recipes.byKey(CelestialBodies.id("without_create/" + part.recipe()));
            helper.assertTrue(own.isPresent() == CREATE, part.recipe() + ": its recipe of Create's parts must be there " + (CREATE ? "with Create installed" : "only with Create installed") + ": " + own.isPresent());
            helper.assertTrue(twin.isPresent() == !CREATE, part.recipe() + ": its recipe without Create (without_create/" + part.recipe() + ") must be there "
                    + (CREATE ? "only without Create" : "without Create installed") + ": " + twin.isPresent());
            made.add((CREATE ? "" : "without_create/") + check(helper, maker, (CREATE ? own : twin).orElseThrow(), part, CREATE));
        }
        var alloy = recipes.byKey(CelestialBodies.id("superalloy_ingot"));
        helper.assertTrue(alloy.isPresent() && recipes.byKey(CelestialBodies.id("without_create/superalloy_ingot")).isEmpty(),
                "The superalloy must have the bench's one recipe, with Create or without it");
        made.add(check(helper, maker, alloy.get(), new Part("superalloy_ingot", "superalloy_ingot", 3), false));
        System.out.println("COSMOS_TEST: recipes: " + (CREATE ? "with Create installed, " : "without Create, ") + made.size() + " parts made at the Workbench: " + String.join("; ", made));
        helper.succeed();
    }

    private static String check(GameTestHelper helper, Player maker, RecipeHolder<?> holder, Part part, boolean ofCreate) {
        String type = String.valueOf(BuiltInRegistries.RECIPE_TYPE.getKey(holder.value().getType()));
        helper.assertTrue(holder.value() instanceof WorkbenchRecipe, part.recipe() + " must be made at the Workbench, not by " + type);
        var recipe = (WorkbenchRecipe) holder.value();
        ItemStack result = recipe.result();
        String item = String.valueOf(BuiltInRegistries.ITEM.getKey(result.getItem()));
        helper.assertTrue(item.equals("beyondthecosmos:" + part.item()) && result.getCount() == part.count(),
                part.recipe() + " must make " + part.count() + " " + part.item() + ", not " + result.getCount() + " " + item);
        List<String> things = new ArrayList<>();
        for (var ingredient : recipe.ingredients()) {
            helper.assertTrue(ingredient.ingredient().getItems().length > 0 && ingredient.count() > 0, part.recipe() + ": a thing in its recipe is no item at all");
            things.add(ingredient.count() + " " + BuiltInRegistries.ITEM.getKey(ingredient.ingredient().getItems()[0].getItem()));
        }
        if (ofCreate) helper.assertTrue(things.stream().anyMatch(t -> t.contains(" create:")), part.recipe() + ": with Create installed it must be made of Create's parts, not " + things);
        else for (String thing : things)
            helper.assertTrue(thing.contains(" minecraft:") || thing.contains(" beyondthecosmos:"), part.recipe() + ": it must be made of Minecraft's things and the mod's own, not " + thing);
        var inventory = maker.getInventory();
        inventory.clearContent();
        for (var ingredient : recipe.ingredients()) inventory.add(ingredient.ingredient().getItems()[0].copyWithCount(ingredient.count()));
        helper.assertTrue(Workbench.times(inventory, recipe, 2) == 1, part.recipe() + ": the bench must make it once from just its things: " + things);
        for (ItemStack stack : inventory.items) {
            if (!recipe.ingredients().get(0).ingredient().test(stack)) continue;
            stack.shrink(1);
            break;
        }
        helper.assertTrue(Workbench.times(inventory, recipe, 1) == 0, part.recipe() + ": one short, the bench must not make it");
        inventory.clearContent();
        return part.recipe() + " (" + String.join(", ", things) + (recipe.blueprint().isPresent() ? ", its blueprint kept" : "") + ")";
    }

    private RecipeGameTests() {}
}
