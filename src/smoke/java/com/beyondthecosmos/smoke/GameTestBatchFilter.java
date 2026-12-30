package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.TestFunction;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

/** Development aid: -PgameTestBatches=a,b runs only those GameTest batches. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class GameTestBatchFilter {
    @SubscribeEvent
    @SuppressWarnings("unchecked")
    public static void aboutToStart(ServerAboutToStartEvent event) {
        String wanted = System.getProperty("beyondthecosmos.gametest.batches", ""), named = System.getProperty("beyondthecosmos.gametest.tests", "");
        if ((wanted.isBlank() && named.isBlank()) || !(event.getServer() instanceof GameTestServer server)) return;
        List<TestFunction> functions;
        try {
            Field field = GameTestServer.class.getDeclaredField("testFunctions");
            field.setAccessible(true);
            functions = (List<TestFunction>) field.get(server);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("The GameTest batches can't be chosen: GameTestServer.testFunctions can't be read", e);
        }
        int all = functions.size();
        if (!wanted.isBlank()) {
            Set<String> batches = names(wanted);
            Set<String> there = functions.stream().map(TestFunction::batchName).collect(Collectors.toCollection(TreeSet::new));
            Set<String> unknown = batches.stream().filter(name -> !there.contains(name)).collect(Collectors.toCollection(TreeSet::new));
            if (!unknown.isEmpty()) throw new IllegalArgumentException("No GameTest batch named " + unknown + " (-PgameTestBatches); the batches are " + there);
            functions.removeIf(function -> !batches.contains(function.batchName()));
            System.out.println("COSMOS_TEST: GameTest batches " + batches + " alone (-PgameTestBatches): " + functions.size() + " of " + all + " tests");
        }
        if (!named.isBlank()) {
            Set<String> tests = names(named);
            Set<String> unknown = tests.stream().filter(name -> functions.stream().noneMatch(function -> is(function, name)))
                    .collect(Collectors.toCollection(TreeSet::new));
            if (!unknown.isEmpty()) throw new IllegalArgumentException("No GameTest named " + unknown + " (-Dbeyondthecosmos.gametest.tests) in the batches chosen");
            int before = functions.size();
            functions.removeIf(function -> tests.stream().noneMatch(name -> is(function, name)));
            System.out.println("COSMOS_TEST: GameTests " + tests + " alone (-Dbeyondthecosmos.gametest.tests): " + functions.size() + " of " + before + " tests");
        }
    }
    private static Set<String> names(String list) {
        return Arrays.stream(list.split(",")).map(String::trim).filter(name -> !name.isEmpty()).collect(Collectors.toCollection(TreeSet::new));
    }
    private static boolean is(TestFunction function, String name) {
        String whole = function.testName();
        return whole.equalsIgnoreCase(name) || whole.toLowerCase(Locale.ROOT).endsWith("." + name.toLowerCase(Locale.ROOT));
    }

    private GameTestBatchFilter() {}
}
