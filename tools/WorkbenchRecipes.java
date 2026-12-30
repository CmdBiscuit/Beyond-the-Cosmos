import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class WorkbenchRecipes {
    static final String MOD = "beyondthecosmos:";
    static final Map<String, String> TABS = new LinkedHashMap<>();
    static {
        tab("engines", "basic_thruster", "medium_thruster", "heavy_thruster", "solid_rocket_booster", "fusion_torch", "rcs_thruster", "titanium_rcs");
        tab("control", "control_panel", "thruster_linker", "survey_scanner");
        tab("landing", "drogue_chute", "main_chute", "supersonic_drogue_chute", "large_main_chute", "small_landing_strut", "landing_strut", "large_landing_strut",
                "small_side_landing_strut", "medium_side_landing_strut", "large_side_landing_strut", "landing_airbags", "heat_shield", "carbon_heat_shield");
        tab("structure", "pressure_hull", "aerogel_panel");
        tab("suit", "space_suit_helmet", "space_suit_torso", "space_suit_legs", "space_suit_boots", "oxygen_tank", "propellant_tank", "titanium_tanks",
                "cryogenic_tanks", "oxygen_candle", "heat_liner", "magnetic_boots", "electrolysis_kit", "fusion_pack");
        tab("power", "solar_panel", "tracking_solar_panel", "battery", "power_cable", "sealed_power_cable", "electrolyser", "fusion_reactor", "oxygen_supply");
        tab("materials", "carbon_fibre", "aerogel", "tholin_resin", "superalloy_ingot");
    }
    private static void tab(String tab, String... parts) { for (String part : parts) TABS.put(part, tab); }
    static final Set<String> STAY = Set.of("gunpowder_from_sulphur.json");
    static final Gson GSON = new Gson();

    record Converted(Path file, JsonArray conditions, String tab, Map<String, Integer> counts, Map<String, JsonElement> things,
                     String blueprint, JsonObject result) {}

    public static void main(String[] args) throws IOException {
        Path folder = Path.of(args.length > 0 && !args[0].startsWith("--") ? args[0] : "src/main/resources/data/beyondthecosmos/recipe");
        boolean check = List.of(args).contains("--check");
        var converted = new TreeMap<Path, Converted>();
        var problems = new ArrayList<String>();
        for (Path sub : List.of(folder, folder.resolve("without_create"))) {
            try (var files = Files.list(sub)) {
                for (Path file : files.sorted().toList()) {
                    if (!file.toString().endsWith(".json") || STAY.contains(file.getFileName().toString())) continue;
                    JsonObject recipe = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
                    String type = recipe.get("type").getAsString();
                    if (type.equals("beyondthecosmos:workbench")) { problems.add(file + ": already a Workbench recipe (run once only)"); continue; }
                    if (!type.equals("minecraft:crafting_shaped") && !type.equals("minecraft:crafting_shapeless")) continue;
                    converted.put(file, convert(file, recipe, problems));
                }
            }
        }
        var deleted = new ArrayList<Path>();
        for (var entry : List.copyOf(converted.entrySet())) {
            Path file = entry.getKey();
            String name = file.getFileName().toString();
            if (!name.endsWith("_without_blueprint.json")) continue;
            Path withBlueprint = file.resolveSibling(name.replace("_without_blueprint.json", ".json"));
            Converted with = converted.get(withBlueprint), without = entry.getValue();
            if (with == null || with.blueprint() == null) { problems.add(file + ": no blueprint recipe beside it to fold into"); continue; }
            if (!with.counts().equals(without.counts()))
                problems.add(file + ": takes " + without.counts() + ", but its blueprint recipe takes " + with.counts() + " besides the blueprint");
            if (!with.result().equals(without.result())) problems.add(file + ": makes " + without.result() + ", its blueprint recipe " + with.result());
            converted.remove(file);
            deleted.add(file);
        }
        Path alloy = folder.resolve("superalloy_ingot.json"), alloyWithout = folder.resolve("without_create").resolve("superalloy_ingot.json");
        Converted alloyRecipe = converted.remove(alloyWithout);
        if (alloyRecipe == null) problems.add(alloyWithout + ": missing (the superalloy's recipe without Create)");
        else {
            converted.put(alloy, new Converted(alloy, new JsonArray(), alloyRecipe.tab(), alloyRecipe.counts(), alloyRecipe.things(), null, alloyRecipe.result()));
            deleted.add(alloyWithout);
        }
        if (!problems.isEmpty()) {
            problems.forEach(problem -> System.out.println("PROBLEM: " + problem));
            System.out.println("Nothing written.");
            System.exit(1);
        }
        for (var recipe : converted.values()) {
            System.out.printf("%-58s %-10s %s%s -> %s%n", folder.relativize(recipe.file()), recipe.tab(), recipe.counts(),
                    recipe.blueprint() == null ? "" : " + " + recipe.blueprint(), recipe.result());
            if (!check) Files.writeString(recipe.file(), write(recipe), StandardCharsets.UTF_8);
        }
        for (Path file : deleted) {
            System.out.println("folded in, deleted: " + folder.relativize(file));
            if (!check) Files.delete(file);
        }
        System.out.println(converted.size() + " Workbench recipes" + (check ? " (checked only, nothing written)" : " written") + ", " + deleted.size() + " folded in");
    }

    static Converted convert(Path file, JsonObject recipe, List<String> problems) {
        var counts = new LinkedHashMap<String, Integer>();
        var things = new LinkedHashMap<String, JsonElement>();
        if (recipe.get("type").getAsString().equals("minecraft:crafting_shaped")) {
            JsonObject key = recipe.getAsJsonObject("key");
            for (JsonElement row : recipe.getAsJsonArray("pattern"))
                for (char letter : row.getAsString().toCharArray()) {
                    if (letter == ' ') continue;
                    JsonElement thing = key.get(String.valueOf(letter));
                    if (thing == null) { problems.add(file + ": letter " + letter + " not in its key"); continue; }
                    count(thing, counts, things);
                }
        } else for (JsonElement thing : recipe.getAsJsonArray("ingredients")) count(thing, counts, things);
        String blueprint = null;
        for (String thing : List.copyOf(counts.keySet())) {
            JsonElement element = things.get(thing);
            if (element.isJsonObject() && element.getAsJsonObject().has("item")
                    && element.getAsJsonObject().get("item").getAsString().startsWith(MOD + "blueprint_")) {
                if (blueprint != null || counts.get(thing) != 1) problems.add(file + ": more than one blueprint in its grid");
                blueprint = element.getAsJsonObject().get("item").getAsString();
                counts.remove(thing);
                things.remove(thing);
            }
        }
        JsonObject result = recipe.getAsJsonObject("result");
        String made = result.get("id").getAsString();
        String part = made.startsWith(MOD + "blueprint_") ? null : made.substring(made.indexOf(':') + 1);
        String tab = part == null ? "blueprints" : TABS.get(part);
        if (tab == null) problems.add(file + ": makes " + made + ", which has no tab in the parts list (TABS)");
        if (counts.isEmpty()) problems.add(file + ": takes nothing but a blueprint");
        var conditions = new JsonArray();
        if (recipe.has("neoforge:conditions"))
            for (JsonElement condition : recipe.getAsJsonArray("neoforge:conditions")) if (!isBlueprintCondition(condition)) conditions.add(condition);
        return new Converted(file, conditions, tab, counts, things, blueprint, result);
    }

    static boolean isBlueprintCondition(JsonElement condition) {
        JsonObject object = condition.getAsJsonObject();
        String type = object.get("type").getAsString();
        if (type.equals("beyondthecosmos:blueprints_needed")) return true;
        return type.equals("neoforge:not") && isBlueprintCondition(object.get("value"));
    }

    static void count(JsonElement thing, Map<String, Integer> counts, Map<String, JsonElement> things) {
        String key = GSON.toJson(thing);
        counts.merge(key, 1, Integer::sum);
        things.putIfAbsent(key, thing);
    }

    static String write(Converted recipe) {
        var out = new StringBuilder("{\n");
        if (!recipe.conditions().isEmpty()) out.append("  \"neoforge:conditions\": ").append(GSON.toJson(recipe.conditions())).append(",\n");
        out.append("  \"type\": \"beyondthecosmos:workbench\",\n");
        out.append("  \"tab\": \"").append(recipe.tab()).append("\",\n");
        out.append("  \"ingredients\": [\n");
        int i = 0;
        for (var entry : recipe.counts().entrySet()) {
            JsonElement thing = recipe.things().get(entry.getKey());
            JsonObject sized;
            if (thing.isJsonArray()) {
                sized = new JsonObject();
                sized.addProperty("type", "neoforge:compound");
                sized.add("children", thing.deepCopy());
            } else sized = thing.getAsJsonObject().deepCopy();
            sized.addProperty("count", entry.getValue());
            out.append("    ").append(GSON.toJson(sized).replace(",\"", ", \"").replace("\":", "\": ").replace("{", "{ ").replace("}", " }"));
            out.append(++i < recipe.counts().size() ? ",\n" : "\n");
        }
        out.append("  ],\n");
        if (recipe.blueprint() != null) out.append("  \"blueprint\": \"").append(recipe.blueprint()).append("\",\n");
        out.append("  \"result\": ").append(GSON.toJson(recipe.result()).replace(",\"", ", \"").replace("\":", "\": ").replace("{", "{ ").replace("}", " }")).append("\n");
        return out.append("}\n").toString();
    }
}
