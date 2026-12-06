package ravex.modules.render;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.annotations.Module;
import ravex.modules.annotations.Parameter;

@Module(name = "TunnelESP", category = "Render")
public class TunnelESP {
    private static final BlockPos.MutableBlockPos BP = new BlockPos.MutableBlockPos();
    private static final int MAX_TUNNEL_WIDTH = 3;
    private static final int MAX_SCAN_STEPS = 420_000;

    @Parameter(name = "Range", min = 8, max = 128, step = 4)
    public double tunnelRange = 48;

    @Parameter(name = "MaxY", min = -64, max = 320, step = 8)
    public double tunnelMaxY = 320;

    @Parameter(name = "MinY", min = -64, max = 320, step = 8)
    public double tunnelMinY = -64;

    @Parameter(name = "Color", color = true)
    public int tunnelColor = 0x9940A9F8;

    @Parameter(name = "Filled")
    public boolean tunnelFilled = true;

    @Parameter(name = "Wireframe")
    public boolean tunnelWireframe = true;

    @Parameter(name = "Update", min = 5, max = 60, step = 5)
    public double tunnelUpdateInterval = 10;

    @Parameter(name = "ThroughWalls")
    public boolean tunnelThroughWalls = true;

    @Parameter(name = "MaxBlocks", min = 64, max = 4096, step = 64)
    public double tunnelMaxBlocks = 1536;

    private volatile List<BlockPos> tunnelBlocks = Collections.emptyList();
    private int tunnelTick = 0;

    public void onEnable() {
        tunnelTick = 0;
    }

