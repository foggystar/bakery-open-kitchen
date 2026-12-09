package com.bakeriesopenkitchen.client;

import com.bakeriesopenkitchen.DoughTableOpenKitchen;
import com.bakeriesopenkitchen.FermentationOpenKitchen;
import com.bakeriesopenkitchen.OpenKitchenMod;
import com.bakeriesopenkitchen.OvenOpenKitchen;
import com.bakeriesopenkitchen.Shelves;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.renyigesai.bakeries.BakeriesMod;
import com.renyigesai.bakeries.common.blocks.blander.BlenderBlock;
import com.renyigesai.bakeries.common.blocks.blander.BlenderBlockEntity;
import com.renyigesai.bakeries.common.blocks.cupboard.CupboardBlockEntity;
import com.renyigesai.bakeries.common.blocks.dough_crafting_table.DoughCraftingTableBlockEntity;
import com.renyigesai.bakeries.common.blocks.fermentation_box.FermentationBoxBlockEntity;
import com.renyigesai.bakeries.common.blocks.oven.OvenBlockEntity;
import com.renyigesai.bakeries.common.client.render.block.FermentationBoxRender;
import com.renyigesai.bakeries.common.client.render.block.OvenRender;
import com.renyigesai.bakeries.common.init.BakeriesBlocks;
import com.renyigesai.bakeries.common.network.to_server.FermentationBoxMessage;
import com.renyigesai.bakeries.common.network.to_server.OvenButtonMessage;
import com.renyigesai.bakeries.common.recipe.oven.OvenRecipe;
import com.renyigesai.bakeries.common.tag.CommonTags;
import com.renyigesai.bakeries.common.utils.measurer.ClientUtilsMeasurer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Optional;

/**
 * 烘焙坊：明厨 on the client. What a machine is doing is shown by the food in it, the way Kaleidoscope Cookery draws its
 * pots (author, 2026-12-03): the thing itself changes size, turns into what it becomes, goes dark when it burns. No bars,
 * no lamps, no words; the only numbers are the oven's temperature and the fermentation box's time, each while its knobs
 * are looked at, and the fermentation box's day (temperature, time, suggested time) while the gauge on its top is
 * (2026-12-04, author).
 * <ul>
 *   <li>Oven and fermentation box: Bakeries' own drawing of the shelves, replaced (OvenRenderMixin,
 *   FermentationBoxRenderMixin) by the same drawing with a size and a darkness per place.</li>
 *   <li>Blender: the bowl's contents and the container, added to Bakeries' drawing (BlenderRendererMixin).</li>
 *   <li>Dough crafting table: a renderer of its own for the board ({@link BoardRenderer}); Bakeries has none.</li>
 *   <li>The scroll wheel: over the oven's knobs it sets the temperature, over the fermentation box's the time (Bakeries'
 *   own packets), over a board with dough on it it picks the shape.</li>
 * </ul>
 */
