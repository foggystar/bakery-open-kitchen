package com.bakeriesopenkitchen.compat;

import com.bakeriesopenkitchen.BlenderOpenKitchen;
import com.bakeriesopenkitchen.DoughTableOpenKitchen;
import com.bakeriesopenkitchen.FermentationOpenKitchen;
import com.bakeriesopenkitchen.OpenKitchenMod;
import com.bakeriesopenkitchen.OvenOpenKitchen;
import com.renyigesai.bakeries.common.blocks.blander.BlenderBlockEntity;
import com.renyigesai.bakeries.common.blocks.dough_crafting_table.DoughCraftingTableBlockEntity;
import com.renyigesai.bakeries.common.blocks.fermentation_box.FermentationBoxBlockEntity;
import com.renyigesai.bakeries.common.blocks.oven.OvenBlockEntity;
import com.simibubi.create.api.packager.unpacking.UnpackingHandler;
import com.simibubi.create.api.registry.CreateRegistries;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmInteractionPoint;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmInteractionPointType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 烘焙坊：明厨 with Create installed (2026-12-03, author: automation as Create: Central Kitchen does it for Farmer's
 * Delight's cooking pot; an optional part of this mod). This class and nothing else here names Create's classes;
 * OpenKitchenMod loads it only when Create is there.
 * <ul>
 *   <li>In, by package only ({@link OpenKitchenMod#packagesOnly}): a packager facing one of the four machines unpacks a
 *   package into it through Create's {@link UnpackingHandler}. A package is taken whole or not at all: the oven and the
 *   fermentation box take things they work on when all of them fit; the blender takes exactly one recipe's ingredients
 *   into an empty bowl; the dough table takes one kind of dough.</li>
 *   <li>Out, by arm and funnel: the machines' item handlers give what is finished and take nothing. A mechanical arm can
 *   be pointed at the machines ({@link MachineArmType}; Create's arm only knows the blocks a type speaks for).</li>
 * </ul>
 * The doors do not matter to any of this; a machine still only works while its door is shut.
 */
public final class CreateCompat {
    private static final DeferredRegister<ArmInteractionPointType> ARM_TYPES = DeferredRegister.create(CreateRegistries.ARM_INTERACTION_POINT_TYPE, OpenKitchenMod.MOD_ID);
    public static final DeferredHolder<ArmInteractionPointType, ArmInteractionPointType> MACHINE = ARM_TYPES.register("machine", MachineArmType::new);

    public static final UnpackingHandler OVEN = (level, pos, state, side, items, order, simulate) ->
            level.getBlockEntity(pos) instanceof OvenBlockEntity oven && OvenOpenKitchen.unpack(oven, items, simulate);
    public static final UnpackingHandler FERMENTATION_BOX = (level, pos, state, side, items, order, simulate) ->
            level.getBlockEntity(pos) instanceof FermentationBoxBlockEntity box && FermentationOpenKitchen.unpack(box, items, simulate);
    public static final UnpackingHandler BLENDER = (level, pos, state, side, items, order, simulate) ->
            level.getBlockEntity(pos) instanceof BlenderBlockEntity blender && BlenderOpenKitchen.unpack(blender, items, simulate);
    public static final UnpackingHandler DOUGH_TABLE = (level, pos, state, side, items, order, simulate) ->
            level.getBlockEntity(pos) instanceof DoughCraftingTableBlockEntity table && DoughTableOpenKitchen.unpack(table, items, simulate);

    private CreateCompat() {}

    public static void init(IEventBus modBus) {
        OpenKitchenMod.alias(ARM_TYPES, "machine");
        ARM_TYPES.register(modBus);
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            register("oven", OVEN);
            register("fermentation_box", FERMENTATION_BOX);
            register("blender", BLENDER);
            register("dough_crafting_table", DOUGH_TABLE);
        }));
    }

    private static void register(String block, UnpackingHandler handler) {
        Block found = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("bakeries", block));
        if (found == Blocks.AIR) OpenKitchenMod.LOG.warn("Bakeries has no block {}: packages will not be unpacked into it", block);
        else UnpackingHandler.REGISTRY.register(found, handler);
    }

    static boolean machine(BlockEntity be) {
        return be instanceof OvenBlockEntity || be instanceof FermentationBoxBlockEntity || be instanceof BlenderBlockEntity || be instanceof DoughCraftingTableBlockEntity;
    }

    /** Create's own point does the rest: it goes through the block's item handler, which gives and does not take. */
    public static final class MachineArmType extends ArmInteractionPointType {
        @Override public boolean canCreatePoint(Level level, BlockPos pos, BlockState state) { return machine(level.getBlockEntity(pos)); }
        @Override public ArmInteractionPoint createPoint(Level level, BlockPos pos, BlockState state) { return new ArmInteractionPoint(this, level, pos, state); }
    }
}
