package com.bakeriesopenkitchen;

import com.renyigesai.bakeries.common.blocks.cupboard.CupboardBlock;
import com.renyigesai.bakeries.common.blocks.cupboard.CupboardBlockEntity;
import com.renyigesai.bakeries.common.tag.CommonTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Bakeries' cupboard (厨台) as a worktop, with real things on it (2026-12-03, author; the day's first version was a hidden
 * container on its top, which the author replaced with this). What happens on its top:
 * <ul>
 *   <li>a cake slice (plain or soaked) put on its top starts a stack of slices, which takes the cake's other layers
 *   ({@link CakeLayers});</li>
 *   <li>Bakeries' whole cake base standing on it, cut with a knife, becomes two slices there;</li>
 *   <li>Bakeries' red velvet cake base standing on it, given cheese cream, becomes the red velvet cake;</li>
 *   <li>Bakeries' empty cake or toast mould standing on it is filled ({@link FillingMould}).</li>
 * </ul>
 * Its sides open its 27 slots as before; its top does not (2026-12-06, author: "能不能让厨台顶面不会打开容器"): a right
 * click there with nothing of the above to do goes on to what is in the hand, so a block is set down on the cupboard
 * without sneaking and an empty hand does nothing.
 * <p>
 * What lay on the old hidden top in a world that had it is kept with the cupboard (CupboardBlockEntityMixin), drawn on
 * it, given back by the next right click on its top and dropped when it is broken.
 */
public final class WorktopOpenKitchen {
    static final String TAG = "HandsOnTop";

    /** Implemented by CupboardBlockEntityMixin: what lay on the old top. */
    public interface Top { List<ItemStack> openKitchen$top(); }

    private WorktopOpenKitchen() {}

    public static List<ItemStack> top(CupboardBlockEntity cupboard) { return ((Top) cupboard).openKitchen$top(); }

    static boolean isCupboard(BlockState state) { return state.getBlock() instanceof CupboardBlock; }

    public static boolean onCupboard(LevelReader level, BlockPos pos) { return isCupboard(level.getBlockState(pos.below())); }

    static boolean is(BlockState state, String id) { return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals(id); }

    static boolean knife(ItemStack stack) {
        return stack.is(CommonTags.BREAD_KNIFE) || stack.is(ItemTags.create(ResourceLocation.parse("c:tools/knife")));
    }

    /** A cake not yet bitten (Bakeries' cakes have "bites"; no such property: whole). */
    static boolean whole(BlockState state) {
        for (Property<?> property : state.getProperties())
            if (property instanceof IntegerProperty integer && property.getName().equals("bites")) return state.getValue(integer) == 0;
        return true;
    }

    /** The way a block of Bakeries' faces ("facing", whichever property object it is). */
    static Direction facing(BlockState state) {
        for (Property<?> property : state.getProperties())
            if (property instanceof DirectionProperty direction && property.getName().equals("facing")) return state.getValue(direction);
        return Direction.NORTH;
    }

    static BlockState withFacing(BlockState state, Direction facing) {
        for (Property<?> property : state.getProperties())
            if (property instanceof DirectionProperty direction && property.getName().equals("facing") && direction.getPossibleValues().contains(facing))
                return state.setValue(direction, facing);
        return state;
    }

