package ravex.modules.movement;

import ravex.modules.annotations.Module;
import ravex.modules.annotations.Parameter;

@Module(name = "LiquidControl", category = "Movement")
public class LiquidControl {
    @Parameter(name = "Water")
    public boolean water = true;
    @Parameter(name = "Lava")
    public boolean lava = true;
    @Parameter(name = "Others")
    public boolean others = true;

    @Parameter(name = "Collision", group = true)
    public boolean collisionGroup = false;
    @Parameter(name = "WaterCollision", visible = "collisionGroup")
    public boolean waterCollision = true;
    @Parameter(name = "LavaCollision", visible = "collisionGroup")
    public boolean lavaCollision = true;
    @Parameter(name = "OthersCollision", visible = "collisionGroup")
    public boolean othersCollision = true;
    @Parameter(name = "WaterMode", modes = {"None", "Solid", "Surface"}, visible = "collisionGroup")
    public String waterMode = "None";
    @Parameter(name = "LavaMode", modes = {"None", "Solid", "Surface"}, visible = "collisionGroup")
    public String lavaMode = "None";
    @Parameter(name = "OthersMode", modes = {"None", "Solid", "Surface"}, visible = "collisionGroup")
    public String othersMode = "None";
    @Parameter(name = "SurfaceHeight", min = 0.5, max = 1.0, step = 0.05, visible = "collisionGroup")
    public double surfaceHeight = 0.875;

    @Parameter(name = "Physics", group = true)
    public boolean physicsGroup = false;
    @Parameter(name = "WaterPhysics", visible = "physicsGroup")
    public boolean waterPhysics = true;
    @Parameter(name = "LavaPhysics", visible = "physicsGroup")
    public boolean lavaPhysics = true;
    @Parameter(name = "WaterPush", visible = "physicsGroup")
    public boolean waterPush = true;
    @Parameter(name = "LavaPush", visible = "physicsGroup")
    public boolean lavaPush = true;

    @Parameter(name = "Overlay", group = true)
    public boolean overlayGroup = false;
    @Parameter(name = "WaterOverlay", visible = "overlayGroup")
    public boolean waterOverlay = true;
    @Parameter(name = "LavaOverlay", visible = "overlayGroup")
    public boolean lavaOverlay = true;
}
