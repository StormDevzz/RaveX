package ravex.utility.render;

import org.joml.Matrix4f;

public class HatUtility {
    private static final double RADIUS = 0.55;
    private static final double HAT_HEIGHT = 0.35;
    private static final int SEGMENTS = 16;
    private static final int LAYERS = 5;
    private static final double DOT_SIZE = 0.09;
    private static final float BASE_ALPHA = 0.85f;

    private HatUtility() {}

    public static void renderHat(Matrix4f modelViewMatrix, double camX, double camY, double camZ,
                                 double headX, double headY, double headZ, int color) {
        renderHat(modelViewMatrix, camX, camY, camZ, headX, headY, headZ, color, 1f);
    }

    public static void renderHat(Matrix4f modelViewMatrix, double camX, double camY, double camZ,
                                 double headX, double headY, double headZ, int color, float scale) {
        renderHat(modelViewMatrix, camX, camY, camZ, headX, headY, headZ, color, scale, "ChinaHat");
    }

    public static void renderHat(Matrix4f modelViewMatrix, double camX, double camY, double camZ,
                                 double headX, double headY, double headZ, int color, float scale, String mode) {
        renderHat(modelViewMatrix, camX, camY, camZ, headX, headY, headZ, color, scale, mode, 0f);
    }

    public static void renderHat(Matrix4f modelViewMatrix, double camX, double camY, double camZ,
                                 double headX, double headY, double headZ, int color, float scale, String mode, float headYawDeg) {
        float r = ((color >> 16) & 0xFF) / 255.0f;
        float g = ((color >> 8) & 0xFF) / 255.0f;
        float b = (color & 0xFF) / 255.0f;
        float a = ((color >> 24) & 0xFF) / 255.0f * BASE_ALPHA;

        float px = (float)(headX - camX);
        float py = (float)(headY - camY);
        float pz = (float)(headZ - camZ);

        if ("Christmas".equals(mode)) {
            renderChristmasHat(modelViewMatrix, px, py, pz, scale, headYawDeg);
            return;
        }
        if (a <= 0.01f) return;

        if ("HatV1".equals(mode)) {
            renderConeHat(modelViewMatrix, px, py, pz, r, g, b, a, scale);
            return;
        }
        if ("HatV2".equals(mode)) {
            renderTopHat(modelViewMatrix, px, py, pz, r, g, b, a, scale);
            return;
        }

        float radius = (float) (RADIUS * scale);
        float hatHeight = (float) (HAT_HEIGHT * scale);
        float dotSize = (float) (DOT_SIZE * scale);

        Matrix4f mat = new Matrix4f();

        for (int layer = 0; layer <= LAYERS; layer++) {
            float ly = hatHeight * layer / LAYERS;
            double rAtLayer = layer == LAYERS ? 0.0 : radius * (1.0 - (double)layer / LAYERS);

            for (int seg = 0; seg < SEGMENTS; seg++) {
                double angle = 2.0 * Math.PI * (seg + 0.5 * (layer % 2)) / SEGMENTS;
                float bx = (float)(Math.cos(angle) * rAtLayer);
                float bz = (float)(Math.sin(angle) * rAtLayer);

                mat.identity();
                modelViewMatrix.translate(px + bx - 0.5f, py + ly - 0.5f, pz + bz - 0.5f, mat);
                Render3DUtility.batchFilledBox(mat, dotSize, r, g, b, a, false);
            }
        }
    }

