package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.deepdaddyttv.deepnullreforged.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/**
 * A build drawn in a screen from above one of its corners.
 *
 * @param turn  how far it is turned, in degrees
 * @param scale the size of a block in pixels
 */
record BuildPicture(BuildMesh mesh, float turn, float tilt, int x0, int y0, int x1, int y1, float scale) {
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
        return new BuildPicture(mesh, turn, tilt, x0, y0, x1, y1, scale);
    }

    void draw(GuiGraphicsExtractor graphics) {
        if (mesh.isClosed()) {
            return;
        }
        Vec3i size = mesh.size();
        graphics.raw().flush();
        PoseStack pose = graphics.raw().pose();
        pose.pushPose();
        pose.translate((x0 + x1) / 2.0F, (y0 + y1) / 2.0F, 0.0F);
        // Screens are drawn in a limited depth, too little for the longest builds at this size.
        float depth = Math.min(1.0F, 900.0F / (scale * (size.getX() + size.getY() + size.getZ())));
        pose.scale(scale, -scale, scale * depth);
        pose.mulPose(Axis.XP.rotationDegrees(tilt));
        pose.mulPose(Axis.YP.rotationDegrees(turn));
        pose.translate(-size.getX() / 2.0F, -size.getY() / 2.0F, -size.getZ() / 2.0F);
        Matrix4f place = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose());
        pose.popPose();

        // The picture has the depth to itself, so what is drawn before and after it doesn't cut into it.
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        RenderType.cutout().setupRenderState();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        mesh.draw(place);
        RenderType.cutout().clearRenderState();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
    }
}
