package com.beyondthecosmos.smoke;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.gametest.framework.GameTestHelper;

/** A GameTest as steps that each wait for what they need. */
public final class TestSteps {
    private record Step(String what, int after, BooleanSupplier ready, Supplier<String> why, Runnable action) {}
    private final GameTestHelper helper;
    private final int most;
    private final Runnable cleanUp;
    private final List<Step> steps = new ArrayList<>();
    private int next, last;
    private boolean over;

    public TestSteps(GameTestHelper helper, int most, Runnable cleanUp) {
        this.helper = helper;
        this.most = most;
        this.cleanUp = cleanUp;
    }
    public TestSteps then(String what, int after, BooleanSupplier ready, Runnable action) { return then(what, after, ready, null, action); }
    public TestSteps then(String what, int after, BooleanSupplier ready, Supplier<String> why, Runnable action) {
        steps.add(new Step(what, after, ready, why, action));
        return this;
    }
    public TestSteps then(String what, int after, Runnable action) { return then(what, after, () -> true, action); }

    public void start() {
        for (int t = 1; t <= most; t++) {
            int tick = t;
            helper.runAfterDelay(t, () -> look(tick));
        }
    }

    private void look(int tick) {
        if (over) return;
        try {
            if (next < steps.size()) {
                Step step = steps.get(next);
                if (tick - last >= step.after() && step.ready().getAsBoolean()) {
                    step.action().run();
                    next++;
                    last = tick;
                }
            }
            if (next == steps.size()) {
                over = true;
                cleanUp.run();
                helper.succeed();
            } else if (tick >= most) {
                over = true;
                Step late = steps.get(next);
                String why = "";
                if (late.why() != null) {
                    try { why = ": " + late.why().get(); } catch (RuntimeException unknown) { why = ": (" + unknown + ")"; }
                }
                cleanUp.run();
                helper.fail("The step \"" + late.what() + "\" never came in " + most + " ticks" + why);
            }
        } catch (RuntimeException | Error failed) {
            if (!over) {
                over = true;
                try { cleanUp.run(); } catch (RuntimeException ignored) { }
            }
            throw failed;
        }
    }
}
