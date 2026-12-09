package com.bakeriesopenkitchen;

import com.renyigesai.bakeries.common.blocks.dough_crafting_table.DoughCraftingTableBlockEntity;
import com.renyigesai.bakeries.common.init.BakeriesRecipeTypes;
import com.renyigesai.bakeries.common.recipe.DoughCraftingRecipe;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Comparator;
import java.util.List;

/**
 * The dough crafting table without its stonecutter screen. Bakeries' recipes stay: one dough becomes a number of one
 * shaped dough, and a dough can have two or three shapes to choose from; perfectly fermented dough gives more.
 * <p>
 * The table gets a board ({@link Board}, added to its block entity by DoughCraftingTableBlockEntityMixin):
 * <ul>
 *   <li>Dough in hand, on the top face: one goes onto the board (sneaking: the stack). The board holds one kind.</li>
 *   <li>The dough lies there already divided: the client draws what one dough will become, as many pieces as it gives.
 *   The scroll wheel over the board goes through the shapes and, last, the dough left whole ({@link #WHOLE}).</li>
 *   <li>Anything else in hand, or nothing: one dough's pieces are taken (sneaking: all of the dough's); with the dough
 *   left whole, the dough comes back.</li>
 *   <li>The shape picked is kept by what it makes, so the next dough of the same kind is divided the same way.</li>
 *   <li>Pipes: dough in from above, pieces out from below ({@link In}, {@link Out}); one dough is cut when the pieces of
 *   the last are gone. The four sides are the table's cupboard of 27 places, as before, by hand too.</li>
 * </ul>
 */
public final class DoughTableOpenKitchen {
    /** {@link Board#openKitchen$choice()}: leave the dough whole. Otherwise the id of the item the picked shape makes. */
    public static final String WHOLE = "whole";

    private DoughTableOpenKitchen() {}

    /** What the mixin adds to the table's block entity; saved, and sent to the clients with the block entity. */
    public interface Board {
        ItemStack openKitchen$dough();
        void openKitchen$dough(ItemStack dough);
        /** Pieces cut for a pipe and not yet all taken. */
        ItemStack openKitchen$pieces();
        void openKitchen$pieces(ItemStack pieces);
        String openKitchen$choice();
        void openKitchen$choice(String choice);
    }

    public static Board board(DoughCraftingTableBlockEntity table) { return (Board) table; }

    public static boolean isDough(Level level, ItemStack stack) {
        return !stack.isEmpty() && !shapes(level, stack).isEmpty();
    }

    /** The shapes a dough can take, in the order the wheel goes through them (by recipe id, so it is the same everywhere). */
    public static List<RecipeHolder<DoughCraftingRecipe>> shapes(Level level, ItemStack dough) {
        if (dough.isEmpty()) return List.of();
        return level.getRecipeManager().getRecipesFor(BakeriesRecipeTypes.DOUGH_CRAFTING_TYPE.get(), new SingleRecipeInput(dough), level)
                .stream().sorted(Comparator.comparing((RecipeHolder<DoughCraftingRecipe> holder) -> holder.id().toString())).toList();
    }

    private static String makes(Level level, RecipeHolder<DoughCraftingRecipe> shape) {
        return BuiltInRegistries.ITEM.getKey(shape.value().getResultItem(level.registryAccess()).getItem()).toString();
    }

    /** Which of {@code shapes} is picked; {@code shapes.size()} is the dough left whole. A dough new to the board: the first. */
    public static int picked(Level level, List<RecipeHolder<DoughCraftingRecipe>> shapes, String choice) {
        if (WHOLE.equals(choice)) return shapes.size();
        for (int i = 0; i < shapes.size(); i++) if (makes(level, shapes.get(i)).equals(choice)) return i;
        return 0;
    }

    /** What one of the board's dough becomes as it is divided now; empty when it is left whole or nothing lies there. */
    public static ItemStack pieces(Level level, Board board) {
        ItemStack dough = board.openKitchen$dough();
        List<RecipeHolder<DoughCraftingRecipe>> shapes = shapes(level, dough);
        int picked = picked(level, shapes, board.openKitchen$choice());
        if (picked >= shapes.size()) return ItemStack.EMPTY;
        return shapes.get(picked).value().assemble(new SingleRecipeInput(dough), level.registryAccess());
    }