    private static void renderConeHat(Matrix4f modelViewMatrix, float px, float py, float pz,
                                      float r, float g, float b, float a, float scale) {
        Matrix4f mat = new Matrix4f();
        mat.identity();
        modelViewMatrix.translate(px, py, pz, mat);

        // soft brim, outer edge droops a little so it does not read as a flat plate
        float brimOuter = 0.63f * scale;
        float brimInner = 0.52f * scale;
        for (int seg = 0; seg < SEGMENTS; seg++) {
            double a1 = 2.0 * Math.PI * seg / SEGMENTS;
            double a2 = 2.0 * Math.PI * (seg + 1) / SEGMENTS;
            Render3DUtility.batchFlatBandQuad(mat,
                    (float) (Math.cos(a1) * brimOuter), -0.022f * scale, (float) (Math.sin(a1) * brimOuter),
                    (float) (Math.cos(a2) * brimOuter), -0.022f * scale, (float) (Math.sin(a2) * brimOuter),
                    (float) (Math.cos(a2) * brimInner), 0.004f * scale, (float) (Math.sin(a2) * brimInner),
                    (float) (Math.cos(a1) * brimInner), 0.004f * scale, (float) (Math.sin(a1) * brimInner),
                    r, g, b, a * 0.34f);
        }

        // three stacked cone bands give a smooth tapered silhouette
        float[] radii = {0.52f, 0.34f, 0.17f, 0.0f};
        float[] heights = {0.0f, 0.13f, 0.27f, 0.42f};
        float[] alphas = {0.70f, 0.78f, 0.86f};
        for (int band = 0; band < 3; band++) {
            float r0 = radii[band] * scale;
            float r1 = radii[band + 1] * scale;
            float y0 = heights[band] * scale;
            float y1 = heights[band + 1] * scale;
            for (int seg = 0; seg < SEGMENTS; seg++) {
                double a1 = 2.0 * Math.PI * seg / SEGMENTS;
                double a2 = 2.0 * Math.PI * (seg + 1) / SEGMENTS;
                Render3DUtility.batchFlatBandQuad(mat,
                        (float) (Math.cos(a1) * r0), y0, (float) (Math.sin(a1) * r0),
                        (float) (Math.cos(a2) * r0), y0, (float) (Math.sin(a2) * r0),
                        (float) (Math.cos(a2) * r1), y1, (float) (Math.sin(a2) * r1),
                        (float) (Math.cos(a1) * r1), y1, (float) (Math.sin(a1) * r1),
                        r, g, b, a * alphas[band]);
            }
        }

        // crisp rim and a small tip so the shape stays readable from a distance
        float rimR = 0.52f * scale;
        float lr = lighten(r), lg = lighten(g), lb = lighten(b);
        for (int seg = 0; seg < SEGMENTS; seg++) {
            double a1 = 2.0 * Math.PI * seg / SEGMENTS;
            double a2 = 2.0 * Math.PI * (seg + 1) / SEGMENTS;
            Render3DUtility.batchAxisLine(mat,
                    (float) (Math.cos(a1) * rimR), 0.01f * scale, (float) (Math.sin(a1) * rimR),
                    (float) (Math.cos(a2) * rimR), 0.01f * scale, (float) (Math.sin(a2) * rimR),
                    0.012f * scale, lr, lg, lb, a * 0.75f, false);
        }
        Render3DUtility.batchAxisLine(mat, 0f, 0.42f * scale, 0f, 0f, 0.46f * scale, 0f,
                0.035f * scale, lr, lg, lb, a * 0.9f, false);
    }

