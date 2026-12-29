package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.draft.Build;
import dev.deepdaddyttv.nullexpansion.draft.BuildBlock;
import dev.deepdaddyttv.nullexpansion.draft.BuildPower;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockModelLighter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.data.AtlasIds;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4fc;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** A build's blocks on the graphics card, put together once in the background and then drawn in the previews. */
final class BuildMesh {
    private static final int KEPT = 48;

    private record Key(UUID build, Rotation rotation, boolean mirrored) {
    }

    private record Layer(GpuBuffer vertices, int indices) {
    }

    /** One layer's corners on their way to the graphics card. */
    private static final class Pending {
        private final ByteBufferBuilder bytes = new ByteBufferBuilder(1 << 16);
        private final BufferBuilder vertices = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);

        private @Nullable Layer upload() {
            try (bytes; MeshData mesh = vertices.build()) {
                return mesh == null ? null : new Layer(RenderSystem.getDevice().createBuffer(() -> "DraftNull build", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer()),
                        mesh.drawState().indexCount());
            }
        }
    }

    private static final Map<Key, BuildMesh> MESHES = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, BuildMesh> eldest) {
            if (size() <= KEPT) {
                return false;
            }
            eldest.getValue().close();
            return true;
        }
    };

    private final Vec3i size;
    private @Nullable Layer solid;
    private @Nullable Layer translucent;
    private boolean ready;
    private boolean closed;

    private BuildMesh(Build build) {
        this.size = build.size();
        Minecraft minecraft = Minecraft.getInstance();
        BuildView view = new BuildView(build, new BuildPower(build), minecraft.level != null && minecraft.player != null
                ? minecraft.level.getBiome(minecraft.player.blockPosition()).value() : null);
        ModelBlockRenderer renderer = new ModelBlockRenderer(true, true, minecraft.getBlockColors());
        BlockStateModelSet models = minecraft.getModelManager().getBlockStateModelSet();
        TextureAtlasSprite missing = minecraft.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getSprite(MissingTextureAtlasSprite.getLocation());
        CompletableFuture.supplyAsync(() -> compile(build, view, renderer, models, missing), Util.backgroundExecutor()).whenCompleteAsync((layers, error) -> {
            if (error != null) {
                NullExpansion.LOGGER.error("Couldn't draw a build", error);
                return;
            }
            solid = layers.get(0).upload();
            translucent = layers.get(1).upload();
            ready = true;
            if (closed) {
                close();
            }
        }, minecraft);
    }

    /** The blocks of a build, turned as asked, or null while they aren't ready yet. */
    static @Nullable BuildMesh get(UUID id, Rotation rotation, boolean mirrored) {
        Key key = new Key(id, rotation, mirrored);
        BuildMesh mesh = MESHES.get(key);
        if (mesh == null) {
            Build build = ClientBuilds.get(id);
            if (build == null) {
                return null;
            }
            mesh = new BuildMesh(build.turned(rotation, mirrored));
            MESHES.put(key, mesh);
        }
        return mesh.ready ? mesh : null;
    }

    /** After leaving a world, or when the textures changed. */
    static void clear() {
        MESHES.values().forEach(BuildMesh::close);
        MESHES.clear();
    }

    Vec3i size() {
        return size;
    }

    boolean isClosed() {
        return closed;
    }

    private void close() {
        closed = true;
        if (solid != null) {
            solid.vertices.close();
            solid = null;
        }
        if (translucent != null) {
            translucent.vertices.close();
            translucent = null;
        }
    }

    // ---- making ----

    private static List<Pending> compile(Build build, BuildView view, ModelBlockRenderer renderer, BlockStateModelSet models, TextureAtlasSprite missing) {
        Pending solid = new Pending();
        Pending translucent = new Pending();
        boolean[] drawn = new boolean[1];
        BlockQuadOutput output = (x, y, z, quad, instance) -> {
            drawn[0] = true;
            (quad.materialInfo().layer().translucent() ? translucent : solid).vertices.putBlockBakedQuad(x, y, z, quad, instance);
        };
        BlockModelLighter.enableCaching();
        try {
            for (int cell = 0; cell < build.volume(); cell++) {
                BuildBlock block = build.palette().get(build.cell(cell));
                if (block == null) {
                    continue;
                }
                BlockPos pos = build.position(cell);
                if (block.state() == null) {
                    box(solid.vertices, pos, new AABB(BlockPos.ZERO), missing);
                    continue;
                }
                BlockState state = view.getBlockState(pos);
                drawn[0] = false;
                renderer.tesselateBlock(output, pos.getX(), pos.getY(), pos.getZ(), view, pos, state, models.get(state), state.getSeed(pos));
                if (!drawn[0] && !isHidden(view, pos)) {
                    // Chests, signs and the like are drawn by code that needs a world, so here they are plain boxes.
                    VoxelShape shape = state.getShape(view, pos);
                    if (!shape.isEmpty()) {
                        box(solid.vertices, pos, shape.bounds(), models.getParticleMaterial(state).sprite());
                    }
                }
            }
        } finally {
            BlockModelLighter.clearCache();
        }
        return List.of(solid, translucent);
    }

    private static boolean isHidden(BuildView view, BlockPos pos) {
        for (Direction side : Direction.values()) {
            if (!view.getBlockState(pos.relative(side)).isSolidRender()) {
                return false;
            }
        }
        return true;
    }

    private static void box(VertexConsumer vertices, BlockPos pos, AABB box, TextureAtlasSprite sprite) {
        for (Direction side : Direction.values()) {
            float shade = switch (side) {
                case UP -> 1.0F;
                case DOWN -> 0.5F;
                case NORTH, SOUTH -> 0.8F;
                case EAST, WEST -> 0.6F;
            };
            int color = ARGB.colorFromFloat(1.0F, shade, shade, shade);
            for (Vector3f corner : corners(side, box)) {
                float u = side.getAxis() == Direction.Axis.X ? corner.z : corner.x;
                float v = side.getAxis() == Direction.Axis.Y ? corner.z : 1.0F - corner.y;
                vertices.addVertex(pos.getX() + corner.x, pos.getY() + corner.y, pos.getZ() + corner.z, color, sprite.getU(u), sprite.getV(v),
                        OverlayTexture.NO_OVERLAY, LightCoordsUtil.FULL_BRIGHT, side.getStepX(), side.getStepY(), side.getStepZ());
            }
        }
    }

    /** One side of a box, counterclockwise from the outside. */
    static List<Vector3f> corners(Direction side, AABB box) {
        // Two directions along the side that turn left as seen from the outside.
        Direction right = side.getAxis() == Direction.Axis.Y ? Direction.EAST : side.getCounterClockWise();
        Vec3i up = side.getUnitVec3i().cross(right.getUnitVec3i());
        List<Vector3f> corners = new ArrayList<>(4);
        for (int[] at : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
            Vec3i corner = side.getUnitVec3i().offset(right.getUnitVec3i().multiply(at[0])).offset(up.multiply(at[1]));
            corners.add(new Vector3f((float) (corner.getX() > 0 ? box.maxX : box.minX), (float) (corner.getY() > 0 ? box.maxY : box.minY),
                    (float) (corner.getZ() > 0 ? box.maxZ : box.minZ)));
        }
        return corners;
    }

    // ---- drawing ----

    /** Draws the solid blocks, then the see-through ones, into the current target. */
    void draw(RenderPipeline solidPipeline, RenderPipeline translucentPipeline, Matrix4fc modelView, Vector4fc color) {
        draw(solid, solidPipeline, modelView, color);
        draw(translucent, translucentPipeline, modelView, color);
    }

    private static void draw(@Nullable Layer layer, RenderPipeline pipeline, Matrix4fc modelView, Vector4fc color) {
        if (layer == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        RenderTarget target = minecraft.getMainRenderTarget();
        GpuTextureView colorTexture = RenderSystem.outputColorTextureOverride != null ? RenderSystem.outputColorTextureOverride : target.getColorTextureView();
        GpuTextureView depthTexture = RenderSystem.outputDepthTextureOverride != null ? RenderSystem.outputDepthTextureOverride : target.getDepthTextureView();
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(modelView, color, new Vector3f(), new Matrix4f());
        RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
        GpuBuffer indexBuffer = indices.getBuffer(layer.indices);
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
                .createRenderPass(() -> "DraftNull build", colorTexture, OptionalInt.empty(), depthTexture, OptionalDouble.empty())) {
            pass.setPipeline(pipeline);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setVertexBuffer(0, layer.vertices);
            pass.bindTexture("Sampler0", minecraft.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST, true));
            pass.bindTexture("Sampler2", minecraft.gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.setIndexBuffer(indexBuffer, indices.type());
            pass.drawIndexed(0, 0, layer.indices, 1);
        }
    }
}
