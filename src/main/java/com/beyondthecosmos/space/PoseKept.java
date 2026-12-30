package com.beyondthecosmos.space;

/** A player whose pose stays as it is for some ticks. */
public interface PoseKept {
    void cosmos$keepPose(int ticks);
    int ACROSS = 20;
}