    /** Registered at HIGH, as OpenKitchenMod.rightClick: before Bakeries' own listeners (its knife cuts a cake base there). */
    static void rightClick(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (player.isSpectator()) return;
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        Supplier<InteractionResult> action = action(level, pos, level.getBlockState(pos), player, event.getItemStack(), event.getHitVec().getDirection());
        if (action == null) {
            // The top of a cupboard is a worktop, not a door to what is inside: the block is not used, the item in hand is.
            if (isCupboard(level.getBlockState(pos)) && event.getHitVec().getDirection() == Direction.UP) event.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.PASS);
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (level.isClientSide) {
            if (cuts(level, pos, level.getBlockState(pos), event.getItemStack())) CakeLayers.showCut(level, pos, level.getBlockState(pos));
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        event.setCancellationResult(action.get());
    }

    /** A whole cake base on a cupboard and a knife in the hand: it is cut into two slices where it stands. */
    static boolean cuts(Level level, BlockPos pos, BlockState state, ItemStack held) {
        return is(state, "bakeries:cake_base") && whole(state) && knife(held) && onCupboard(level, pos);
    }

    /** What a right click does here, decided the same way on both sides (the client only uses that it is ours). */
    static Supplier<InteractionResult> action(Level level, BlockPos pos, BlockState state, Player player, ItemStack held, Direction face) {
        if (state.is(OpenKitchenBlocks.CAKE_LAYERS.get()) && level.getBlockEntity(pos) instanceof CakeLayers.Layers layers)
            return held.isEmpty() || CakeLayers.wants(layers.layers, held) ? () -> CakeLayers.use(layers, player, held) : null;
        if (state.is(OpenKitchenBlocks.FILLING_MOULD.get()) && level.getBlockEntity(pos) instanceof FillingMould.Contents mould)
            return held.isEmpty() || FillingMould.wants(mould, held) ? () -> FillingMould.use(mould, player, held) : null;
        if (isCupboard(state)) {
            if (face != Direction.UP || !(level.getBlockEntity(pos) instanceof CupboardBlockEntity cupboard)) return null;
            if (!top(cupboard).isEmpty()) return () -> giveBack(cupboard, player);
            if (CakeLayers.isSlice(held) && level.getBlockState(pos.above()).canBeReplaced()) return () -> CakeLayers.start(level, pos.above(), player, held);
            return null;
        }
        if (!onCupboard(level, pos)) return null;
        if (cuts(level, pos, state, held)) return () -> CakeLayers.cut(level, pos, state, player, held);
        if (is(state, "bakeries:red_velvet_cake_base") && whole(state) && CakeLayers.is(held, "bakeries:cheese_cream")) return () -> redVelvet(level, pos, state, player, held);
        Optional<FillingMould.Kind> kind = FillingMould.kindOf(state);
        if (kind.isPresent() && FillingMould.accepts(kind.get(), List.of(), held)) return () -> FillingMould.start(level, pos, state, kind.get(), player, held);
        return null;
    }

    static InteractionResult redVelvet(Level level, BlockPos pos, BlockState base, Player player, ItemStack cream) {
        BlockState cake = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("bakeries:red_velvet_cake")).defaultBlockState();
        level.setBlock(pos, withFacing(cake, facing(base)), 3);
        if (!player.getAbilities().instabuild) cream.shrink(1);
        level.playSound(null, pos, SoundEvents.HONEY_BLOCK_PLACE, SoundSource.BLOCKS, 0.8F, 1.0F);
        return InteractionResult.SUCCESS;
    }

    static InteractionResult giveBack(CupboardBlockEntity cupboard, Player player) {
        for (ItemStack stack : top(cupboard)) ItemHandlerHelper.giveItemToPlayer(player, stack);
        top(cupboard).clear();
        cupboard.setChanged();
        Level level = cupboard.getLevel();
        if (level != null) {
            level.sendBlockUpdated(cupboard.getBlockPos(), cupboard.getBlockState(), cupboard.getBlockState(), 3);
            level.playSound(null, cupboard.getBlockPos(), SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.8F, 1.0F);
        }
        return InteractionResult.SUCCESS;
    }

    public static void save(Top top, CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (ItemStack stack : top.openKitchen$top()) if (!stack.isEmpty()) list.add(stack.save(registries));
        tag.put(TAG, list);
    }

    public static void load(Top top, CompoundTag tag, HolderLookup.Provider registries) {
        List<ItemStack> stacks = top.openKitchen$top();
        stacks.clear();
        ListTag list = tag.getList(TAG, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) ItemStack.parse(registries, list.getCompound(i)).ifPresent(stacks::add);
    }

    /** A broken cupboard drops what lay on its old top too (CupboardBlockMixin). */
    public static void drop(Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof CupboardBlockEntity cupboard)) return;
        for (ItemStack stack : top(cupboard)) Containers.dropItemStack(level, pos.getX(), pos.getY() + 1, pos.getZ(), stack);
        top(cupboard).clear();
    }
}