    public void onTick() {
        var mc = MinecraftWrapper.getWrapper();
        ClientLevel level = mc.getLevel();
        if (mc.getPlayer() == null || level == null) {
            tunnelBlocks = Collections.emptyList();
            return;
        }
        int interval = Math.max(1, (int) tunnelUpdateInterval);
        if (tunnelTick > 0 && tunnelTick < interval) {
            tunnelTick++;
            return;
        }
        tunnelTick = 1;

        List<BlockPos> result = new ArrayList<>();
        BlockPos center = mc.getPlayer().blockPosition();
        int cx = center.getX();
        int cy = center.getY();
        int cz = center.getZ();
        int r = (int) tunnelRange;
        int minY = Math.min((int) tunnelMinY, (int) tunnelMaxY);
        int maxY = Math.max((int) tunnelMinY, (int) tunnelMaxY);
        int worldBottom = Math.max(minY, level.getMinY() + 1);
        int worldTop = Math.min(maxY, level.getMaxY() - 3);
        int limit = Math.max(1, (int) tunnelMaxBlocks);

        int steps = 0;
        for (int dist = 0; dist <= r && result.size() < limit && steps < MAX_SCAN_STEPS; dist++) {
            for (int dx = -dist; dx <= dist && result.size() < limit && steps < MAX_SCAN_STEPS; dx++) {
                for (int dz = -dist; dz <= dist && result.size() < limit && steps < MAX_SCAN_STEPS; dz++) {
                    if (Math.abs(dx) != dist && Math.abs(dz) != dist) continue;
                    int x = cx + dx;
                    int z = cz + dz;
                    int chunkX = x >> 4;
                    int chunkZ = z >> 4;
                    if (!level.hasChunk(chunkX, chunkZ)) continue;

                    LevelChunk chunk = level.getChunk(chunkX, chunkZ);
                    int surfaceY = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15);
                    int colTop = Math.min(worldTop, surfaceY - 2);
                    if (colTop < worldBottom) continue;

                    int startY = Math.max(worldBottom, Math.min(colTop, cy));
                    int maxDy = Math.max(colTop - startY, startY - worldBottom);
                    for (int dy = 0; dy <= maxDy && result.size() < limit && steps < MAX_SCAN_STEPS; dy++) {
                        int y1 = startY + dy;
                        if (y1 <= colTop) {
                            steps++;
                            if (isTunnel(level, x, y1, z)) {
                                result.add(new BlockPos(x, y1, z));
                                if (result.size() >= limit) break;
                            }
                        }
                        if (dy != 0) {
                            int y2 = startY - dy;
                            if (y2 >= worldBottom) {
                                steps++;
                                if (isTunnel(level, x, y2, z)) {
                                    result.add(new BlockPos(x, y2, z));
                                    if (result.size() >= limit) break;
                                }
                            }
                        }
                    }
                }
            }
        }
        tunnelBlocks = result;
    }

    private boolean isTunnel(ClientLevel level, int x, int y, int z) {
        if (!isTunnelCell(level, x, y, z)) return false;

        // Check North-South corridor (axis = Z, side walls along X)
        if (matchesAxisTunnel(level, x, y, z, 0, 1, 1, 0)) return true;
        // Check East-West corridor (axis = X, side walls along Z)
        if (matchesAxisTunnel(level, x, y, z, 1, 0, 0, 1)) return true;

        return false;
    }

    /**
     * Checks whether (x, y, z) belongs to a roofed corridor running along (axisX, axisZ)
     * with perpendicular cross-section width 1..MAX_TUNNEL_WIDTH bounded by solid walls
     * on both sides, extending at least 2 blocks along the corridor axis.
     */
    private boolean matchesAxisTunnel(ClientLevel level, int x, int y, int z,
                                      int axisX, int axisZ, int sideX, int sideZ) {
        int negSpan = 0;
        while (negSpan < MAX_TUNNEL_WIDTH && isTunnelCell(level, x - sideX * (negSpan + 1), y, z - sideZ * (negSpan + 1))) {
            negSpan++;
        }
        int posSpan = 0;
        while (posSpan < MAX_TUNNEL_WIDTH && isTunnelCell(level, x + sideX * (posSpan + 1), y, z + sideZ * (posSpan + 1))) {
            posSpan++;
        }
        int width = 1 + negSpan + posSpan;
        if (width > MAX_TUNNEL_WIDTH) return false;

        // Both sides immediately outside the cross-section must be solid walls
        if (!isSolidWall(level, x - sideX * (negSpan + 1), y, z - sideZ * (negSpan + 1))) return false;
        if (!isSolidWall(level, x + sideX * (posSpan + 1), y, z + sideZ * (posSpan + 1))) return false;

        // Corridor must continue at least 1 more step forward or backward with matching side walls
        int len = 1;
        if (matchesCrossSection(level, x + axisX, y, z + axisZ, sideX, sideZ, negSpan, posSpan)) len++;
        if (len < 2 && matchesCrossSection(level, x - axisX, y, z - axisZ, sideX, sideZ, negSpan, posSpan)) len++;
        return len >= 2;
    }

    private boolean matchesCrossSection(ClientLevel level, int x, int y, int z,
                                        int sideX, int sideZ, int negSpan, int posSpan) {
        for (int s = -negSpan; s <= posSpan; s++) {
            if (!isTunnelCell(level, x + sideX * s, y, z + sideZ * s)) return false;
        }
        return isSolidWall(level, x - sideX * (negSpan + 1), y, z - sideZ * (negSpan + 1))
            && isSolidWall(level, x + sideX * (posSpan + 1), y, z + sideZ * (posSpan + 1));
    }

    private boolean isTunnelCell(ClientLevel level, int x, int y, int z) {
        // Walkable floor, 2-block passable headroom, and a solid ceiling at y+2 or y+3 (covers 1x2, 2x2, 2x3, 3x3 tunnels)
        return isSolidBlock(level, x, y - 1, z)
            && isPassable(level, x, y, z)
            && isPassable(level, x, y + 1, z)
            && (isSolidBlock(level, x, y + 2, z) || isSolidBlock(level, x, y + 3, z));
    }

    private boolean isSolidWall(ClientLevel level, int x, int y, int z) {
        return isSolidBlock(level, x, y, z) || isSolidBlock(level, x, y + 1, z);
    }

    private boolean isSolidBlock(ClientLevel level, int x, int y, int z) {
        BlockState state = level.getBlockState(BP.set(x, y, z));
        if (state.isAir() || !state.getFluidState().isEmpty()) return false;
        return !state.getCollisionShape(level, BP).isEmpty();
    }

    private boolean isPassable(ClientLevel level, int x, int y, int z) {
        BlockState state = level.getBlockState(BP.set(x, y, z));
        if (state.isAir()) return true;
        if (!state.getFluidState().isEmpty()) return false;
        return state.getCollisionShape(level, BP).isEmpty();
    }

    public List<BlockPos> getTunnelBlocks() {
        return tunnelBlocks;
    }

    public void onDisable() {
        tunnelBlocks = Collections.emptyList();
        tunnelTick = 0;
    }
}
