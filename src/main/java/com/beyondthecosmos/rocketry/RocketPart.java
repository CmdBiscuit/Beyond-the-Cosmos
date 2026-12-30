package com.beyondthecosmos.rocketry;

import java.util.UUID;
import org.jetbrains.annotations.Nullable;

/** A part a rocket control panel flies, paired with it by the thruster linker. */
public interface RocketPart {
    @Nullable UUID network();
    void pair(@Nullable UUID panel);
}
