package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.deepdaddyttv.nullexpansion.draft.Build;
import dev.deepdaddyttv.nullexpansion.draft.BuildBlock;
import dev.deepdaddyttv.nullexpansion.draft.BuildPower;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.util.RandomSource;
import net.minecraft.Util;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** A build's blocks on the graphics card, put together once in the background and then drawn in the previews. */
final class BuildMesh {
    private static final int KEPT = 48;

    private record Key(UUID build, Rotation rotation, boolean mirrored) {
    }

    /** One layer's corners on their way to the graphics card. */
    private static final class Pending {
        private final ByteBufferBuilder bytes = new ByteBufferBuilder(1 << 16);
        private final BufferBuilder vertices = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);

        private @Nullable VertexBuffer upload() {
            try (bytes) {
                MeshData mesh = vertices.build();
                if (mesh == null) {
                    return null;
                }
                VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
                buffer.bind();
                buffer.upload(mesh);
                VertexBuffer.unbind();
                return buffer;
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
    private @Nullable VertexBuffer solid;
    private @Nullable VertexBuffer translucent;
    private boolean ready;
    private boolean closed;

    private BuildMesh(Build build) {
        this.size = build.size();
        Minecraft minecraft = Minecraft.getInstance();
        BuildView view = new BuildView(build, new BuildPower(build), minecraft.level != null && minecraft.player != null
                ? minecraft.level.getBiome(minecraft.player.blockPosition()).value() : null);
        BlockRenderDispatcher models = minecraft.getBlockRenderer();
        TextureAtlasSprite missing = minecraft.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(MissingTextureAtlasSprite.getLocation());
        CompletableFuture.supplyAsync(() -> compile(build, view, models, missing), Util.backgroundExecutor()).whenCompleteAsync((layers, error) -> {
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
            solid.close();
            solid = null;
        }
        if (translucent != null) {
            translucent.close();
            translucent = null;
        }
    }

    // ---- making ----

    private static List<Pending> compile(Build build, BuildView view, BlockRenderDispatcher models, TextureAtlasSprite missing) {
        Pending solid = new Pending();
        Pending translucent = new Pending();
        PoseStack pose = new PoseStack();
        RandomSource random = RandomSource.create();
        ModelBlockRenderer.enableCaching();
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
                if (state.getRenderShape() == RenderShape.MODEL) {
                    long seed = state.getSeed(pos);
                    BakedModel model = models.getBlockModel(state);
                    ModelData data = model.getModelData(view, pos, state, ModelData.EMPTY);
                    random.setSeed(seed);
                    for (RenderType layer : model.getRenderTypes(state, random, data)) {
                        pose.pushPose();
                        pose.translate(pos.getX(), pos.getY(), pos.getZ());
                        models.getModelRenderer().tesselateBlock(view, model, state, pos, pose, (layer == RenderType.translucent() ? translucent : solid).vertices,
                                true, random, seed, OverlayTexture.NO_OVERLAY, data, layer);
                        pose.popPose();
                    }
                } else if (!isHidden(view, pos)) {
                    // Chests, signs and the like are drawn by code that needs a world, so here they are plain boxes.
                    VoxelShape shape = state.getShape(view, pos);
                    if (!shape.isEmpty()) {
                        box(solid.vertices, pos, shape.bounds(), models.getBlockModelShaper().getParticleIcon(state));
                    }
                }
            }
        } finally {
            ModelBlockRenderer.clearCache();
        }
        return List.of(solid, translucent);
    }

    private static boolean isHidden(BuildView view, BlockPos pos) {
        for (Direction side : Direction.values()) {
            if (!view.getBlockState(pos.relative(side)).isSolidRender(view, pos.relative(side))) {
                return false;
            }
        }
        return true;
    }

    private static void box(VertexConsumer vertices, BlockPos pos, AABB box, TextureAtlasSprite sprite) {
        for (Direction side : Direction.values()) {
            float shade = BuildView.shade(side);
            for (Vector3f corner : corners(side, box)) {
                float u = side.getAxis() == Direction.Axis.X ? corner.z : corner.x;
                float v = side.getAxis() == Direction.Axis.Y ? corner.z : 1.0F - corner.y;
                vertices.addVertex(pos.getX() + corner.x, pos.getY() + corner.y, pos.getZ() + corner.z).setColor(shade, shade, shade, 1.0F)
                        .setUv(sprite.getU(u), sprite.getV(v)).setLight(LightTexture.FULL_BRIGHT).setNormal(side.getStepX(), side.getStepY(), side.getStepZ());
            }
        }
    }

    /** One side of a box, counterclockwise from the outside. */
    static List<Vector3f> corners(Direction side, AABB box) {
        // Two directions along the side that turn left as seen from the outside.
        Direction right = side.getAxis() == Direction.Axis.Y ? Direction.EAST : side.getCounterClockWise();
        Vec3i up = side.getNormal().cross(right.getNormal());
        List<Vector3f> corners = new ArrayList<>(4);
        for (int[] at : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
            Vec3i corner = side.getNormal().offset(right.getNormal().multiply(at[0])).offset(up.multiply(at[1]));
            corners.add(new Vector3f((float) (corner.getX() > 0 ? box.maxX : box.minX), (float) (corner.getY() > 0 ? box.maxY : box.minY),
                    (float) (corner.getZ() > 0 ? box.maxZ : box.minZ)));
        }
        return corners;
    }

    // ---- drawing ----

    /** Draws the solid blocks, then the see-through ones, with the state that is set up: a shader for blocks, and their textures. */
    void draw(Matrix4f modelView) {
        FogRenderer.setupNoFog();
        draw(solid, modelView);
        draw(translucent, modelView);
        VertexBuffer.unbind();
    }

    private static void draw(@Nullable VertexBuffer layer, Matrix4f modelView) {
        ShaderInstance shader = RenderSystem.getShader();
        if (layer != null && shader != null) {
            if (shader.CHUNK_OFFSET != null) {
                shader.CHUNK_OFFSET.set(0.0F, 0.0F, 0.0F);
            }
            layer.bind();
            layer.drawWithShader(modelView, RenderSystem.getProjectionMatrix(), shader);
        }
    }
}