public final class OpenKitchenClient {
    private OpenKitchenClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerBlockEntityRenderer(BakeriesBlocks.Entities.DOUGH_CRAFTING_TABLE_ENTITY.get(), BoardRenderer::new);
            event.registerBlockEntityRenderer(BakeriesBlocks.Entities.CUPBOARD_ENTITY.get(), TopRenderer::new);
            event.registerBlockEntityRenderer(com.bakeriesopenkitchen.OpenKitchenBlocks.CAKE_LAYERS_ENTITY.get(), CakeRenderers.LayersRenderer::new);
            event.registerBlockEntityRenderer(com.bakeriesopenkitchen.OpenKitchenBlocks.FILLING_MOULD_ENTITY.get(), CakeRenderers.MouldRenderer::new);
        });
        NeoForge.EVENT_BUS.addListener(OpenKitchenClient::scroll);
        NeoForge.EVENT_BUS.addListener(OpenKitchenClient::readout);
    }

    // ---------------------------------------------------------------- shelves
    /** The oven's upper knob: three quarters of a turn from 0° to 500°. */
    public static float knobAngle(int temperature) {
        return (float) Math.toRadians(Mth.clamp(temperature, 0, 500) / 500F * 270F);
    }

    /**
     * The fermentation box's lamp and knob (2026-12-06, author: the left button a lamp like the oven's, the middle one a
     * knob that turns like the oven's, in the yellow of a clock's case). Bakeries builds two dark knobs into the box's
     * body, which cannot turn (the oven's are parts of their own); FermentationBoxModelMixin leaves both out as the model
     * is built ({@link #ownKnob}) and {@link #fermentationControls} draws these in their places. Model units: Y down,
     * the front towards -Z, 24 at the block's bottom.
     * <p>
     * The texture is ours (bakeries_open_kitchen/generate_fermentation_controls.py): Bakeries' knob, its two greys
     * swapped for two yellows of the vanilla clock, at 0, 0; the oven's lamp, one pixel, dark at 6, 0 and lit at 7, 0.
     */
    static final ResourceLocation CONTROLS = ResourceLocation.fromNamespaceAndPath(OpenKitchenMod.MOD_ID, "textures/block/fermentation_controls.png");
    static final int CONTROLS_W = 8, CONTROLS_H = 4;
    /** The knob in the middle: Bakeries' own box (-1 to 1 across, 13.5 to 15.5 up, a pixel out of the strip) about its middle. */
    static final ModelPart TIME_KNOB = timeKnobPart();
    /** The lamp: the one pixel in the middle of where the left knob was (-5 to -4 across, 14 to 15 up), flat on the strip. */
    static final float LAMP_LEFT = -5F / 16F, LAMP_LOW = 14F / 16F, LAMP_SIZE = 1F / 16F, LAMP_Z = 7.02F / 16F;

    private static ModelPart timeKnobPart() {
        PartDefinition root = new MeshDefinition().getRoot();
        root.addOrReplaceChild("knob", CubeListBuilder.create().texOffs(0, 0).addBox(-1F, -1F, -1F, 2F, 2F, 1F, new CubeDeformation(0F)), PartPose.offset(0F, 24F - 14.5F, -7F));
        return root.bake(CONTROLS_W, CONTROLS_H).getChild("knob");
    }

    /** Whether a box of Bakeries' model of the fermentation box is one of its two knobs: 2 by 2, a pixel out of the front. */
    public static boolean ownKnob(float x, float y, float z, float w, float h, float d) {
        return (x == -6F || x == -1F) && y == -15.5F && z == -8F && w == 2F && h == 2F && d == 1F;
    }

    /** The knob: three quarters of a turn from the least time to the most, as the oven's from 0° to 500°. */
    public static float timeKnobAngle(int time) {
        float turned = (Mth.clamp(time, FermentationOpenKitchen.MIN_TIME, FermentationOpenKitchen.MAX_TIME) - FermentationOpenKitchen.MIN_TIME) / (float) (FermentationOpenKitchen.MAX_TIME - FermentationOpenKitchen.MIN_TIME);
        return (float) Math.toRadians(turned * 270F);
    }

    /**
     * The knob, turned to the time set, lit as the body is and drawn as Bakeries draws the body (its renderBlock); the
     * lamp, lit while dough is rising ({@link FermentationOpenKitchen#rising}) and then glowing as the oven's does.
     */
    static void fermentationControls(Level level, FermentationBoxBlockEntity box, PoseStack pose, MultiBufferSource buffers, int overlay) {
        pose.pushPose();
        pose.translate(0F, 1.5F, 0F);
        pose.mulPose(Axis.XP.rotationDegrees(180F));
        pose.scale(0.9995F, 0.9995F, 0.9995F);
        TIME_KNOB.zRot = timeKnobAngle(box.getFermentationMaxTime());
        TIME_KNOB.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(CONTROLS)), LevelRenderer.getLightColor(level, box.getBlockPos()), overlay);
        pose.popPose();

        boolean lit = FermentationOpenKitchen.rising(level, box);
        int light = LevelRenderer.getLightColor(level, box.getBlockPos().relative(Shelves.front(box.getBlockState())));
        lamp(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(CONTROLS)), lit, light, overlay);
        if (lit) lamp(pose, buffers.getBuffer(RenderType.eyes(CONTROLS)), true, light, overlay);
    }

    private static void lamp(PoseStack pose, VertexConsumer buffer, boolean lit, int light, int overlay) {
        PoseStack.Pose last = pose.last();
        // the middle of its texel
        float u = ((lit ? 7 : 6) + 0.5F) / CONTROLS_W, v = 0.5F / CONTROLS_H;
        float[][] corners = {{LAMP_LEFT, LAMP_LOW}, {LAMP_LEFT + LAMP_SIZE, LAMP_LOW}, {LAMP_LEFT + LAMP_SIZE, LAMP_LOW + LAMP_SIZE}, {LAMP_LEFT, LAMP_LOW + LAMP_SIZE}};
        for (float[] c : corners)
            buffer.addVertex(last, c[0], c[1], LAMP_Z).setColor(255, 255, 255, 255).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(last, 0, 0, 1);
    }

    /**
     * Dough in the oven swells a little and browns as it bakes; above the recipe's highest temperature it goes black
     * instead (it will be charcoal). Anything else lies there as it is.
     */
    public static void ovenShelves(OvenBlockEntity oven, float partialTick, PoseStack pose, MultiBufferSource buffers, int overlay) {
        Level level = oven.getLevel();
        if (level == null) return;
        int light = LevelRenderer.getLightColor(level, oven.getBlockPos());
        int seed = (int) oven.getBlockPos().asLong() + 1;
        for (int slot = 0; slot < oven.getItemHandler().getSlots(); slot++) {
            ItemStack stack = oven.getItem(slot);
            if (stack.isEmpty()) continue;
            float size = 1F, brightness = 1F;
            Optional<OvenRecipe> recipe = OvenOpenKitchen.recipe(level, stack);
            if (recipe.isPresent()) {
                int total = oven.max_cooking_times[slot] > 0 ? oven.max_cooking_times[slot] : recipe.get().getTime();
                float done = total > 0 ? Mth.clamp(oven.cooking_times[slot] / (float) total, 0F, 1F) : 0F;
                boolean tooHot = oven.getTemperature() > recipe.get().getMaxTemperature();
                size = 0.85F + 0.15F * done;
                brightness = Mth.lerp(done, 1F, tooHot ? 0.1F : 0.8F);
            }
            pose.pushPose();
            pose.translate(OvenRender.VEC2S[slot].x, (slot > 2 ? 0.34375F : 0.59375F) + OvenRender.YS[slot], OvenRender.VEC2S[slot].y);
            pose.mulPose(Axis.YP.rotationDegrees(stack.is(CommonTags.UPRIGHT_ON_OVEN) ? 90F : 0F));
            pose.scale(0.35F, 0.35F, 0.35F);
            shelfItem(stack, level, pose, buffers, dim(light, brightness), overlay, seed, size);
            pose.popPose();
        }
    }

    /** Rising dough grows until it turns; fermented dough that came out perfect is a little plumper. */
    public static void fermentationShelves(FermentationBoxBlockEntity box, float partialTick, PoseStack pose, MultiBufferSource buffers, int overlay) {
        Level level = box.getLevel();
        if (level == null) return;
        int light = LevelRenderer.getLightColor(level, box.getBlockPos());
        int seed = (int) box.getBlockPos().asLong() + 1;
        fermentationGauge(level, box, pose, buffers, overlay);
        fermentationControls(level, box, pose, buffers, overlay);
        for (int slot = 0; slot < box.getHandlerItems().getSlots(); slot++) {
            ItemStack stack = box.getItem(slot);
            if (stack.isEmpty()) continue;
            float size = 1F;
            if (FermentationOpenKitchen.recipe(level, stack).isPresent()) size = 0.7F + 0.3F * FermentationOpenKitchen.risen(box, slot, partialTick);
            else if (FermentationOpenKitchen.perfect(stack)) size = 1.1F;
            pose.pushPose();
            pose.translate(FermentationBoxRender.VEC2S[slot].x, (slot > 2 ? 0.28125F : 0.59375F) + FermentationBoxRender.YS[slot], FermentationBoxRender.VEC2S[slot].y);
            pose.scale(0.35F, 0.35F, 0.35F);
            shelfItem(stack, level, pose, buffers, light, overlay, seed, size);
            pose.popPose();
        }
    }

    /**
     * The gauge of Bakeries' screen of the box, drawn again at two texels to a pixel of the block (2026-12-06, author: the
     * screen's own 25 by 16 was far finer than the box's texture), without the screen's dark board around it: our
     * texture, made by bakeries_open_kitchen/generate_fermentation_gauge.py. Its blue, red and white are the screen's,
     * its rim, case and face the greys of the box's own texture (author: the screen's near black stood out).
     */
    static final ResourceLocation GAUGE = ResourceLocation.fromNamespaceAndPath(OpenKitchenMod.MOD_ID, "textures/block/fermentation_gauge.png");
    static final float GAUGE_W = 10, GAUGE_H = 6;
    /**
     * On the strip of knobs along the top of the front (3 pixels, 13 to 16 up), right of the lamp and the knob, over the little dial
     * Bakeries' model has there (3 to 6 across, its needle just in front of it): 5 pixels across and the strip's 3 high
     * (2 to 7 across, on the half-pixel grid), a quarter pixel in front of the strip.
     */
    static final float GAUGE_ACROSS = 5F / 16F, GAUGE_X = 4.5F / 16F, GAUGE_MIDDLE = 14.5F / 16F, GAUGE_Z = 7.25F / 16F;

    /**
     * The gauge on the strip of knobs (2026-12-04, author: first on the top, then the right side, then smaller here, where
     * the time is set): looking at the strip shows the day's temperature and times ({@link #readout}). The pose here is
     * Bakeries' (the box's middle at the bottom, turned so that its front is +Z), so it is read from +Z with +X on the right.
     */
    static void fermentationGauge(Level level, FermentationBoxBlockEntity box, PoseStack pose, MultiBufferSource buffers, int overlay) {
        int light = LevelRenderer.getLightColor(level, box.getBlockPos().relative(Shelves.front(box.getBlockState())));
        float half = GAUGE_ACROSS / 2, tall = GAUGE_ACROSS * GAUGE_H / GAUGE_W;
        float left = GAUGE_X - half, right = GAUGE_X + half, low = GAUGE_MIDDLE - tall / 2, high = GAUGE_MIDDLE + tall / 2;
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(GAUGE));
        PoseStack.Pose last = pose.last();
        // u from left to right, v from the top down
        float[][] corners = {{left, low, 0, 1}, {right, low, 1, 1}, {right, high, 1, 0}, {left, high, 0, 0}};
        for (float[] c : corners)
            buffer.addVertex(last, c[0], c[1], GAUGE_Z).setColor(255, 255, 255, 255).setUv(c[2], c[3]).setOverlay(overlay).setLight(light).setNormal(last, 0, 0, 1);
    }

    /**
     * One thing on a shelf, as Bakeries draws it (OvenRender.renderModel: a block item as its block, anything else lying
     * flat) but for the items with a solid model, which stand; scaled by {@code size} about the point where it rests.
     */
    private static void shelfItem(ItemStack stack, Level level, PoseStack pose, MultiBufferSource buffers, int light, int overlay, int seed, float size) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel solid = mc.getItemRenderer().getModel(stack, level, null, seed);
        pose.translate(0F, -0.25F, 0F);
        pose.scale(size, size, size);
        pose.translate(0F, 0.25F, 0F);
        if (BakeriesMod.utilsMeasurer instanceof ClientUtilsMeasurer measurer && measurer.isItem3D(stack)) {
            BlockState state = ((BlockItem) stack.getItem()).getBlock().defaultBlockState();
            BakedModel model = mc.getBlockRenderer().getBlockModel(state);
            mc.getItemRenderer().render(stack, ItemDisplayContext.FIXED, false, pose, buffers, light, overlay, model);
            // 2026-12-03 (author: a baked cake base in its mould showed an empty mould): Bakeries' moulds with a baked cake
            // in them are the mould's block, the cake drawn into it only when placed (its MouldCakeRenderer, a pixel up).
            // The same here, inside the transform the item renderer used.
            if (stack.getItem() instanceof com.renyigesai.bakeries.common.items.MouldCakeBlockItem mould && mould.mouldContent.get() instanceof BlockItem cake) {
                pose.pushPose();
                model.applyTransform(ItemDisplayContext.FIXED, pose, false);
                pose.translate(-0.5F, -0.5F + 1F / 16F, -0.5F);
                mc.getBlockRenderer().renderSingleBlock(cake.getBlock().defaultBlockState(), pose, buffers, light, overlay);
                pose.popPose();
            }
        } else if (solid.isGui3d()) {
            // 2026-12-03 (author: the cake lay on its side in the oven; then: batter and baked cake should be one size):
            // Bakeries' moulds with batter or dough in them are plain items with a model built like a block, and
            // Bakeries lays every item that is not a block flat. They are drawn exactly as the baked ones, which are
            // blocks, are above: standing, with the model's own "fixed" transform (both share one parent model).
            mc.getItemRenderer().render(stack, ItemDisplayContext.FIXED, false, pose, buffers, light, overlay, solid);
        } else {
            pose.pushPose();
            pose.translate(0F, -0.25F, 0F);
            pose.mulPose(Axis.XP.rotationDegrees(-90F));
            mc.getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, light, overlay, pose, buffers, level, seed);
            pose.popPose();
        }
    }

    /** The same light, darker: how Kaleidoscope Cookery's pot shows burnt food. */
    private static int dim(int light, float brightness) {
        if (brightness >= 1F) return light;
        return LightTexture.pack(Math.round(LightTexture.block(light) * brightness), Math.round(LightTexture.sky(light) * brightness));
    }

    // ---------------------------------------------------------------- blender
    /**
     * The bowl is at the front of the machine: 6 pixels square inside (2026-12-04, was 4: {@link BlenderBowl}), its floor
     * 3 pixels up, its middle a quarter block in front of the block's middle. What is in it lies in a little heap and goes round while the machine runs; what was made lies
     * on top. The container stands on the ground to the right of the bowl; the empty containers the ingredients left
     * behind stand to its left.
     */
    public static void blenderBowl(BlenderBlockEntity blender, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = blender.getLevel();
        if (level == null) return;
        ItemStackHandler items = blender.getInventory();
        ItemRenderer renderer = Minecraft.getInstance().getItemRenderer();
        int seed = (int) blender.getBlockPos().asLong();
        float spin = blender.getBlockState().getValue(BlenderBlock.POWERED) ? blender.getRprogress(partialTick) * 360F : 0F;
        int heap = 0;
        for (int slot = 0; slot <= 10; slot++) {
            if (slot == 9) continue;
            ItemStack stack = items.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            float size = slot == 10 ? 0.3F : 0.26F;
            pose.pushPose();
            pose.translate(0F, 0.2F + heap * 0.014F, 0.25F);
            pose.mulPose(Axis.YP.rotationDegrees(heap * 47F - spin));
            pose.translate(0.03F, 0F, 0F);
            pose.mulPose(Axis.XP.rotationDegrees(90F));
            pose.scale(size, size, size);
            renderer.renderStatic(stack, ItemDisplayContext.FIXED, light, overlay, pose, buffers, level, seed + heap);
            pose.popPose();
            heap++;
        }
        java.util.List<ItemStack> spare = com.bakeriesopenkitchen.BlenderOpenKitchen.spare(blender);
        for (int i = 0; i < spare.size(); i++) {
            pose.pushPose();
            pose.translate(-0.375F, 0.125F, 0.36F - i * 0.14F);
            pose.scale(0.25F, 0.25F, 0.25F);
            renderer.renderStatic(spare.get(i), ItemDisplayContext.FIXED, light, overlay, pose, buffers, level, seed + 32 + i);
            pose.popPose();
        }
        ItemStack container = items.getStackInSlot(9);
        if (container.isEmpty()) return;
        pose.pushPose();
        pose.translate(0.375F, 0.125F, 0.25F);
        pose.scale(0.25F, 0.25F, 0.25F);
        renderer.renderStatic(container, ItemDisplayContext.FIXED, light, overlay, pose, buffers, level, seed + 16);
        pose.popPose();
    }

    // ---------------------------------------------------------------- dough crafting table
    /**
     * The board on the table: the pieces one dough gives, laid out in rows (4 bagel doughs are four pieces); with the
     * dough left whole, the dough. The table's model has the board on top, 12 by 9 pixels clear of the rolling pin, one
     * pixel above the block; the model is turned with FACING as its blockstate turns it.
     */
    static final class BoardRenderer implements BlockEntityRenderer<DoughCraftingTableBlockEntity> {
        static final float LEFT = 1 / 16F, FRONT = 2 / 16F, WIDTH = 12 / 16F, DEPTH = 9 / 16F, TOP = 17 / 16F;

        BoardRenderer(BlockEntityRendererProvider.Context context) {}

        @Override
        public void render(DoughCraftingTableBlockEntity table, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            Level level = table.getLevel();
            if (level == null) return;
            DoughTableOpenKitchen.Board board = DoughTableOpenKitchen.board(table);
            ItemStack shown = board.openKitchen$pieces();
            if (shown.isEmpty()) {
                if (board.openKitchen$dough().isEmpty()) return;
                shown = DoughTableOpenKitchen.pieces(level, board);
                if (shown.isEmpty()) shown = board.openKitchen$dough().copyWithCount(1);
            }
            int count = Math.min(shown.getCount(), 12);
            int columns = count <= 1 ? 1 : count <= 4 ? 2 : count <= 9 ? 3 : 4, rows = (count + columns - 1) / columns;
            float size = Math.min(Math.min(WIDTH / columns, DEPTH / rows) * 0.95F, 0.45F);
            int above = LevelRenderer.getLightColor(level, table.getBlockPos().above());
            int seed = (int) table.getBlockPos().asLong();
            ItemRenderer renderer = Minecraft.getInstance().getItemRenderer();
            pose.pushPose();
            pose.translate(0.5F, 0F, 0.5F);
            pose.mulPose(Axis.YP.rotationDegrees(-table.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot()));
            pose.translate(-0.5F, 0F, -0.5F);
            for (int i = 0; i < count; i++) {
                int column = i % columns, row = i / columns;
                pose.pushPose();
                pose.translate(LEFT + WIDTH / 2 + (column - (columns - 1) / 2F) * (WIDTH / columns),
                        TOP + size / 32F + 0.002F, FRONT + DEPTH / 2 + (row - (rows - 1) / 2F) * (DEPTH / rows));
                pose.mulPose(Axis.XP.rotationDegrees(90F));
                pose.scale(size, size, size);
                renderer.renderStatic(shown, ItemDisplayContext.FIXED, above, overlay, pose, buffers, level, seed + i);
                pose.popPose();
            }
            pose.popPose();
        }

        @Override
        public AABB getRenderBoundingBox(DoughCraftingTableBlockEntity table) {
            BlockPos pos = table.getBlockPos();
            return new AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 1.5, pos.getZ() + 1);
        }
    }

    // ---------------------------------------------------------------- cupboard
    /**
     * What lay on the cupboard's old hidden top in a world that had it (WorktopOpenKitchen: given back by the next right click
     * there), in rows of three from the back left, so that it is seen. Bakeries has no renderer for the cupboard. What
     * stands on the top now are blocks of their own (CakeRenderers).
     */
    static final class TopRenderer implements BlockEntityRenderer<CupboardBlockEntity> {
        TopRenderer(BlockEntityRendererProvider.Context context) {}

        @Override
        public void render(CupboardBlockEntity cupboard, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            Level level = cupboard.getLevel();
            if (level == null) return;
            java.util.List<ItemStack> top = com.bakeriesopenkitchen.WorktopOpenKitchen.top(cupboard);
            if (top.isEmpty()) return;
            int above = LevelRenderer.getLightColor(level, cupboard.getBlockPos().above());
            int seed = (int) cupboard.getBlockPos().asLong();
            int columns = top.size() <= 1 ? 1 : top.size() <= 4 ? 2 : 3, rows = (top.size() + columns - 1) / columns;
            float cell = 0.84F / Math.max(columns, rows);
            pose.pushPose();
            pose.translate(0.5F, 1F, 0.5F);
            pose.mulPose(Axis.YP.rotationDegrees(-cupboard.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot()));
            for (int i = 0; i < top.size(); i++) {
                int column = i % columns, row = i / columns;
                pose.pushPose();
                // shelfItem rests a thing a quarter (of its own scale) below the point it is given.
                pose.translate((column - (columns - 1) / 2F) * cell, cell * 0.25F, (row - (rows - 1) / 2F) * cell);
                pose.scale(cell, cell, cell);
                shelfItem(top.get(i), level, pose, buffers, above, overlay, seed + i, 1F);
                pose.popPose();
            }
            pose.popPose();
        }

        @Override
        public AABB getRenderBoundingBox(CupboardBlockEntity cupboard) {
            BlockPos pos = cupboard.getBlockPos();
            return new AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 2, pos.getZ() + 1);
        }
    }

    // ---------------------------------------------------------------- the scroll wheel and the one number
    private static BlockHitResult lookingAt(Minecraft mc) {
        if (mc.screen != null || mc.player == null || mc.level == null || mc.player.isSpectator()) return null;
        return mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    static void scroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        BlockHitResult hit = lookingAt(mc);
        double by = event.getScrollDeltaY();
        if (hit == null || by == 0) return;
        BlockPos pos = hit.getBlockPos();
        BlockEntity be = mc.level.getBlockEntity(pos);
        if (be instanceof OvenBlockEntity oven && OvenOpenKitchen.onControls(oven.getBlockState(), pos, hit)) {
            // Bakeries' own packet from its screen's buttons; the recipes' temperatures are multiples of 5.
            PacketDistributor.sendToServer(new OvenButtonMessage(by > 0 ? OvenButtonMessage.ADD : OvenButtonMessage.SUB, pos, mc.player.isShiftKeyDown() ? 1 : 5));
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT, 2.0F));
            event.setCanceled(true);
        } else if (be instanceof FermentationBoxBlockEntity box && FermentationOpenKitchen.onControls(box.getBlockState(), pos, hit)) {
            // Bakeries' own packet from its screen's buttons (which step by 10 and by 1 too).
            PacketDistributor.sendToServer(new FermentationBoxMessage(by > 0 ? FermentationBoxMessage.ADD : FermentationBoxMessage.SUB, pos, mc.player.isShiftKeyDown() ? 1 : 10));
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT, 2.0F));
            event.setCanceled(true);
        } else if (be instanceof DoughCraftingTableBlockEntity table && hit.getDirection() == Direction.UP && !DoughTableOpenKitchen.board(table).openKitchen$dough().isEmpty()) {
            PacketDistributor.sendToServer(new DoughTableOpenKitchen.Cycle(pos, by > 0 ? 1 : -1));
            event.setCanceled(true);
        }
    }

    /**
     * Under the crosshair while knobs are looked at: the oven's temperature; on the fermentation box's strip of knobs,
     * which has the gauge (2026-12-04, author), three lines: today's temperature, the time set and today's suggested time
     * ({@link #dayOf}). The scroll wheel there still sets the time, a click still opens or shuts the door.
     */
    static void readout(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        BlockHitResult hit = lookingAt(mc);
        if (hit == null || mc.options.hideGui) return;
        BlockPos pos = hit.getBlockPos();
        BlockEntity be = mc.level.getBlockEntity(pos);
        java.util.List<Component> lines;
        if (be instanceof OvenBlockEntity oven && OvenOpenKitchen.onControls(oven.getBlockState(), pos, hit)) {
            lines = java.util.List.of(Component.literal(oven.getTemperature() + "°C"));
        } else if (be instanceof FermentationBoxBlockEntity box && FermentationOpenKitchen.onControls(box.getBlockState(), pos, hit)) {
            lines = dayOf(box);
        } else return;
        // Under the crosshair (2026-12-06, author; it was to its right): the lines start at one left edge, the widest
        // of them centred, so the crosshair is over the middle of the block of text.
        GuiGraphics graphics = event.getGuiGraphics();
        int width = 0;
        for (Component line : lines) width = Math.max(width, mc.font.width(line));
        int left = (graphics.guiWidth() - width) / 2, top = graphics.guiHeight() / 2 + READOUT_BELOW;
        // Outlined in black as the text of a glowing sign is, no shadow (2026-12-06, author, of six ways shown: with only
        // a shadow the lines were lost on the scene behind). The font's own outline: a pixel round letters and digits,
        // half a pixel round Chinese, which is drawn at half size. Each line's own colour (its style) is kept.
        org.joml.Matrix4f matrix = graphics.pose().last().pose();
        for (int i = 0; i < lines.size(); i++)
            mc.font.drawInBatch8xOutline(lines.get(i).getVisualOrderText(), left, top + i * READOUT_LINE, 0xFFFFFF, 0x000000, matrix, graphics.bufferSource(), 0xF000F0);
        graphics.flush();
    }

    /** A line's 9 pixels, a pixel of outline over and under it. */
    static final int READOUT_LINE = 11;

    /** From the crosshair's middle down to the first line: clear of the crosshair and of the attack bar under it (9 to 13 down). */
    static final int READOUT_BELOW = 16;

    /**
     * The fermentation box's day, as Bakeries' screen showed it when its gauge was pointed at (today's temperature in
     * blue; the time set; the suggested time, grey there and white here since 2026-12-06, author): the time set is gold when it gives perfect dough today, and the suggested
     * time is the range that does ({@link FermentationOpenKitchen#WINDOW} each way of the day's perfect time, within what can
     * be set). Bakeries' screen suggested 200 each way, wider than what it counted as perfect.
     */
    static java.util.List<Component> dayOf(FermentationBoxBlockEntity box) {
        java.util.List<Component> lines = new java.util.ArrayList<>();
        lines.add(Component.translatable("bakeries_open_kitchen.fermentation.temperature", box.getTemperature()).withColor(0x5555FF));
        lines.add(Component.translatable("bakeries_open_kitchen.fermentation.time", seconds(Math.max(box.getFermentationMaxTime(), FermentationOpenKitchen.MIN_TIME)))
                .withColor(FermentationOpenKitchen.inWindow(box) ? 0xFFAA00 : 0xFFFFFF));
        int perfect = box.getPerfectTime();
        int from = Math.max(perfect - FermentationOpenKitchen.WINDOW, FermentationOpenKitchen.MIN_TIME), to = Math.min(perfect + FermentationOpenKitchen.WINDOW, FermentationOpenKitchen.MAX_TIME);
        lines.add(from <= to
                ? Component.translatable("bakeries_open_kitchen.fermentation.suggested", seconds(from), seconds(to)).withColor(0xFFFFFF)
                : Component.translatable("bakeries_open_kitchen.fermentation.no_suggestion").withColor(0xFFFFFF));
        return lines;
    }

    /** Ticks as seconds: 600 is 30s, 610 is 30.5s, 611 is 30.55s. */
    static String seconds(int ticks) {
        String number = ticks % 20 == 0 ? String.valueOf(ticks / 20) : ticks % 2 == 0 ? String.format(java.util.Locale.ROOT, "%.1f", ticks / 20F) : String.format(java.util.Locale.ROOT, "%.2f", ticks / 20F);
        return number + "s";
    }
}
