package com.bakeriesopenkitchen.client;

import com.bakeriesopenkitchen.CakeLayers;
import com.bakeriesopenkitchen.FillingMould;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.renyigesai.bakeries.common.items.MouldPasteItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.List;

/**
 * What lies on a cupboard's top (2026-12-03, author): the stacked cake layers and what is in a mould being filled. Both
 * are drawn with Bakeries' own block textures, which its models already put on the block atlas: its custom cake's cake
 * base part for a slice (half its height; tinted coffee brown when soaked) and its custom cake's cream models for cream
 * (2026-12-04, author), its cake parts' mashed taro and cocoa for what else is spread, white concrete tinted with the
 * batter's colour (Bakeries' MouldPasteItem) for poured batter. Things that are laid on lie flat, as on the oven's
 * shelves.
 */
final class CakeRenderers {
    private CakeRenderers() {}

    static TextureAtlasSprite sprite(String id) {
        return Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(ResourceLocation.parse(id));
    }

    static VertexConsumer buffer(MultiBufferSource buffers) {
        return buffers.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
    }

    /**
     * A box, in pixels of the block. Top and bottom show the sprite's region {@code flat} (u0, v0, u1, v1 in sixteenths
     * of the sprite), the four sides its region {@code side}.
     */
    static void box(PoseStack pose, VertexConsumer buffer, float x0, float y0, float z0, float x1, float y1, float z1,
                    TextureAtlasSprite sprite, float[] flat, float[] side, int colour, int light, int overlay) {
        box(pose, buffer, x0, y0, z0, x1, y1, z1, sprite, flat, sprite, flat, side, colour, light, overlay);
    }

    /** The same, with the top from another sprite ({@code top}, its region {@code flat}); the bottom shows the side sprite's region {@code bottom}. */
    static void box(PoseStack pose, VertexConsumer buffer, float x0, float y0, float z0, float x1, float y1, float z1,
                    TextureAtlasSprite top, float[] flat, TextureAtlasSprite sprite, float[] bottom, float[] side, int colour, int light, int overlay) {
        PoseStack.Pose last = pose.last();
        x0 /= 16F; y0 /= 16F; z0 /= 16F; x1 /= 16F; y1 /= 16F; z1 /= 16F;
        quad(buffer, last, top, flat, colour, light, overlay, 0, 1, 0, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        quad(buffer, last, sprite, bottom, colour, light, overlay, 0, -1, 0, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1);
        quad(buffer, last, sprite, side, colour, light, overlay, 0, 0, -1, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0);
        quad(buffer, last, sprite, side, colour, light, overlay, 0, 0, 1, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1);
        quad(buffer, last, sprite, side, colour, light, overlay, -1, 0, 0, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1);
        quad(buffer, last, sprite, side, colour, light, overlay, 1, 0, 0, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0);
    }

    /** Four corners, the first at the region's (u0, v0), then (u0, v1), (u1, v1), (u1, v0). */
    private static void quad(VertexConsumer buffer, PoseStack.Pose pose, TextureAtlasSprite sprite, float[] uv, int colour, int light, int overlay,
                             float nx, float ny, float nz, float... corners) {
        float[][] at = {{uv[0], uv[1]}, {uv[0], uv[3]}, {uv[2], uv[3]}, {uv[2], uv[1]}};
        int r = colour >> 16 & 255, g = colour >> 8 & 255, b = colour & 255;
        for (int i = 0; i < 4; i++)
            buffer.addVertex(pose, corners[i * 3], corners[i * 3 + 1], corners[i * 3 + 2]).setColor(r, g, b, 255)
                    .setUv(sprite.getU(at[i][0] / 16F), sprite.getV(at[i][1] / 16F)).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }

    /** A thing laid flat, its middle at (x, y, z) pixels, {@code size} of a block across. */
    static void flat(ItemStack stack, Level level, PoseStack pose, MultiBufferSource buffers, int light, int overlay, int seed, float x, float y, float z, float size) {
        pose.pushPose();
        pose.translate(x / 16F, y / 16F, z / 16F);
        pose.mulPose(Axis.XP.rotationDegrees(90F));
        pose.scale(size, size, size);
        Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, light, overlay, pose, buffers, level, seed);
        pose.popPose();
    }