    static void cycle(DoughCraftingTableBlockEntity table, int by) {
        Level level = table.getLevel();
        Board board = board(table);
        List<RecipeHolder<DoughCraftingRecipe>> shapes = shapes(level, board.openKitchen$dough());
        if (shapes.isEmpty()) return;
        int next = Math.floorMod(picked(level, shapes, board.openKitchen$choice()) + Integer.signum(by), shapes.size() + 1);
        board.openKitchen$choice(next == shapes.size() ? WHOLE : makes(level, shapes.get(next)));
        level.playSound(null, table.getBlockPos(), SoundEvents.UI_STONECUTTER_SELECT_RECIPE, SoundSource.BLOCKS, 0.6F, 1.0F);
        changed(table);
    }

    static InteractionResult use(DoughCraftingTableBlockEntity table, Player player, ItemStack held) {
        Level level = table.getLevel();
        if (level == null) return InteractionResult.PASS;
        Board board = board(table);
        ItemStack dough = board.openKitchen$dough();
        boolean sneaking = player.isSecondaryUseActive();
        if (isDough(level, held) && (dough.isEmpty() || (ItemStack.isSameItemSameComponents(dough, held) && dough.getCount() < dough.getMaxStackSize()))) {
            // 2026-12-03 (author): one at a click, the whole stack when sneaking.
            int moved = Math.min(sneaking ? held.getCount() : 1, held.getMaxStackSize() - dough.getCount());
            board.openKitchen$dough(held.copyWithCount(dough.getCount() + moved));
            if (!player.getAbilities().instabuild) held.shrink(moved);
            level.playSound(null, table.getBlockPos(), SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 1.0F);
            changed(table);
            return InteractionResult.SUCCESS;
        }
        ItemStack cut = board.openKitchen$pieces();
        if (!cut.isEmpty()) {
            board.openKitchen$pieces(ItemStack.EMPTY);
            ItemHandlerHelper.giveItemToPlayer(player, cut);
        } else if (dough.isEmpty()) {
            return InteractionResult.PASS;
        } else if (pieces(level, board).isEmpty()) {
            board.openKitchen$dough(ItemStack.EMPTY);
            ItemHandlerHelper.giveItemToPlayer(player, dough);
        } else {
            int times = sneaking ? dough.getCount() : 1;
            for (int i = 0; i < times; i++) ItemHandlerHelper.giveItemToPlayer(player, pieces(level, board));
            board.openKitchen$dough(dough.copyWithCount(dough.getCount() - times));
        }
        level.playSound(null, table.getBlockPos(), SoundEvents.UI_STONECUTTER_TAKE_RESULT, SoundSource.BLOCKS, 1.0F, 1.0F);
        changed(table);
        return InteractionResult.SUCCESS;
    }

    static void changed(BlockEntity table) {
        table.setChanged();
        Level level = table.getLevel();
        if (level != null) level.sendBlockUpdated(table.getBlockPos(), table.getBlockState(), table.getBlockState(), 3);
    }

    // ---------------------------------------------------------------- saved with the table
    public static void save(Board board, CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag ours = new CompoundTag();
        if (!board.openKitchen$dough().isEmpty()) ours.put("Dough", board.openKitchen$dough().save(registries));
        if (!board.openKitchen$pieces().isEmpty()) ours.put("Pieces", board.openKitchen$pieces().save(registries));
        ours.putString("Choice", board.openKitchen$choice());
        tag.put("HandsOn", ours);
    }

    public static void load(Board board, CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag ours = tag.getCompound("HandsOn");
        board.openKitchen$dough(ItemStack.parseOptional(registries, ours.getCompound("Dough")));
        board.openKitchen$pieces(ItemStack.parseOptional(registries, ours.getCompound("Pieces")));
        board.openKitchen$choice(ours.getString("Choice"));
    }

