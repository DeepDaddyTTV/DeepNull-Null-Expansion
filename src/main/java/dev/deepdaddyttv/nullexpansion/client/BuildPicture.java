package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.deepdaddyttv.nullexpansion.mixin.GuiGraphicsAccessor;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import com.mojang.renderpearl.api.commands.RenderPass;
import dev.deepdaddyttv.nullexpansion.mixin.PictureTextures;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.BlockRenderPipelineVariant;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.function.Consumer;

/**
 * A build drawn in a screen from above one of its corners.
 *
 * @param turn  how far it is turned, in degrees
 * @param scale the size of a block in pixels
 */
record BuildPicture(BuildMesh mesh, float turn, float tilt, int x0, int y0, int x1, int y1, float scale, @Nullable ScreenRectangle bounds) implements PictureInPictureRenderState {
    /** The same view as blocks have in the inventory. */
    static final float TURN = 225.0F;
    static final float TILT = 30.0F;

    /** As large as fits. */
    static BuildPicture fitting(BuildMesh mesh, float turn, float tilt, int x0, int y0, int x1, int y1) {
        Vec3i size = mesh.size();
        float sin = Math.abs(Mth.sin(turn * Mth.DEG_TO_RAD));
        float cos = Math.abs(Mth.cos(turn * Mth.DEG_TO_RAD));
        float width = size.getX() * cos + size.getZ() * sin;
        float height = size.getY() * Mth.cos(tilt * Mth.DEG_TO_RAD) + (size.getX() * sin + size.getZ() * cos) * Math.abs(Mth.sin(tilt * Mth.DEG_TO_RAD));
        // A tiny build shouldn't be blown up to giant blocks.
        float scale = Math.min(Math.min((x1 - x0) / width, (y1 - y0) / height), (y1 - y0) / 3.0F);
        return new BuildPicture(mesh, turn, tilt, x0, y0, x1, y1, scale, PictureInPictureRenderState.getBounds(x0, y0, x1, y1, null));
    }

    void draw(GuiGraphicsExtractor graphics) {
        ((GuiGraphicsAccessor) graphics).nullexpansion$state().addPicturesInPictureState(this);
    }

    @Override
    public @Nullable ScreenRectangle scissorArea() {
        return null;
    }

    static final class Renderer extends PictureInPictureRenderer<BuildPicture> {
        private @Nullable BuildPicture last;

        @Override
        public Class<BuildPicture> getRenderStateClass() {
            return BuildPicture.class;
        }

        @Override
        protected void renderToTexture(BuildPicture picture, PoseStack pose, SubmitNodeCollector collector) {
            last = picture;
            if (picture.mesh.isClosed()) {
                return;
            }
            Vec3i size = picture.mesh.size();
            pose.scale(1.0F, -1.0F, -1.0F);
            // The picture is 1000 deep both ways, too little for the longest builds at this size.
            float depth = Math.min(1.0F, 900.0F / (pose.last().pose().getScale(new Vector3f()).x * (size.getX() + size.getY() + size.getZ())));
            pose.scale(1.0F, 1.0F, depth);
            pose.rotate(Axis.XP.rotationDegrees(picture.tilt));
            pose.rotate(Axis.YP.rotationDegrees(picture.turn));
            pose.translate(-size.getX() / 2.0F, -size.getY() / 2.0F, -size.getZ() / 2.0F);
            Consumer<RenderPass> build = picture.mesh.prepare(pipeline(BlockRenderPipelineVariant.CUTOUT), pipeline(BlockRenderPipelineVariant.TRANSLUCENT),
                    RenderSystem.getModelViewMatrixCopy().mul(pose.last().pose()), new Vector4f(1.0F));
            PictureTextures textures = (PictureTextures) (Object) this;
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "DraftNull build",
                    RenderPassLayouts.COLOR_DEPTH, textures.nullexpansion$color(), textures.nullexpansion$depth())) {
                build.accept(pass);
            }
        }

        private static RenderPipeline pipeline(BlockRenderPipelineVariant variant) {
            return RenderPipelines.block(new RenderPipelines.BlockParameters(variant, null));
        }

        /** Nothing moves in a build, so a picture stays until something else is shown. */
        @Override
        protected boolean textureIsReadyToBlit(BuildPicture picture) {
            return last != null && last.mesh == picture.mesh && last.turn == picture.turn && last.tilt == picture.tilt && last.scale == picture.scale;
        }

        @Override
        protected float getTranslateY(int height, int guiScale) {
            return height / 2.0F;
        }

        @Override
        protected String getTextureLabel() {
            return "DraftNull build";
        }
    }
}
