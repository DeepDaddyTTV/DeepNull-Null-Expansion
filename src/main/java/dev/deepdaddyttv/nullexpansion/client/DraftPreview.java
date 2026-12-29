package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.deepdaddyttv.nullexpansion.draft.DraftLink;
import dev.deepdaddyttv.nullexpansion.draft.DraftNullItem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Draws the build a DraftNull is about to place: see-through, with a box around it, arrows for its axes, and red where something is in the way. */
final class DraftPreview {
    private static final int FOLLOWING_COLOR = 0xE6FFFFFF;
    private static final int ANCHORED_COLOR = 0xFF78F05A;
    private static final int BLOCKED_FILL = 0x96FF3232;
    private static final int BLOCKED_LINE = 0xFFFF5A5A;
    private static final int MOST_BLOCKED = 2048;
    private static final int[] AXIS_COLORS = {0xFF4646, 0x69EB46, 0x4B87FF};
    private static final int SIDES = 16;
    /** The arrows look the same size from every distance; this is the one where they are 4.2 blocks long. */
    private static final float FULL_SIZE_DISTANCE = 18.0F;

    /** One flat piece of the arrows. */
    private record Face(Vector3f[] corners, int color, float distance) {
    }

    private DraftPreview() {
    }

    static void draw(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        DraftLink link = DraftNullClient.placing();
        BlockPos corner = link == null || minecraft.level == null ? null : DraftNullItem.corner(minecraft.player, link);
        if (corner == null) {
            return;
        }
        Vec3 eye = event.getCamera().getPosition();
        Vec3i size = link.size();
        BuildMesh mesh = BuildMesh.get(link.placing().orElseThrow().id(), link.rotation(), link.mirrored());
        RenderSystem.getModelViewStack().pushMatrix().mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        try {
            if (mesh != null) {
                // A little nearer, so that it covers blocks that are already where they should be.
                drawGhost(mesh, new Matrix4f(RenderSystem.getModelViewMatrix()).scale(1.0F - 1.0F / 4096.0F)
                        .translate((float) (corner.getX() - eye.x), (float) (corner.getY() - eye.y), (float) (corner.getZ() - eye.z)));
            }
            FogRenderer.setupNoFog();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.depthMask(false);
            drawBoxes(corner, size, eye, link.anchorIn(minecraft.level) != null);
            Vec3 centre = Vec3.atLowerCornerOf(corner).add(size.getX() / 2.0D, size.getY() / 2.0D, size.getZ() / 2.0D).subtract(eye);
            // The arrows are drawn over everything.
            RenderSystem.disableDepthTest();
            drawArrows(minecraft, centre.toVector3f(), event.getCamera().rotation());
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.lineWidth(1.0F);
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    /** First only marks how near the nearest faces are, so that the ones behind them don't shine through. */
    private static void drawGhost(BuildMesh mesh, Matrix4f place) {
        RenderType.cutout().setupRenderState();
        RenderSystem.colorMask(false, false, false, false);
        mesh.draw(place);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(0.9F, 0.97F, 1.0F, 0.72F);
        mesh.draw(place);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderType.cutout().clearRenderState();
    }

    private static void drawBoxes(BlockPos corner, Vec3i size, Vec3 eye, boolean anchored) {
        List<AABB> blocked = DraftNullClient.blocked().stream().limit(MOST_BLOCKED).map(pos -> new AABB(pos).inflate(0.004D).move(eye.reverse())).toList();
        if (!blocked.isEmpty()) {
            BufferBuilder fill = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (AABB box : blocked) {
                for (Direction side : Direction.values()) {
                    BuildMesh.corners(side, box).forEach(at -> fill.addVertex(at.x, at.y, at.z).setColor(BLOCKED_FILL));
                }
            }
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            draw(fill);
        }
        RenderSystem.setShader(GameRenderer::getRendertypeLinesShader);
        if (!blocked.isEmpty()) {
            RenderSystem.lineWidth(2.0F);
            BufferBuilder lines = Tesselator.getInstance().begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL);
            blocked.forEach(box -> outline(lines, box, BLOCKED_LINE));
            draw(lines);
        }
        RenderSystem.lineWidth(3.0F);
        BufferBuilder edges = Tesselator.getInstance().begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL);
        outline(edges, new AABB(Vec3.atLowerCornerOf(corner), Vec3.atLowerCornerOf(corner.offset(size))).move(eye.reverse()),
                anchored ? ANCHORED_COLOR : FOLLOWING_COLOR);
        draw(edges);
    }

