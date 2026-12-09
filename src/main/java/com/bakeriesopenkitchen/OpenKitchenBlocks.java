package com.bakeriesopenkitchen;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * The two blocks of this mod, both on a cupboard's top and both without an item of their own (2026-12-03, author: cake
 * slices lie on the cupboard as blocks; moulds are filled there). They are made by right-clicking (WorktopOpenKitchen) and
 * drop what they hold when broken, so they have no loot table.
 */
public final class OpenKitchenBlocks {
    static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(OpenKitchenMod.MOD_ID);
    static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, OpenKitchenMod.MOD_ID);

    public static final DeferredBlock<CakeLayers.LayersBlock> CAKE_LAYERS = BLOCKS.register("cake_layers", () -> new CakeLayers.LayersBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(0.5F).sound(SoundType.WOOL).noOcclusion().noLootTable().pushReaction(PushReaction.DESTROY)));
    public static final DeferredBlock<FillingMould.MouldBlock> FILLING_MOULD = BLOCKS.register("filling_mould", () -> new FillingMould.MouldBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(0.5F).sound(SoundType.METAL).noOcclusion().noLootTable().pushReaction(PushReaction.DESTROY)));

    public static final Supplier<BlockEntityType<CakeLayers.Layers>> CAKE_LAYERS_ENTITY = BLOCK_ENTITIES.register("cake_layers",
            () -> BlockEntityType.Builder.of(CakeLayers.Layers::new, CAKE_LAYERS.get()).build(null));
    public static final Supplier<BlockEntityType<FillingMould.Contents>> FILLING_MOULD_ENTITY = BLOCK_ENTITIES.register("filling_mould",
            () -> BlockEntityType.Builder.of(FillingMould.Contents::new, FILLING_MOULD.get()).build(null));

    private OpenKitchenBlocks() {}

    static void register(IEventBus modBus) {
        OpenKitchenMod.alias(BLOCKS, "cake_layers", "filling_mould");
        OpenKitchenMod.alias(BLOCK_ENTITIES, "cake_layers", "filling_mould");
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
    }
}
