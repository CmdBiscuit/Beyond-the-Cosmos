package com.beyondthecosmos.client.space;

import net.minecraft.client.Camera;
import net.neoforged.bus.api.Event;
import org.joml.Matrix4f;

/** Client game-bus extension point for atmosphere, solar glow, and other later effects. */
public final class RenderSpaceEffectsEvent extends Event {
    public enum Phase { BEFORE_BODIES, AFTER_BODIES }
    private final Phase phase;
    private final SpaceScene scene;
    private final Camera camera;
    private final float partialTick;
    private final Matrix4f modelView;
    private final Matrix4f projection;

    public RenderSpaceEffectsEvent(Phase phase, SpaceScene scene, Camera camera, float partialTick,
                                  Matrix4f modelView, Matrix4f projection) {
        this.phase = phase;
        this.scene = scene;
        this.camera = camera;
        this.partialTick = partialTick;
        this.modelView = new Matrix4f(modelView);
        this.projection = new Matrix4f(projection);
    }
    public Phase getPhase() { return phase; }
    public SpaceScene getScene() { return scene; }
    public Camera getCamera() { return camera; }
    public float getPartialTick() { return partialTick; }
    public Matrix4f getModelViewMatrix() { return new Matrix4f(modelView); }
    public Matrix4f getProjectionMatrix() { return new Matrix4f(projection); }
}