    private static void draw(BufferBuilder vertices) {
        MeshData mesh = vertices.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    private static void outline(BufferBuilder lines, AABB box, int color) {
        float[][] ends = {{(float) box.minX, (float) box.minY, (float) box.minZ}, {(float) box.maxX, (float) box.maxY, (float) box.maxZ}};
        for (int axis = 0; axis < 3; axis++) {
            for (int edge = 0; edge < 4; edge++) {
                for (int end = 0; end < 2; end++) {
                    float[] at = new float[3];
                    at[axis] = ends[end][axis];
                    at[(axis + 1) % 3] = ends[edge & 1][(axis + 1) % 3];
                    at[(axis + 2) % 3] = ends[edge >> 1][(axis + 2) % 3];
                    lines.addVertex(at[0], at[1], at[2]).setColor(color).setNormal(axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0);
                }
            }
        }
    }

    // ---- arrows ----

    /** Red X, green Y and blue Z, as in 3D modelling programs. */
    private static void drawArrows(Minecraft minecraft, Vector3f centre, Quaternionf camera) {
        float scale = Math.max(0.1F, centre.length() / FULL_SIZE_DISTANCE);
        List<Face> faces = new ArrayList<>();
        for (int axis = 0; axis < 3; axis++) {
            ring(faces, centre, scale, axis, 0.18F, 0.1F, 3.2F, 0.1F);
            ring(faces, centre, scale, axis, 3.2F, 0.34F, 3.2F, 0.0F);
            ring(faces, centre, scale, axis, 3.2F, 0.34F, 4.2F, 0.0F);
        }
        AABB cube = new AABB(-0.2D, -0.2D, -0.2D, 0.2D, 0.2D, 0.2D);
        for (Direction side : Direction.values()) {
            Vector3f[] corners = BuildMesh.corners(side, cube).stream().map(at -> at.mul(scale).add(centre)).toArray(Vector3f[]::new);
            faces.add(face(corners, side.getAxis() == Direction.Axis.Y ? 0xFFF5F5F5 : side.getAxis() == Direction.Axis.X ? 0xFFCDCDCD : 0xFFAFAFAF));
        }
        // Nothing marks depth here, so the farthest pieces go first.
        faces.sort(Comparator.comparingDouble(Face::distance).reversed());
        BufferBuilder vertices = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Face face : faces) {
            for (Vector3f at : face.corners) {
                vertices.addVertex(at.x, at.y, at.z).setColor(face.color);
            }
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        draw(vertices);

        MultiBufferSource.BufferSource text = minecraft.renderBuffers().bufferSource();
        for (int axis = 0; axis < 3; axis++) {
            String letter = Direction.Axis.VALUES[axis].getName().toUpperCase(Locale.ROOT);
            Vector3f at = point(centre, scale, axis, 4.7F, 0.0F, 0);
            Matrix4f pose = new Matrix4f().translate(at).rotate(camera).scale(0.085F * scale, -0.085F * scale, 0.085F * scale);
            minecraft.font.drawInBatch(letter, -minecraft.font.width(letter) / 2.0F, -4.0F, 0xFFFFFFFF, false, pose, text,
                    Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
        }
        text.endBatch();
    }

    /** The side of a tube or cone around an axis, between two distances from the centre with a radius at each. */
    private static void ring(List<Face> faces, Vector3f centre, float scale, int axis, float from, float fromRadius, float to, float toRadius) {
        for (int side = 0; side < SIDES; side++) {
            float angle = (side + 0.5F) * Mth.TWO_PI / SIDES;
            float[] normal = new float[3];
            normal[(axis + 1) % 3] = Mth.cos(angle);
            normal[(axis + 2) % 3] = Mth.sin(angle);
            float light = Mth.clamp(0.72F + 0.28F * (normal[0] * 0.55F + normal[1] * 0.75F - normal[2] * 0.35F), 0.45F, 1.0F);
            int color = AXIS_COLORS[axis];
            int shaded = 0xFF000000 | (int) ((color >> 16 & 255) * light) << 16 | (int) ((color >> 8 & 255) * light) << 8 | (int) ((color & 255) * light);
            faces.add(face(new Vector3f[]{point(centre, scale, axis, from, fromRadius, side), point(centre, scale, axis, from, fromRadius, side + 1),
                    point(centre, scale, axis, to, toRadius, side + 1), point(centre, scale, axis, to, toRadius, side)}, shaded));
        }
    }

    private static Vector3f point(Vector3f centre, float scale, int axis, float along, float radius, int side) {
        float angle = side * Mth.TWO_PI / SIDES;
        float[] at = new float[3];
        at[axis] = along;
        at[(axis + 1) % 3] = radius * Mth.cos(angle);
        at[(axis + 2) % 3] = radius * Mth.sin(angle);
        return new Vector3f(at[0], at[1], at[2]).mul(scale).add(centre);
    }

    /** The camera is at zero. */
    private static Face face(Vector3f[] corners, int color) {
        Vector3f middle = new Vector3f();
        for (Vector3f corner : corners) {
            middle.add(corner);
        }
        return new Face(corners, color, middle.lengthSquared());
    }
}