    /** Turns the pose so that the block's own frame is that of its model for facing south (as the blockstates turn it). */
    static void face(PoseStack pose, Direction facing) {
        pose.translate(0.5F, 0F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-(facing.toYRot())));
        pose.translate(-0.5F, 0F, -0.5F);
    }

    /**
     * The layers, bottom first: slices 4 pixels high like half a cake base, spread a pixel thick, a dusting half that.
     * Regions of Bakeries' textures, in sixteenths (2026-12-04, author's screenshot: the spread was drawn with twice its
     * region, so half of it was the texture's empty part and the slice showed through):
     * <ul>
     *   <li>cake base (the custom cake's part, 32 px): top crust 0–5, bottom 0–5 × 5–10, side 5–10 × 0–4 (8 px of cake).
     *   The lower of two slices is the cake base's lower half with the cut face on top, the upper one its upper half with
     *   the crust on top. Bakeries has no cut face across a cake base (its placed cake base's cut is down one side, crust
     *   along an edge: drawn on top it was an L of crust, 2026-12-04 author's screenshot), so ours is made after its
     *   slice's item icon by bakeries_open_kitchen/generate_slice_texture.py: 0–10 is the face, a pixel of crust round it;</li>
     *   <li>cream and cocoa cream (32 px): top 0–5, side 0–5 × 5–7 (4 px of cream);</li>
     *   <li>mashed taro (16 px): only a strip 0–10 × 0–3.</li>
     * </ul>
     */
    static final class LayersRenderer implements BlockEntityRenderer<CakeLayers.Layers> {
        static final float[] CRUST = {0, 0, 5, 5}, BOTTOM = {0, 5, 5, 10}, CUT_TOP = {0, 0, 10, 10}, UPPER_SIDE = {5, 0, 10, 2}, LOWER_SIDE = {5, 2, 10, 4};
        /** The cut face, ours (see above); a soaked slice has it tinted, as its sides are. */
        static final String CUT_SPRITE = "bakeries_open_kitchen:block/cake_slice_cut";
        /**
         * The line between two slices (2026-12-04, author): half a pixel high, the darkest crust of Bakeries' slice icon,
         * a hair outside the slices' sides.
         */
        static final float SEAM = 0.5F;
        static final float[] SEAM_REGION = {0, 0, 16, 1};
        static final int SEAM_COLOUR = 0x733813;
        /** Bakeries' cream part models are a shell from 3.975 to 8.025 pixels up, the upper half of its 8-pixel cake base. */
        static final float CREAM_FROM = 4F;
        static final float[] CREAM_TOP = {0, 0, 5, 5}, CREAM_SIDE = {0, 5, 5, 5.5F}, DUST_SIDE = {0, 5, 5, 5.25F}, TARO_TOP = {0, 0, 10, 3}, TARO_SIDE = {0, 0, 10, 1};

        LayersRenderer(BlockEntityRendererProvider.Context context) {}

        @Override
        public void render(CakeLayers.Layers be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            Level level = be.getLevel();
            if (level == null) return;
            List<ItemStack> layers = be.layers;
            float y = 0F;
            int seed = (int) be.getBlockPos().asLong(), slices = 0;
            for (int i = 0; i < layers.size(); i++) {
                CakeLayers.Look look = CakeLayers.look(layers.get(i));
                if (look.sprite == null) {
                    flat(layers.get(i), level, pose, buffers, light, overlay, seed + i, 8F, y + 0.5F, 8F, 0.45F);
                } else if (look == CakeLayers.Look.SLICE || look == CakeLayers.Look.SOAKED) {
                    boolean lower = slices++ == 0;
                    // A slice right on a slice: a dark line round the cut, so two slices do not pass for a whole cake base.
                    if (i > 0 && CakeLayers.isSlice(layers.get(i - 1)))
                        box(pose, buffer(buffers), 2.99F, y - SEAM / 2, 2.99F, 13.01F, y + SEAM / 2, 13.01F, sprite("minecraft:block/white_concrete"),
                                SEAM_REGION, SEAM_REGION, SEAM_COLOUR, light, overlay);
                    box(pose, buffer(buffers), 3, y, 3, 13, y + look.height, 13, sprite(lower ? CUT_SPRITE : look.sprite),
                            lower ? CUT_TOP : CRUST, sprite(look.sprite), BOTTOM, lower ? LOWER_SIDE : UPPER_SIDE, look.tint, light, overlay);
                } else if (look.model != null) {
                    // Over the slice under it, as on the custom cake; cheese cream's piped dots only on top of the stack.
                    String model = look == CakeLayers.Look.CHEESE && i < layers.size() - 1 ? CakeLayers.Look.CREAM.model : look.model;
                    part(pose, buffers, model, y - 4F - CREAM_FROM, light, overlay);
                } else {
                    // What is spread reaches a hair past the slice's edge, as cream does.
                    boolean taro = look == CakeLayers.Look.TARO;
                    box(pose, buffer(buffers), 2.97F, y, 2.97F, 13.03F, y + look.height, 13.03F, sprite(look.sprite),
                            taro ? TARO_TOP : CREAM_TOP, taro ? TARO_SIDE : look == CakeLayers.Look.DUST ? DUST_SIDE : CREAM_SIDE, look.tint, light, overlay);
                }
                y += look.height;
            }
        }
    }

    /** One of Bakeries' cake part models (as its custom cake draws them), raised by {@code y} pixels. */
    static void part(PoseStack pose, MultiBufferSource buffers, String id, float y, int light, int overlay) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(ModelResourceLocation.standalone(ResourceLocation.parse(id)));
        pose.pushPose();
        pose.translate(0F, y / 16F, 0F);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffer(buffers), null, model, 1F, 1F, 1F, light, overlay);
        pose.popPose();
    }

    /**
     * What is in a mould: poured batter as a surface 4 pixels deep inside the cake mould's walls, doughs lying in a row in
     * the toast mould. The mould itself is Bakeries' model, given by the blockstate.
     */
    static final class MouldRenderer implements BlockEntityRenderer<FillingMould.Contents> {
        static final float[] WHOLE = {0, 0, 16, 16}, STRIP = {0, 0, 16, 4};

        MouldRenderer(BlockEntityRendererProvider.Context context) {}

        @Override
        public void render(FillingMould.Contents be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            Level level = be.getLevel();
            if (level == null || be.contents.isEmpty()) return;
            FillingMould.Rule rule = FillingMould.rule(be.kind());
            pose.pushPose();
            face(pose, be.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING));
            if (rule.liquid()) {
                int colour = BuiltInRegistries.ITEM.get(ResourceLocation.parse(rule.result())) instanceof MouldPasteItem paste ? paste.getColor() : 0xFFF8CA;
                box(pose, buffer(buffers), 3F, 1F, 3F, 13F, 5F, 13F, sprite("minecraft:block/white_concrete"), WHOLE, STRIP, colour, light, overlay);
            } else {
                int seed = (int) be.getBlockPos().asLong();
                for (int i = 0; i < be.contents.size(); i++)
                    flat(be.contents.get(i), level, pose, buffers, light, overlay, seed + i, 5.5F + i * 2.5F, 1.2F + i * 0.05F, 8F, 0.3F);
            }
            pose.popPose();
        }
    }
}
