package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import dev.deepdaddyttv.nullexpansion.draft.DraftLink;
import dev.deepdaddyttv.nullexpansion.draft.DraftNullItem;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import net.minecraft.client.gui.Font;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.BlockRenderPipelineVariant;
import net.minecraft.client.renderer.pipeline.variant.DebugPrimitiveRenderPipelineVariant;
import net.minecraft.client.renderer.pipeline.variant.LineRenderPipelineVariant;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.function.Consumer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Draws the build a DraftNull is about to place: see-through, with a box around it, arrows for its axes, and red where something is in the way. */
public final class DraftPreview {
    private static final int FOLLOWING_COLOR = 0xE6FFFFFF;
    private static final int ANCHORED_COLOR = 0xFF78F05A;
    private static final int BLOCKED_FILL = 0x96FF3232;
    private static final int BLOCKED_LINE = 0xFFFF5A5A;
    private static final int MOST_BLOCKED = 2048;
    private static final Vector4f GHOST = new Vector4f(0.9F, 0.97F, 1.0F, 0.72F);

    /** Only marks how near the ghost's nearest faces are, so that the ones behind them don't shine through. */
    private static final RenderPipeline GHOST_DEPTH = like(RenderPipelines.block(new RenderPipelines.BlockParameters(BlockRenderPipelineVariant.SOLID, null)))
            .withLocation(NullExpansion.id("pipeline/draft_ghost_depth")).withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withColorTargetState(new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_NONE)).build();
    private static final RenderPipeline GHOST_COLOR = like(RenderPipelines.block(new RenderPipelines.BlockParameters(BlockRenderPipelineVariant.SOLID, null)))
            .withLocation(NullExpansion.id("pipeline/draft_ghost")).withShaderDefine("ALPHA_CUTOUT", 0.05F)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)).build();
    /** The arrows are drawn over everything. */
    private static final RenderPipeline ARROWS = like(RenderPipelines.debugPrimitive(new RenderPipelines.DebugPrimitiveParameters(DebugPrimitiveRenderPipelineVariant.QUADS, null)))
            .withLocation(NullExpansion.id("pipeline/draft_arrows"))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false)).build();

    /** Everything a pipeline of the game has but its name. */
    private static RenderPipeline.Builder like(RenderPipeline original) {
        RenderPipeline.Builder builder = RenderPipeline.builder().withVertexShader(original.getShaders().get(ShaderType.VERTEX))
                .withFragmentShader(original.getShaders().get(ShaderType.FRAGMENT)).withPrimitiveTopology(original.getPrimitiveTopology())
                .withCull(original.isCull()).withVertexBinding(0, original.getVertexFormatBinding(0))
                .withDepthStencilState(Optional.ofNullable(original.getDepthStencilState())).withColorTargetState(original.getColorTargetStates().getFirst());
        original.getBindGroupLayouts().forEach(builder::withBindGroupLayout);
        return builder;
    }

    private static final RenderType LINE_TYPE = RenderType.create("nullexpansion_draft_lines",
            RenderSetup.nonOitBuilder(RenderPipelines.lines(new RenderPipelines.LinesParameters(LineRenderPipelineVariant.SOLID, null)))
                    .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).createRenderSetup());
    private static final RenderType FILL_TYPE = RenderType.create("nullexpansion_draft_boxes",
            RenderSetup.nonOitBuilder(RenderPipelines.debugPrimitive(new RenderPipelines.DebugPrimitiveParameters(DebugPrimitiveRenderPipelineVariant.QUADS, null)))
                    .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).createRenderSetup());
    private static final RenderType ARROW_TYPE = RenderType.create("nullexpansion_draft_arrows", RenderSetup.nonOitBuilder(ARROWS).createRenderSetup());

    private static final int[] AXIS_COLORS = {0xFF4646, 0x69EB46, 0x4B87FF};
    private static final int SIDES = 16;
    /** The arrows look the same size from every distance; this is the one where they are 4.2 blocks long. */
    private static final float FULL_SIZE_DISTANCE = 18.0F;

    private static final StagedVertexBuffer SHAPES = new StagedVertexBuffer(() -> "DraftNull preview", 1 << 14);

    /** One flat piece of the arrows. */
    private record Face(Vector3f[] corners, int color, float distance) {
    }

    private DraftPreview() {
    }

    public static void draw(CameraRenderState camera) {
        Minecraft minecraft = Minecraft.getInstance();
        DraftLink link = DraftNullClient.placing();
        BlockPos corner = link == null || minecraft.level == null ? null : DraftNullItem.corner(minecraft.player, link);
        if (corner == null) {
            return;
        }
        Vec3 eye = camera.pos;
        Vec3i size = link.size();
        BuildMesh mesh = BuildMesh.get(link.placing().orElseThrow().id(), link.rotation(), link.mirrored());
        RenderSystem.getModelViewStack().pushMatrix().mul(camera.viewRotationMatrix);
        List<Consumer<RenderPass>> parts = new ArrayList<>();
        SubmitNodeStorage letters = new SubmitNodeStorage();
        try {
            if (mesh != null) {
                // A little nearer, so that it covers blocks that are already where they should be.
                Matrix4f place = new Matrix4f(RenderSystem.getModelViewStack()).scale(1.0F - 1.0F / 4096.0F)
                        .translate((float) (corner.getX() - eye.x), (float) (corner.getY() - eye.y), (float) (corner.getZ() - eye.z));
                parts.add(mesh.prepare(GHOST_DEPTH, GHOST_DEPTH, place, GHOST));
                parts.add(mesh.prepare(GHOST_COLOR, GHOST_COLOR, place, GHOST));
            }
            addBoxes(parts, corner, size, eye, link.anchorIn(minecraft.level) != null);
            Vec3 centre = Vec3.atLowerCornerOf(corner).add(size.getX() / 2.0D, size.getY() / 2.0D, size.getZ() / 2.0D).subtract(eye);
            addArrows(parts, letters, minecraft, centre.toVector3f(), camera);
            SHAPES.upload();
            RenderTarget target = minecraft.gameRenderer.mainRenderTarget();
            try (FeatureRenderDispatcher.PreparedFrame text = minecraft.gameRenderer.featureRenderDispatcher().prepareFrame(letters);
                 RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "DraftNull preview",
                         RenderPassLayouts.COLOR_DEPTH, target.getColorTextureView(), target.getDepthTextureView())) {
                parts.forEach(part -> part.accept(pass));
                RenderSystem.bindDefaultUniforms(pass);
                FeatureRenderDispatcher.renderAllFeatures(pass, text);
            }
        } finally {
            SHAPES.endFrame();
            RenderSystem.getModelViewStack().popMatrix();
        }
    }

    private static void addBoxes(List<Consumer<RenderPass>> parts, BlockPos corner, Vec3i size, Vec3 eye, boolean anchored) {
        List<AABB> blocked = DraftNullClient.blocked().stream().limit(MOST_BLOCKED).map(pos -> new AABB(pos).inflate(0.004D).move(eye.reverse())).toList();
        if (!blocked.isEmpty()) {
            add(parts, FILL_TYPE, fill -> {
                for (AABB box : blocked) {
                    for (Direction side : Direction.values()) {
                        BuildMesh.corners(side, box).forEach(at -> fill.addVertex(at.x, at.y, at.z).setColor(BLOCKED_FILL));
                    }
                }
            });
        }
        add(parts, LINE_TYPE, lines -> {
            blocked.forEach(box -> outline(lines, box, BLOCKED_LINE, 2.0F));
            outline(lines, new AABB(Vec3.atLowerCornerOf(corner), Vec3.atLowerCornerOf(corner.offset(size))).move(eye.reverse()),
                    anchored ? ANCHORED_COLOR : FOLLOWING_COLOR, 3.0F);
        });
    }

    private static void add(List<Consumer<RenderPass>> parts, RenderType type, Consumer<VertexConsumer> shape) {
        StagedVertexBuffer.Draw draw = SHAPES.appendDraw(type.format(), type.primitiveTopology());
        shape.accept(SHAPES.getVertexBuilder(draw));
        PreparedRenderType prepared = type.prepare();
        parts.add(pass -> {
            StagedVertexBuffer.ExecuteInfo info = SHAPES.getExecuteInfo(draw);
            if (info != null) {
                prepared.drawFromBuffer(info, pass);
            }
        });
    }

    private static void outline(VertexConsumer lines, AABB box, int color, float width) {
        float[][] ends = {{(float) box.minX, (float) box.minY, (float) box.minZ}, {(float) box.maxX, (float) box.maxY, (float) box.maxZ}};
        for (int axis = 0; axis < 3; axis++) {
            for (int edge = 0; edge < 4; edge++) {
                for (int end = 0; end < 2; end++) {
                    float[] at = new float[3];
                    at[axis] = ends[end][axis];
                    at[(axis + 1) % 3] = ends[edge & 1][(axis + 1) % 3];
                    at[(axis + 2) % 3] = ends[edge >> 1][(axis + 2) % 3];
                    lines.addVertex(at[0], at[1], at[2]).setColor(color).setNormal(axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0).setLineWidth(width);
                }
            }
        }
    }

    // ---- arrows ----

    /** Red X, green Y and blue Z, as in 3D modelling programs. */
    private static void addArrows(List<Consumer<RenderPass>> parts, SubmitNodeStorage letters, Minecraft minecraft, Vector3f centre, CameraRenderState camera) {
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
        add(parts, ARROW_TYPE, vertices -> {
            for (Face face : faces) {
                for (Vector3f at : face.corners) {
                    vertices.addVertex(at.x, at.y, at.z).setColor(face.color);
                }
            }
        });

        for (int axis = 0; axis < 3; axis++) {
            String letter = Direction.Axis.VALUES[axis].getName().toUpperCase(Locale.ROOT);
            Vector3f at = point(centre, scale, axis, 4.7F, 0.0F, 0);
            PoseStack pose = new PoseStack();
            pose.translate(at.x, at.y, at.z);
            pose.rotate(camera.orientation);
            pose.scale(0.085F * scale, -0.085F * scale, 0.085F * scale);
            letters.submitText(pose, -minecraft.font.width(letter) / 2.0F, -4.0F, Component.literal(letter).getVisualOrderText(), false,
                    Font.DisplayMode.SEE_THROUGH, LightCoordsUtil.FULL_BRIGHT, 0xFFFFFFFF, 0, 0);
        }
    }

    /** The side of a tube or cone around an axis, between two distances from the centre with a radius at each. */
    private static void ring(List<Face> faces, Vector3f centre, float scale, int axis, float from, float fromRadius, float to, float toRadius) {
        for (int side = 0; side < SIDES; side++) {
            float angle = (side + 0.5F) * Mth.TWO_PI / SIDES;
            float[] normal = new float[3];
            normal[(axis + 1) % 3] = Mth.cos(angle);
            normal[(axis + 2) % 3] = Mth.sin(angle);
            float light = Math.clamp(0.72F + 0.28F * (normal[0] * 0.55F + normal[1] * 0.75F - normal[2] * 0.35F), 0.45F, 1.0F);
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