    private static void renderTopHat(Matrix4f modelViewMatrix, float px, float py, float pz,
                                     float r, float g, float b, float a, float scale) {
        float brimOuter = 0.58f * scale;
        float brimInner = 0.34f * scale;
        float crownRadius = 0.34f * scale;
        float crownHeight = 0.54f * scale;
        Matrix4f mat = new Matrix4f();
        mat.identity();
        modelViewMatrix.translate(px, py, pz, mat);

        // slim drooping brim instead of the old wide flat ring
        for (int seg = 0; seg < SEGMENTS; seg++) {
            double a1 = 2.0 * Math.PI * seg / SEGMENTS;
            double a2 = 2.0 * Math.PI * (seg + 1) / SEGMENTS;
            Render3DUtility.batchFlatBandQuad(mat,
                    (float) (Math.cos(a1) * brimOuter), -0.035f * scale, (float) (Math.sin(a1) * brimOuter),
                    (float) (Math.cos(a2) * brimOuter), -0.035f * scale, (float) (Math.sin(a2) * brimOuter),
                    (float) (Math.cos(a2) * brimInner), 0.0f, (float) (Math.sin(a2) * brimInner),
                    (float) (Math.cos(a1) * brimInner), 0.0f, (float) (Math.sin(a1) * brimInner),
                    r, g, b, a * 0.42f);
        }

        // crown wall and top
        for (int seg = 0; seg < SEGMENTS; seg++) {
            double a1 = 2.0 * Math.PI * seg / SEGMENTS;
            double a2 = 2.0 * Math.PI * (seg + 1) / SEGMENTS;
            float x1 = (float) (Math.cos(a1) * crownRadius);
            float z1 = (float) (Math.sin(a1) * crownRadius);
            float x2 = (float) (Math.cos(a2) * crownRadius);
            float z2 = (float) (Math.sin(a2) * crownRadius);
            Render3DUtility.batchFlatBandQuad(mat,
                    x1, 0.0f, z1, x2, 0.0f, z2, x2, crownHeight, z2, x1, crownHeight, z1,
                    r, g, b, a * 0.84f);
            Render3DUtility.batchFlatBandQuad(mat,
                    x1, crownHeight, z1, x2, crownHeight, z2, 0.0f, crownHeight, 0.0f, 0.0f, crownHeight, 0.0f,
                    r, g, b, a * 0.94f);
        }

        // felt hat band, slightly lighter than the crown
        float bandR = crownRadius * 1.035f;
        float lr = lighten(r), lg = lighten(g), lb = lighten(b);
        for (int seg = 0; seg < SEGMENTS; seg++) {
            double a1 = 2.0 * Math.PI * seg / SEGMENTS;
            double a2 = 2.0 * Math.PI * (seg + 1) / SEGMENTS;
            Render3DUtility.batchFlatBandQuad(mat,
                    (float) (Math.cos(a1) * bandR), 0.02f * scale, (float) (Math.sin(a1) * bandR),
                    (float) (Math.cos(a2) * bandR), 0.02f * scale, (float) (Math.sin(a2) * bandR),
                    (float) (Math.cos(a2) * bandR), 0.12f * scale, (float) (Math.sin(a2) * bandR),
                    (float) (Math.cos(a1) * bandR), 0.12f * scale, (float) (Math.sin(a1) * bandR),
                    lr, lg, lb, a * 0.96f);
        }

        // subtle outlines on the brim edge and crown top, no white band
        for (int seg = 0; seg < SEGMENTS; seg++) {
            double a1 = 2.0 * Math.PI * seg / SEGMENTS;
            double a2 = 2.0 * Math.PI * (seg + 1) / SEGMENTS;
            Render3DUtility.batchAxisLine(mat,
                    (float) (Math.cos(a1) * brimOuter), -0.035f * scale, (float) (Math.sin(a1) * brimOuter),
                    (float) (Math.cos(a2) * brimOuter), -0.035f * scale, (float) (Math.sin(a2) * brimOuter),
                    0.009f * scale, lr, lg, lb, a * 0.5f, false);
            Render3DUtility.batchAxisLine(mat,
                    (float) (Math.cos(a1) * crownRadius), crownHeight, (float) (Math.sin(a1) * crownRadius),
                    (float) (Math.cos(a2) * crownRadius), crownHeight, (float) (Math.sin(a2) * crownRadius),
                    0.009f * scale, lr, lg, lb, a * 0.55f, false);
        }
    }

