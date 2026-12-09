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
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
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
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * One of Bakeries' empty moulds on a cupboard's top, being filled (2026-12-03, author: moulds are filled on the cupboard
 * only; what is poured in shows as its surface, what is laid in as itself; an empty hand turns it out once it is full).
 * Bakeries' empty moulds are plain blocks; the first thing put into one on a cupboard turns it into this block, which
 * keeps what is in it. Bakeries does these at a crafting table, with the same things in the same numbers:
 * <ul>
 *   <li>the cake mould and a bucket of cake batter: the batter is poured, the bucket in hand is empty at once;</li>
 *   <li>the toast mould and three round bread doughs.</li>
 * </ul>
 * An empty hand on a full mould gives what Bakeries' recipe makes (a filled mould, an item) and the block is gone. On a
 * mould that is not full it takes the last dough back; an empty bucket takes poured batter back. Emptied, it is Bakeries'
 * empty mould again. Broken, it drops the mould and the doughs; poured batter is spilt.
 */
public final class FillingMould {
    static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public enum Kind implements StringRepresentable {
        CAKE("bakeries:mould_two"), TOAST("bakeries:mould");

        public final String mould;

        Kind(String mould) { this.mould = mould; }

        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    static final EnumProperty<Kind> KIND = EnumProperty.create("kind", Kind.class);

    /** What goes into a mould, how many, whether it is poured, and Bakeries' item it makes. */
    public record Rule(Kind kind, Ingredient what, int count, boolean liquid, String result) {}

    private FillingMould() {}

    public static List<Rule> rules() {
        return List.of(
                new Rule(Kind.CAKE, Ingredient.of(CakeLayers.item("bakeries:cake_paste_bucket")), 1, true, "bakeries:mould_cake_paste"),
                new Rule(Kind.TOAST, Ingredient.of(CakeLayers.item("bakeries:round_bread_dough")), 3, false, "bakeries:mould_toast_dough"));
    }

    public static Rule rule(Kind kind) {
        for (Rule rule : rules()) if (rule.kind() == kind) return rule;
        throw new IllegalStateException("No rule for the " + kind + " mould");
    }

    /** Bakeries' empty mould this block state is, if it is one. */
    static Optional<Kind> kindOf(BlockState state) {
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        for (Kind kind : Kind.values()) if (kind.mould.equals(id)) return Optional.of(kind);
        return Optional.empty();
    }

    static boolean accepts(Kind kind, List<ItemStack> contents, ItemStack held) {
        Rule rule = rule(kind);
        return !held.isEmpty() && contents.size() < rule.count() && rule.what().test(held);
    }

    /** What a hand may do here besides take things out with nothing in it. */
    static boolean wants(Contents mould, ItemStack held) {
        return accepts(mould.kind(), mould.contents, held) || (held.is(Items.BUCKET) && rule(mould.kind()).liquid() && !mould.contents.isEmpty());
    }

    /** The first thing into Bakeries' empty mould on a cupboard. */
    static InteractionResult start(Level level, BlockPos pos, BlockState mould, Kind kind, Player player, ItemStack held) {
        level.setBlock(pos, OpenKitchenBlocks.FILLING_MOULD.get().defaultBlockState().setValue(KIND, kind).setValue(FACING, WorktopOpenKitchen.facing(mould)), 3);
        return level.getBlockEntity(pos) instanceof Contents contents ? use(contents, player, held) : InteractionResult.PASS;
    }

    static InteractionResult use(Contents be, Player player, ItemStack held) {
        Level level = be.getLevel();
        if (level == null) return InteractionResult.PASS;
        Rule rule = rule(be.kind());
        List<ItemStack> contents = be.contents;
        BlockPos pos = be.getBlockPos();
        boolean sneaking = player.isSecondaryUseActive();
        if (accepts(be.kind(), contents, held)) {
            if (rule.liquid()) {
                contents.add(held.copyWithCount(1));
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemUtils.createFilledResult(held, player, held.getCraftingRemainingItem()));
                level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.8F, 1.0F);
            } else {
                int moved = sneaking ? Math.min(held.getCount(), rule.count() - contents.size()) : 1;
                for (int i = 0; i < moved; i++) contents.add(held.copyWithCount(1));
                if (!player.getAbilities().instabuild) held.shrink(moved);
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 1.0F);
            }
            be.changed();
            return InteractionResult.SUCCESS;
        }
        if (held.is(Items.BUCKET) && rule.liquid() && !contents.isEmpty()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemUtils.createFilledResult(held, player, contents.removeLast()));
            level.playSound(null, pos, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 0.8F, 1.0F);
            return emptied(be);
        }
        if (!held.isEmpty() || contents.isEmpty()) return InteractionResult.PASS;
        if (contents.size() >= rule.count()) {
            ItemHandlerHelper.giveItemToPlayer(player, new ItemStack(CakeLayers.item(rule.result())));
            be.done = true;
            level.removeBlock(pos, false);
            level.playSound(null, pos, SoundEvents.UI_STONECUTTER_TAKE_RESULT, SoundSource.BLOCKS, 1.0F, 1.0F);
            return InteractionResult.SUCCESS;
        }
        if (rule.liquid()) return InteractionResult.PASS;
        do ItemHandlerHelper.giveItemToPlayer(player, contents.removeLast()); while (sneaking && !contents.isEmpty());
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.8F, 1.0F);
        return emptied(be);
    }

    /** With nothing left in it, it is Bakeries' empty mould again. */
    private static InteractionResult emptied(Contents be) {
        if (!be.contents.isEmpty()) {
            be.changed();
            return InteractionResult.SUCCESS;
        }
        Level level = be.getLevel();
        be.done = true;
        Block mould = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(be.kind().mould));
        level.setBlock(be.getBlockPos(), WorktopOpenKitchen.withFacing(mould.defaultBlockState(), be.getBlockState().getValue(FACING)), 3);
        return InteractionResult.SUCCESS;
    }

    /** The block: Bakeries' mould model (blockstate), what is in it drawn by its renderer, kept only on a cupboard. */
    public static final class MouldBlock extends BaseEntityBlock {
        public static final MapCodec<MouldBlock> CODEC = simpleCodec(MouldBlock::new);
        static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 7, 14);

        public MouldBlock(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(KIND, Kind.CAKE));
        }

        @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, KIND); }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Contents(pos, state); }
        @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }
        @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) { return WorktopOpenKitchen.onCupboard(level, pos); }

        @Override
        protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
            return direction == Direction.DOWN && !state.canSurvive(level, pos) ? Blocks.AIR.defaultBlockState() : super.updateShape(state, direction, neighbour, level, pos, neighbourPos);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
            if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof Contents contents && !contents.done) {
                double x = pos.getX() + 0.5, y = pos.getY() + 0.2, z = pos.getZ() + 0.5;
                Containers.dropItemStack(level, x, y, z, new ItemStack(CakeLayers.item(state.getValue(KIND).mould)));
                if (!rule(state.getValue(KIND)).liquid()) for (ItemStack stack : contents.contents) Containers.dropItemStack(level, x, y, z, stack);
                contents.contents.clear();
            }
            super.onRemove(state, level, pos, newState, moved);
        }
    }

    /** What is in the mould; saved and sent to the clients. */
    public static final class Contents extends BlockEntity {
        public final List<ItemStack> contents = new ArrayList<>();
        /** Turned out or emptied by hand: nothing drops when the block goes. Not saved. */
        boolean done;

        public Contents(BlockPos pos, BlockState state) { super(OpenKitchenBlocks.FILLING_MOULD_ENTITY.get(), pos, state); }

        public Kind kind() { return getBlockState().getValue(KIND); }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            ListTag list = new ListTag();
            for (ItemStack stack : contents) if (!stack.isEmpty()) list.add(stack.save(registries));
            tag.put("Contents", list);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            contents.clear();
            ListTag list = tag.getList("Contents", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) ItemStack.parse(registries, list.getCompound(i)).ifPresent(contents::add);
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