    /** The table is broken: what lay on the board falls with the cupboard's contents (DoughCraftingTableBlockMixin). */
    public static void drop(Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof DoughCraftingTableBlockEntity table)) return;
        Board board = board(table);
        Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), board.openKitchen$dough());
        Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), board.openKitchen$pieces());
        board.openKitchen$dough(ItemStack.EMPTY);
        board.openKitchen$pieces(ItemStack.EMPTY);
    }

    // ---------------------------------------------------------------- pipes
    /** From above: dough onto the board, one kind at a time. Nothing comes out here. */
    public record In(DoughCraftingTableBlockEntity table) implements IItemHandler {
        @Override public int getSlots() { return 1; }
        @Override public ItemStack getStackInSlot(int slot) { return board(table).openKitchen$dough(); }
        @Override public int getSlotLimit(int slot) { return 64; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return table.getLevel() != null && isDough(table.getLevel(), stack); }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }

        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            Board board = board(table);
            ItemStack dough = board.openKitchen$dough();
            if (stack.isEmpty() || !isItemValid(slot, stack) || (!dough.isEmpty() && !ItemStack.isSameItemSameComponents(dough, stack))) return stack;
            int moved = Math.min(stack.getCount(), stack.getMaxStackSize() - dough.getCount());
            if (moved <= 0) return stack;
            if (!simulate) {
                board.openKitchen$dough(stack.copyWithCount(dough.getCount() + moved));
                changed(table);
            }
            return stack.copyWithCount(stack.getCount() - moved);
        }
    }

    /**
     * A package unpacked onto the board (compat/CreateCompat): one kind of dough the table divides, the kind already on
     * the board if there is one, and only if all of it fits.
     */
    public static boolean unpack(DoughCraftingTableBlockEntity table, java.util.List<ItemStack> stacks, boolean simulate) {
        Level level = table.getLevel();
        if (level == null) return false;
        Board board = board(table);
        ItemStack kind = board.openKitchen$dough();
        int count = kind.getCount();
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) continue;
            if (!isDough(level, stack) || (!kind.isEmpty() && !ItemStack.isSameItemSameComponents(kind, stack))) return false;
            if (kind.isEmpty()) kind = stack;
            count += stack.getCount();
        }
        if (count == board.openKitchen$dough().getCount() || count > kind.getMaxStackSize()) return false;
        if (!simulate) {
            board.openKitchen$dough(kind.copyWithCount(count));
            changed(table);
        }
        return true;
    }

    /** From below: the pieces. One dough is cut when the last one's pieces are gone; a dough left whole gives nothing. */
    public record Out(DoughCraftingTableBlockEntity table) implements IItemHandler {
        @Override public int getSlots() { return 1; }
        @Override public int getSlotLimit(int slot) { return 64; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return false; }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return stack; }

        @Override public ItemStack getStackInSlot(int slot) {
            Board board = board(table);
            if (!board.openKitchen$pieces().isEmpty() || table.getLevel() == null) return board.openKitchen$pieces();
            return pieces(table.getLevel(), board);
        }

        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (amount < 1 || table.getLevel() == null) return ItemStack.EMPTY;
            Board board = board(table);
            boolean cutNow = board.openKitchen$pieces().isEmpty();
            ItemStack from = cutNow ? pieces(table.getLevel(), board) : board.openKitchen$pieces();
            if (from.isEmpty()) return ItemStack.EMPTY;
            int taken = Math.min(amount, from.getCount());
            if (!simulate) {
                if (cutNow) {
                    ItemStack dough = board.openKitchen$dough();
                    board.openKitchen$dough(dough.copyWithCount(dough.getCount() - 1));
                }
                board.openKitchen$pieces(from.copyWithCount(from.getCount() - taken));
                changed(table);
            }
            return from.copyWithCount(taken);
        }
    }

    /** The scroll wheel over a board with dough on it (client to server). */
    public record Cycle(BlockPos pos, int by) implements CustomPacketPayload {
        public static final Type<Cycle> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(OpenKitchenMod.MOD_ID, "cycle_shape"));
        public static final StreamCodec<ByteBuf, Cycle> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Cycle::pos, ByteBufCodecs.INT, Cycle::by, Cycle::new);

        @Override public Type<Cycle> type() { return TYPE; }

        static void handle(Cycle message, IPayloadContext context) {
            Player player = context.player();
            Level level = player.level();
            BlockPos pos = message.pos();
            if (player.isSpectator() || !level.isLoaded(pos) || player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64) return;
            if (level.getBlockEntity(pos) instanceof DoughCraftingTableBlockEntity table) cycle(table, message.by());
        }
    }
}