    private static void renderChristmasHat(Matrix4f modelViewMatrix, float px, float py, float pz,
                                           float scale, float headYawDeg) {
        Matrix4f mat = new Matrix4f();
        mat.identity();
        modelViewMatrix.translate(px, py, pz, mat);

        // Minecraft yaw=0 looks toward +Z, so backward direction is (+sin(yaw), -cos(yaw))
        double yawRad = Math.toRadians(headYawDeg);
        float backX = (float) Math.sin(yawRad);
        float backZ = (float) -Math.cos(yawRad);

        final int segs = 20;

        // 1. Fluffy snow-white fur cuff (depth-written 3-band rounded torus around the base)
        float[] cuffR = { 0.375f, 0.435f, 0.435f, 0.365f };
        float[] cuffY = { -0.020f, 0.015f, 0.078f, 0.112f };
        float[][] cuffCol = {
            { 0.85f, 0.88f, 0.93f },
            { 0.97f, 0.98f, 1.00f },
            { 0.93f, 0.95f, 0.99f }
        };
        for (int band = 0; band < 3; band++) {
            float r0 = cuffR[band] * scale;
            float r1 = cuffR[band + 1] * scale;
            float y0 = cuffY[band] * scale;
            float y1 = cuffY[band + 1] * scale;
            float cr = cuffCol[band][0], cg = cuffCol[band][1], cb = cuffCol[band][2];
            for (int seg = 0; seg < segs; seg++) {
                double a1 = 2.0 * Math.PI * seg / segs;
                double a2 = 2.0 * Math.PI * (seg + 1) / segs;
                Render3DUtility.batchSolidFlatBandQuad(mat,
                    (float) (Math.cos(a1) * r0), y0, (float) (Math.sin(a1) * r0),
                    (float) (Math.cos(a2) * r0), y0, (float) (Math.sin(a2) * r0),
                    (float) (Math.cos(a2) * r1), y1, (float) (Math.sin(a2) * r1),
                    (float) (Math.cos(a1) * r1), y1, (float) (Math.sin(a1) * r1),
                    cr, cg, cb, 1.0f);
            }
        }

        // 2. Curved crimson velvet Santa cap drooping straight behind the head (occluded from front!)
        float[] capR    = { 0.35f, 0.30f, 0.23f, 0.16f, 0.095f, 0.045f, 0.015f };
        float[] capY    = { 0.095f, 0.21f, 0.32f, 0.40f, 0.41f,  0.34f,  0.24f  };
        float[] capBack = { 0.00f,  0.02f, 0.06f, 0.14f, 0.24f,  0.31f,  0.34f  };
        float[][] capCol = {
            { 0.78f, 0.09f, 0.13f },
            { 0.87f, 0.11f, 0.15f },
            { 0.92f, 0.14f, 0.18f },
            { 0.88f, 0.12f, 0.16f },
            { 0.82f, 0.10f, 0.14f },
            { 0.76f, 0.09f, 0.13f }
        };
        for (int band = 0; band < capCol.length; band++) {
            float r0 = capR[band] * scale;
            float r1 = capR[band + 1] * scale;
            float y0 = capY[band] * scale;
            float y1 = capY[band + 1] * scale;
            float cx0 = backX * capBack[band] * scale;
            float cz0 = backZ * capBack[band] * scale;
            float cx1 = backX * capBack[band + 1] * scale;
            float cz1 = backZ * capBack[band + 1] * scale;
            float cr = capCol[band][0], cg = capCol[band][1], cb = capCol[band][2];

            for (int seg = 0; seg < segs; seg++) {
                double a1 = 2.0 * Math.PI * seg / segs;
                double a2 = 2.0 * Math.PI * (seg + 1) / segs;
                float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                float c2 = (float) Math.cos(a2), s2 = (float) Math.sin(a2);
                Render3DUtility.batchSolidFlatBandQuad(mat,
                    cx0 + c1 * r0, y0, cz0 + s1 * r0,
                    cx0 + c2 * r0, y0, cz0 + s2 * r0,
                    cx1 + c2 * r1, y1, cz1 + s2 * r1,
                    cx1 + c1 * r1, y1, cz1 + s1 * r1,
                    cr, cg, cb, 1.0f);
            }
        }

        // 3. Fluffy snow-white 3D pom-pom tucked behind the drooping tip (hidden behind hat & head from front)
        float pomCx = backX * 0.355f * scale;
        float pomCy = 0.21f * scale;
        float pomCz = backZ * 0.355f * scale;
        float pomR = 0.088f * scale;
        int latSteps = 6;
        int lonSteps = 12;
        for (int lat = 0; lat < latSteps; lat++) {
            double phi0 = -Math.PI * 0.5 + Math.PI * lat / latSteps;
            double phi1 = -Math.PI * 0.5 + Math.PI * (lat + 1) / latSteps;
            float py0 = pomCy + (float) Math.sin(phi0) * pomR;
            float py1 = pomCy + (float) Math.sin(phi1) * pomR;
            float pr0 = (float) Math.cos(phi0) * pomR;
            float pr1 = (float) Math.cos(phi1) * pomR;
            float shade = 0.87f + 0.13f * ((float) lat / latSteps);
            for (int lon = 0; lon < lonSteps; lon++) {
                double th0 = 2.0 * Math.PI * lon / lonSteps;
                double th1 = 2.0 * Math.PI * (lon + 1) / lonSteps;
                Render3DUtility.batchSolidFlatBandQuad(mat,
                    pomCx + (float) Math.cos(th0) * pr0, py0, pomCz + (float) Math.sin(th0) * pr0,
                    pomCx + (float) Math.cos(th1) * pr0, py0, pomCz + (float) Math.sin(th1) * pr0,
                    pomCx + (float) Math.cos(th1) * pr1, py1, pomCz + (float) Math.sin(th1) * pr1,
                    pomCx + (float) Math.cos(th0) * pr1, py1, pomCz + (float) Math.sin(th0) * pr1,
                    shade * 0.98f, shade * 0.99f, shade, 1.0f);
            }
        }
    }

    private static float lighten(float c) {
        return Math.min(1f, c + (1f - c) * 0.28f);
    }
}
