package com.bakeriesopenkitchen.client;

import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.resources.ResourceLocation;

/**
 * The blender's bowl, wider (2026-12-04, author: 4 by 4 inside was too small to see what is in it; now 6 by 6). Bakeries
 * builds the machine in code (BlenderModel); BlenderModelMixin passes each of its boxes through {@link #box}, which swaps
 * the bowl's five (floor, two sides, back, front) for wider ones, and makes the texture 128 high. The texture is ours:
 * Bakeries' on top, the wider boxes' faces below, made by bakeries_open_kitchen/generate_blender_texture.py from the old ones
 * (its PARTS go with these). The bowl's middle stays where it was; its outside is now 8 wide, as wide as the base.
 * <p>
 * Model units: Y down, the machine's front towards -Z; the bowl's middle is at x 0, z -4.
 */
public final class BlenderBowl {
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("bakeries_open_kitchen", "textures/entity/blender.png");
    public static final int TEXTURE_HEIGHT = 128;

    /** Bakeries' box (x, y, z, w, h, d) → ours (u, v, x, y, z, w, h, d). */
    private static final float[][][] PARTS = {
            {{-2, -2, -6, 4, 1, 4}, {0, 64, -3, -2, -7, 6, 1, 6}},   // floor
            {{2, -7, -6, 1, 5, 4}, {24, 64, 3, -7, -7, 1, 5, 6}},    // right side
            {{-3, -7, -6, 1, 5, 4}, {38, 64, -4, -7, -7, 1, 5, 6}},  // left side
            {{-3, -7, -2, 6, 5, 1}, {0, 75, -4, -7, -1, 8, 5, 1}},   // back
            {{-3, -7, -7, 6, 5, 1}, {18, 75, -4, -7, -8, 8, 5, 1}},  // front
    };

    private BlenderBowl() {}

    public static CubeListBuilder box(CubeListBuilder cubes, float x, float y, float z, float w, float h, float d, CubeDeformation grow) {
        for (float[][] part : PARTS) {
            float[] old = part[0];
            if (old[0] == x && old[1] == y && old[2] == z && old[3] == w && old[4] == h && old[5] == d) {
                float[] wide = part[1];
                return cubes.texOffs((int) wide[0], (int) wide[1]).addBox(wide[2], wide[3], wide[4], wide[5], wide[6], wide[7], grow);
            }
        }
        return cubes.addBox(x, y, z, w, h, d, grow);
    }
}
