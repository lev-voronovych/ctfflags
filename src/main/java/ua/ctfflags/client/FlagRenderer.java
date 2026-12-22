package ua.ctfflags.client;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.flag.*;
import ua.ctfflags.team.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.network.*;


import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

public class FlagRenderer implements BlockEntityRenderer<FlagBlockEntity> {
    private static final ResourceLocation WHITE = new ResourceLocation(CtfFlags.ID, "textures/misc/white.png");
    /** Понад цей радіус малюється лише контур, щоб не навантажувати клієнт. */
    private static final int FILL_LIMIT = 24;
    private final Font font;

    public FlagRenderer(BlockEntityRendererProvider.Context context) { font = context.getFont(); }

    @Override
    public boolean shouldRenderOffScreen(FlagBlockEntity be) { return true; }

    @Override
    public int getViewDistance() { return 128; }

    @Override
    public void render(FlagBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        Level level = be.getLevel();
        if (level == null) return;
        drawZone(be, level, pose, buffers.getBuffer(RenderType.entityTranslucent(WHITE)));
        drawLabel(be, pose, buffers);
    }

    private void drawZone(FlagBlockEntity be, Level level, PoseStack pose, VertexConsumer out) {
        if (be.zoneCache == null || level.getGameTime() - be.zoneCacheTime > 40) {
            be.zoneCache = build(level, be.getBlockPos(), be.radius);
            be.zoneCacheTime = level.getGameTime();
        }
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        int rgb = be.color.rgb;
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        for (float[] c : be.zoneCache) {
            int a = c[3] > 0 ? 170 : 60;
            vertex(out, m, n, c[0], c[1], c[2], r, g, b, a);
            vertex(out, m, n, c[0], c[1], c[2] + 1, r, g, b, a);
            vertex(out, m, n, c[0] + 1, c[1], c[2] + 1, r, g, b, a);
            vertex(out, m, n, c[0] + 1, c[1], c[2], r, g, b, a);
        }
    }

    private static void vertex(VertexConsumer out, Matrix4f m, Matrix3f n, float x, float y, float z,
                               int r, int g, int b, int a) {
        out.vertex(m, x, y, z).color(r, g, b, a).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(n, 0, 1, 0).endVertex();
    }

    /** Коло з клітинок, що повторює рельєф. */
    private static List<float[]> build(Level level, BlockPos origin, int radius) {
        List<float[]> cells = new ArrayList<>();
        double outer = (double) radius * radius;
        double inner = (radius - 1.0) * (radius - 1.0);
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double d = dx * dx + dz * dz;
                if (d > outer) continue;
                boolean edge = d > inner;
                if (!edge && radius > FILL_LIMIT) continue;
                for (int dy = 4; dy >= -6; dy--) {
                    BlockPos below = origin.offset(dx, dy - 1, dz);
                    BlockState state = level.getBlockState(below);
                    if (state.is(CtfFlags.FLAG.get())) continue;
                    var shape = state.getCollisionShape(level, below);
                    if (shape.isEmpty()) continue;
                    BlockPos above = below.above();
                    if (level.getBlockState(above).isSolidRender(level, above)) continue;
                    float y = dy - 1 + (float) shape.bounds().maxY + 0.02F;
                    cells.add(new float[]{dx, y, dz, edge ? 1 : 0});
                    break;
                }
            }
        }
        return cells;
    }

    private void drawLabel(FlagBlockEntity be, PoseStack pose, MultiBufferSource buffers) {
        pose.pushPose();
        pose.translate(0.5, 2.5, 0.5);
        pose.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        pose.scale(-0.025F, -0.025F, 0.025F);
        line(Component.literal(be.name), 0, 0xFF000000 | be.color.rgb, pose, buffers);
        line(Component.translatable("ctfflags.label.owner", be.ownerName), 10, 0xFFFFFFFF, pose, buffers);
        pose.popPose();
    }

    private void line(Component text, int y, int color, PoseStack pose, MultiBufferSource buffers) {
        font.drawInBatch(text, -font.width(text) / 2F, y, color, false, pose.last().pose(), buffers,
                Font.DisplayMode.NORMAL, 0x90000000, LightTexture.FULL_BRIGHT);
    }
}
