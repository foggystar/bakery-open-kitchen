package com.bakeriesopenkitchen;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A cake put together on a cupboard's top, layer on layer (2026-12-03, author: cake slices are blocks there and only
 * there, half as high as a cake base, two to a block; what is spread on them is drawn as a layer, what is laid on them
 * as the thing itself; when everything a cake needs is there it becomes that cake). Bakeries makes these cakes at a
 * crafting table; the steps here use the same things in the same numbers:
 * <ul>
 *   <li>cream cake: slice, cream, slice, cream, sweet berries;</li>
 *   <li>tiramisu: soaked slice, cheese cream, soaked slice, cheese cream, cocoa powder;</li>
 *   <li>taro cake: slice, mashed taro (two taro cakes, as Bakeries' recipe gives).</li>
 * </ul>
 * Slices alone stack two of a kind: that is how a cake base cut on the cupboard lies, and how two slices are soaked with
 * one pot of coffee (a full moka pot right-clicked on plain slices with nothing spread on them; the pot is emptied). To
 * spread something between two slices the top one is lifted off first (an empty hand takes the top layer back).
 * <p>
 * Things are put on one at a click, as many as fit when sneaking. Placing the first slice and the steps on Bakeries'
 * own blocks (a cake base cut with the knife, a red velvet cake base given its cheese cream) are in WorktopOpenKitchen.
 */
public final class CakeLayers {
    public static final int MAX = 5;
    public static final String CUT = "bakeries:cut_cake_base", SOAKED = "bakeries:soak_coffee_cut_cake_base", FULL_POT = "bakeries:moka_pot_fill";
    static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    /** A cake made here: Bakeries' block it becomes, how many lie in its pile (0: not a pile), and the layers in order. */
    public record Recipe(String result, int pile, List<Ingredient> steps) {}

    /**
     * How a layer is drawn (client) and how high it is, in pixels. Slices and creams are drawn the way Bakeries draws its
     * custom cake (2026-12-04, author: its textures look better): the cake base part's texture, and the cream parts'
     * own models (a shell over the slice under it, with drips at its lower edge; cheese cream has piped dots on top when
     * nothing lies on it), which take a hair of height. Taro, cocoa and berries finish a cake as they go on, so they
     * are hardly ever seen here.
     */
    public enum Look {
        SLICE("bakeries:block/cake_part/cake_base", null, 0xFFFFFF, 4F),
        SOAKED("bakeries:block/cake_part/cake_base", null, 0xB58A62, 4F),
        CREAM("bakeries:block/cake_part/cream", "bakeries:cake_part/cream", 0xFFFFFF, 0.05F),
        CHEESE("bakeries:block/cake_part/cream", "bakeries:cake_part/cheese_cream", 0xFFFFFF, 0.05F),
        TARO("bakeries:block/cake_part/mashed_taro", null, 0xFFFFFF, 1F),
        DUST("bakeries:block/cake_part/cocoa_cream", null, 0xFFFFFF, 0.5F),
        THING(null, null, 0xFFFFFF, 1F);

        public final String sprite;
        /** Bakeries' cake part model (a standalone model it loads from models/cake_part), drawn instead of a box. */
        public final String model;
        public final int tint;
        public final float height;

        Look(String sprite, String model, int tint, float height) {
            this.sprite = sprite;
            this.model = model;
            this.tint = tint;
            this.height = height;
        }
    }

    private CakeLayers() {}

    static Item item(String id) { return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); }

    static boolean is(ItemStack stack, String id) { return !stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(id); }

    static Ingredient cream() { return Ingredient.of(ItemTags.create(ResourceLocation.parse("forge:cream"))); }

    /** Made anew each time: a tag's members are only known once the server has loaded its data. */
    public static List<Recipe> recipes() {
        Ingredient cut = Ingredient.of(item(CUT)), soaked = Ingredient.of(item(SOAKED)), cheese = Ingredient.of(item("bakeries:cheese_cream"));
        return List.of(
                new Recipe("bakeries:cream_cake", 0, List.of(cut, cream(), cut, cream(), Ingredient.of(Items.SWEET_BERRIES))),
                new Recipe("bakeries:tiramisu", 0, List.of(soaked, cheese, soaked, cheese, Ingredient.of(item("bakeries:cocoa_powder")))),
                new Recipe("bakeries:taro_cake", 2, List.of(cut, Ingredient.of(item("bakeries:mashed_taro")))));
    }

    public static boolean isSlice(ItemStack stack) { return is(stack, CUT) || is(stack, SOAKED); }

    public static Look look(ItemStack stack) {
        if (is(stack, CUT)) return Look.SLICE;
        if (is(stack, SOAKED)) return Look.SOAKED;
        if (is(stack, "bakeries:cheese_cream")) return Look.CHEESE;
        if (is(stack, "bakeries:mashed_taro")) return Look.TARO;
        if (is(stack, "bakeries:cocoa_powder")) return Look.DUST;
        if (cream().test(stack)) return Look.CREAM;
        return Look.THING;
    }

    static boolean prefix(Recipe recipe, List<ItemStack> layers) {
        if (layers.size() >= recipe.steps().size()) return false;
        for (int i = 0; i < layers.size(); i++) if (!recipe.steps().get(i).test(layers.get(i))) return false;
        return true;
    }

    static Optional<Recipe> done(List<ItemStack> layers) {
        for (Recipe recipe : recipes()) {
            if (layers.size() != recipe.steps().size()) continue;
            boolean all = true;
            for (int i = 0; i < layers.size() && all; i++) all = recipe.steps().get(i).test(layers.get(i));
            if (all) return Optional.of(recipe);
        }
        return Optional.empty();
    }

    /** Whether this can go on top: the next step of a cake these layers began, or a second slice of the same kind. */
    public static boolean fits(List<ItemStack> layers, ItemStack held) {
        if (held.isEmpty() || layers.size() >= MAX) return false;
        for (Recipe recipe : recipes()) if (prefix(recipe, layers) && recipe.steps().get(layers.size()).test(held)) return true;
        return isSlice(held) && layers.size() < 2 && layers.stream().allMatch(layer -> ItemStack.isSameItem(layer, held));
    }

    /** A full moka pot on plain slices with nothing spread on them. */
    public static boolean soaks(List<ItemStack> layers, ItemStack held) {
        return is(held, FULL_POT) && !layers.isEmpty() && layers.stream().allMatch(layer -> is(layer, CUT));
    }

    public static boolean wants(List<ItemStack> layers, ItemStack held) { return fits(layers, held) || soaks(layers, held); }

    /** The first slice on a cupboard's top ({@code at} is the place above the cupboard). */
    static InteractionResult start(Level level, BlockPos at, Player player, ItemStack held) {
        level.setBlock(at, OpenKitchenBlocks.CAKE_LAYERS.get().defaultBlockState().setValue(FACING, player.getDirection()), 3);
        return level.getBlockEntity(at) instanceof Layers layers ? use(layers, player, held) : InteractionResult.PASS;
    }

    /** A whole cake base on a cupboard, cut with a knife: two slices where it stood. */
    static InteractionResult cut(Level level, BlockPos pos, BlockState cake, Player player, ItemStack knife) {
        Layers layers = twoSlices(level, pos, cake, Block.UPDATE_ALL);
        if (layers == null) return InteractionResult.PASS;
        knife.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        level.playSound(null, pos, SoundEvents.WOOL_BREAK, SoundSource.BLOCKS, 0.8F, 1.0F);
        layers.changed();
        return InteractionResult.SUCCESS;
    }

    /**
     * The same on the client, at the click (2026-12-04, author: the cake vanished for a few frames as it was cut). The
     * server's new block comes first and the slices in it a moment later; the client rebuilt the place in between and drew
     * an empty stack. Done here first, inside the client's prediction of the click (its own block changes stand until the
     * server answers, then the server's are taken), the slices are there from the first frame without the cake.
     */
    public static void showCut(Level level, BlockPos pos, BlockState cake) {
        twoSlices(level, pos, cake, Block.UPDATE_ALL_IMMEDIATE);
    }

    private static Layers twoSlices(Level level, BlockPos pos, BlockState cake, int flags) {
        level.setBlock(pos, OpenKitchenBlocks.CAKE_LAYERS.get().defaultBlockState().setValue(FACING, WorktopOpenKitchen.facing(cake)), flags);
        if (!(level.getBlockEntity(pos) instanceof Layers layers)) return null;
        layers.layers.add(new ItemStack(item(CUT)));
        layers.layers.add(new ItemStack(item(CUT)));
        return layers;
    }

    static InteractionResult use(Layers be, Player player, ItemStack held) {
        Level level = be.getLevel();
        if (level == null) return InteractionResult.PASS;
        List<ItemStack> layers = be.layers;
        BlockPos pos = be.getBlockPos();
        boolean sneaking = player.isSecondaryUseActive();
        if (soaks(layers, held)) {
            for (int i = 0; i < layers.size(); i++) layers.set(i, new ItemStack(item(SOAKED)));
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemUtils.createFilledResult(held, player, held.getCraftingRemainingItem()));
            level.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.8F, 1.0F);
            be.changed();
            return InteractionResult.SUCCESS;
        }
        if (fits(layers, held)) {
            do {
                layers.add(held.copyWithCount(1));
                if (!player.getAbilities().instabuild) held.shrink(1);
            } while (sneaking && fits(layers, held) && done(layers).isEmpty());
            Optional<Recipe> cake = done(layers);
            if (cake.isPresent()) {
                finish(be, cake.get());
            } else {
                level.playSound(null, pos, isSlice(layers.getLast()) ? SoundEvents.WOOL_PLACE : SoundEvents.HONEY_BLOCK_PLACE, SoundSource.BLOCKS, 0.8F, 1.0F);
                be.changed();
            }
            return InteractionResult.SUCCESS;
        }
        if (!held.isEmpty() || layers.isEmpty()) return InteractionResult.PASS;
        // An empty hand takes the top layer back (sneaking: all of them); with nothing left the stack is gone.
        do ItemHandlerHelper.giveItemToPlayer(player, layers.removeLast()); while (sneaking && !layers.isEmpty());
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.8F, 1.0F);
        if (layers.isEmpty()) level.removeBlock(pos, false);
        else be.changed();
        return InteractionResult.SUCCESS;
    }

    /** Everything is there: Bakeries' cake stands in its place, facing the same way. */
    static void finish(Layers be, Recipe recipe) {
        Level level = be.getLevel();
        BlockPos pos = be.getBlockPos();
        BlockState state = WorktopOpenKitchen.withFacing(BuiltInRegistries.BLOCK.get(ResourceLocation.parse(recipe.result())).defaultBlockState(), be.getBlockState().getValue(FACING));
        if (recipe.pile() > 0) state = withPile(state, recipe.pile());
        be.layers.clear();
        level.setBlock(pos, state, 3);
        level.playSound(null, pos, SoundEvents.UI_STONECUTTER_TAKE_RESULT, SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    @SuppressWarnings("unchecked")
    static BlockState withPile(BlockState state, int pile) {
        for (Property<?> property : state.getProperties())
            if (property instanceof IntegerProperty integer && property.getName().equals("pile") && integer.getPossibleValues().contains(pile))
                return state.setValue(integer, pile);
        return state;
    }

    public static float height(List<ItemStack> layers) {
        float height = 0F;
        for (ItemStack layer : layers) height += look(layer).height;
        return height;
    }

    /** The block: drawn by its renderer, as high as its layers, kept only on a cupboard. */
    public static final class LayersBlock extends BaseEntityBlock {
        public static final MapCodec<LayersBlock> CODEC = simpleCodec(LayersBlock::new);

        public LayersBlock(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Layers(pos, state); }
        @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.ENTITYBLOCK_ANIMATED; }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            float height = level.getBlockEntity(pos) instanceof Layers layers ? height(layers.layers) : 4F;
            return Block.box(3, 0, 3, 13, Math.clamp(height, 1F, 16F), 13);
        }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) { return WorktopOpenKitchen.onCupboard(level, pos); }

        @Override
        protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
            return direction == Direction.DOWN && !state.canSurvive(level, pos) ? Blocks.AIR.defaultBlockState() : super.updateShape(state, direction, neighbour, level, pos, neighbourPos);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
            if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof Layers layers) {
                for (ItemStack layer : layers.layers) Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.2, pos.getZ() + 0.5, layer);
                layers.layers.clear();
            }
            super.onRemove(state, level, pos, newState, moved);
        }
    }

    /** The layers, bottom first; saved and sent to the clients. */
    public static final class Layers extends BlockEntity {
        public final List<ItemStack> layers = new ArrayList<>();

        public Layers(BlockPos pos, BlockState state) { super(OpenKitchenBlocks.CAKE_LAYERS_ENTITY.get(), pos, state); }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            ListTag list = new ListTag();
            for (ItemStack layer : layers) if (!layer.isEmpty()) list.add(layer.save(registries));
            tag.put("Layers", list);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            layers.clear();
            ListTag list = tag.getList("Layers", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) ItemStack.parse(registries, list.getCompound(i)).ifPresent(layers::add);
        }

        @Override
        public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
            CompoundTag tag = new CompoundTag();
            saveAdditional(tag, registries);
            return tag;
        }

        @Override
        public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

        void changed() {
            setChanged();
            if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }
}
