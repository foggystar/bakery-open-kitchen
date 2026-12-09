package com.bakeriesopenkitchen;

import com.renyigesai.bakeries.common.blocks.blander.BlenderBlock;
import com.renyigesai.bakeries.common.blocks.blander.BlenderBlockEntity;
import com.renyigesai.bakeries.common.recipe.BlenderRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.RecipeWrapper;

import java.util.Optional;

/**
 * The blender (a stand mixer) without its screen. Bakeries' rules stay: nine places for one ingredient each, one for the
 * recipe's container (bottle, bucket, mould), one for what comes out; it runs for 100 ticks whenever the ingredients are
 * exactly a recipe's and the container is there.
 * <ul>
 *   <li>An ingredient of any blender recipe, in hand: one goes into the bowl. A container of any recipe: the whole stack
 *   goes next to the bowl.</li>
 *   <li>Anything else in hand, or nothing: what was made comes out; if there is none, the last ingredient put in, then the
 *   container. Sneaking: everything comes out.</li>
 *   <li>The filter Bakeries has the player set on its screen (pipes may put in only what its ten filter places name) is
 *   set by itself: whenever the bowl holds exactly a recipe's ingredients, they and the recipe's container become the
 *   filter. So a blender is shown a recipe once by hand and pipes keep it fed with that. Sneaking with an empty hand on
 *   an empty blender forgets it.</li>
 * </ul>
 * The arm is lifted and lowered by hand (2026-12-03, author; {@link Shelves#setOpen}): a click on the top of the machine
 * lifts or lowers it (only the top: with the whole upper half it was hard to reach the bowl), and a click anywhere on a
 * machine whose arm is down lifts it and does nothing more. Things go into the bowl and come out only while the arm is up; the machine runs only while it is down,
 * and goes on where it stopped. One thing at a click; sneaking, the whole stack in hand goes into one place of the bowl
 * (Bakeries' recipes take one from each place at a time, so a stack there is that many rounds). Pipes do not mind the arm.
 * The client draws what is in the bowl and the container beside it.
 * <p>
 * The mixing itself is done here, by Bakeries' rule but for the containers (2026-12-03, author: an ingredient in a bucket
 * or bottle left its empty container on the ground next to the machine while the recipe asked for another empty one to
 * hold what it made): a container an ingredient leaves behind holds the result when it is the kind the recipe asks for,
 * so none need stand beside the bowl; the others are kept on the machine's left ({@link #spare}, up to
 * {@value #SPARE_KINDS} kinds, more are dropped there) and are taken by hand, or by pipe with Create installed. Bakeries
 * also put the recipe's own result stack into the machine, so growing it there changed the recipe; a copy goes in.
 * The container a recipe asks for may also be one of those standing on the left.
 * <p>
 * Whipped egg whites and yolk batter stay in the bowl (2026-12-04, author: no bucket to hold them; they only ever go back
 * into the blender, for cake batter and matcha cake batter). Made in the blender they need no bucket and are not put
 * out but kept in the bowl ({@link #IN_BOWL}); the next ingredients go in beside them. When the whole bowl is no recipe,
 * what is in it besides them is tried on its own, so the yolk batter is made with the whites already in the bowl, and
 * then the two are cake batter. Kept in the bowl they leave no bucket behind when used; they are spilt when the blender
 * is broken. They are taken out only into an empty bucket ({@link #ladle}): one in the hand (sneaking), or one standing
 * by the machine, beside the bowl or on its left, which then goes with them (2026-12-06, author: whites made from a
 * package that brought its bucket could be taken neither by hand nor by funnel, and no further package was taken). So
 * with a bucket by the machine an empty hand takes them, and so do pipes ({@link Out}, {@link Piped}).
 * <p>
 * Two more things a round left behind where pipes could not reach them, found the same day: the water bucket Bakeries
 * never uses up stays in the bowl, and no package is taken while the bowl holds anything; with Create pipes may take
 * it once it is all the bowl holds and the arm is down ({@link #leftWater}). And a container that came with a package
 * whose ingredient brought its own stayed beside the bowl, one more each round; now the one beside the bowl is used
 * first and the ingredient's goes to the left, where pipes take it.
 */
public final class BlenderOpenKitchen {
    static final int INPUTS = 9, CONTAINER = 9, OUTPUT = 10;
    /** Made in the blender, kept in its bowl (see above). */
    static final java.util.Set<String> KEPT_IN_BOWL = java.util.Set.of("bakeries:foamed_protein_bucket", "bakeries:egg_yolk_paste_bucket");
    /** The mark on what is kept in the bowl (custom data, so that nothing outside the bowl takes it for a bucket). */
    static final String IN_BOWL = "HandsOnInBowl";

    static boolean inBowl(ItemStack stack) {
        return stack.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.EMPTY).contains(IN_BOWL);
    }

    public static ItemStack keptInBowl(ItemStack stack) {
        ItemStack kept = stack.copy();
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.putBoolean(IN_BOWL, true);
        kept.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
        return kept;
    }

    static boolean keptKind(ItemStack stack) { return KEPT_IN_BOWL.contains(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()); }

    /** How many kinds of empty container are kept on the machine's left. */
    static final int SPARE_KINDS = 4;

    /** Implemented by BlenderBlockEntityMixin: the empty containers on the left, saved and sent with the block entity. */
    public interface Spare { java.util.List<ItemStack> openKitchen$spare(); }

    public static java.util.List<ItemStack> spare(BlenderBlockEntity blender) { return ((Spare) blender).openKitchen$spare(); }

    private BlenderOpenKitchen() {}

    static java.util.List<RecipeHolder<BlenderRecipe>> recipes(Level level) {
        return level.getRecipeManager().getAllRecipesFor(BlenderRecipe.Type.INSTANCE);
    }

    static boolean ingredient(Level level, ItemStack stack) {
        if (stack.isEmpty()) return false;
        for (RecipeHolder<BlenderRecipe> recipe : recipes(level))
            for (Ingredient ingredient : recipe.value().getInputItems()) if (ingredient.test(stack)) return true;
        return false;
    }

    static boolean container(Level level, ItemStack stack) {
        if (stack.isEmpty()) return false;
        for (RecipeHolder<BlenderRecipe> recipe : recipes(level)) if (recipe.value().getContainer().is(stack.getItem())) return true;
        return false;
    }

    static InteractionResult use(BlenderBlockEntity blender, Player player, ItemStack held, BlockHitResult hit) {
        Level level = blender.getLevel();
        if (level == null) return InteractionResult.PASS;
        ItemStackHandler items = blender.getInventory();
        BlockPos pos = blender.getBlockPos();
        if (hit.getDirection() == Direction.UP || !Shelves.isOpen(blender)) {
            boolean up = !Shelves.isOpen(blender);
            Shelves.setOpen(blender, up);
            // Bakeries' tick, which also stops the whisk, does not run while the arm is up.
            if (up && blender.getBlockState().getValue(BlenderBlock.POWERED))
                level.setBlock(pos, blender.getBlockState().setValue(BlenderBlock.POWERED, false), 3);
            return InteractionResult.SUCCESS;
        }
        boolean sneaking = player.isSecondaryUseActive();
        if (sneaking && held.is(net.minecraft.world.item.Items.BUCKET)) {
            for (int slot = INPUTS - 1; slot >= 0; slot--) {
                ItemStack kept = items.getStackInSlot(slot);
                if (!inBowl(kept)) continue;
                ItemStack scooped = bucketed(kept);
                items.extractItem(slot, 1, false);
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemUtils.createFilledResult(held, player, scooped));
                level.playSound(null, pos, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 0.8F, 1.0F);
                return done(blender, SoundEvents.ITEM_FRAME_REMOVE_ITEM);
            }
        }
        ItemStack inContainer = items.getStackInSlot(CONTAINER);
        if (container(level, held) && (inContainer.isEmpty() || (ItemStack.isSameItemSameComponents(inContainer, held) && inContainer.getCount() < inContainer.getMaxStackSize()))) {
            int moved = Math.min(sneaking ? held.getCount() : 1, held.getMaxStackSize() - inContainer.getCount());
            items.setStackInSlot(CONTAINER, held.copyWithCount(inContainer.getCount() + moved));
            if (!player.getAbilities().instabuild) held.shrink(moved);
            return done(blender, SoundEvents.ITEM_FRAME_ADD_ITEM);
        }
        if (ingredient(level, held)) {
            for (int slot = 0; slot < INPUTS; slot++) {
                if (!items.getStackInSlot(slot).isEmpty()) continue;
                int moved = sneaking ? held.getCount() : 1;
                items.setStackInSlot(slot, held.copyWithCount(moved));
                if (!player.getAbilities().instabuild) held.shrink(moved);
                return done(blender, SoundEvents.ITEM_FRAME_ADD_ITEM);
            }
        }
        boolean took = false;
        java.util.List<ItemStack> spare = spare(blender);
        if (sneaking) {
            for (int slot = 0; slot <= OUTPUT; slot++) took |= take(blender, slot, player);
            for (ItemStack stack : spare) { ItemHandlerHelper.giveItemToPlayer(player, stack); took = true; }
            spare.clear();
            if (!took && held.isEmpty() && forget(blender)) {
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_ROTATE_ITEM, SoundSource.BLOCKS, 0.8F, 0.8F);
                return InteractionResult.SUCCESS;
            }
        } else {
            took = take(blender, OUTPUT, player);
            for (int slot = INPUTS - 1; !took && slot >= 0; slot--) took = take(blender, slot, player);
            if (!took) took = take(blender, CONTAINER, player);
            if (!took && !spare.isEmpty()) {
                ItemHandlerHelper.giveItemToPlayer(player, spare.removeLast());
                took = true;
            }
        }
        return took ? done(blender, SoundEvents.ITEM_FRAME_REMOVE_ITEM) : InteractionResult.PASS;
    }

    private static boolean take(BlenderBlockEntity blender, int slot, Player player) {
        ItemStackHandler items = blender.getInventory();
        ItemStack stack = items.getStackInSlot(slot);
        if (stack.isEmpty()) return false;
        if (inBowl(stack)) {
            // What is kept in the bowl comes out only into a bucket: here, one standing by the machine.
            ItemStack ladled = ladle(blender, slot, false);
            if (ladled.isEmpty()) return false;
            ItemHandlerHelper.giveItemToPlayer(player, ladled);
            blender.getLevel().playSound(null, blender.getBlockPos(), SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 0.8F, 1.0F);
            return true;
        }
        items.setStackInSlot(slot, ItemStack.EMPTY);
        ItemHandlerHelper.giveItemToPlayer(player, stack);
        return true;
    }

    /** What is kept in the bowl as the item it is outside it: one bucket of it, without the mark. */
    static ItemStack bucketed(ItemStack kept) {
        ItemStack bucketed = kept.copyWithCount(1);
        bucketed.remove(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        return bucketed;
    }

    /**
     * What is kept in this place of the bowl, in an empty bucket standing by the machine (beside the bowl first, else on
     * its left); nothing if the place keeps nothing or there is no such bucket. Not simulated: both leave the machine.
     */
    static ItemStack ladle(BlenderBlockEntity blender, int slot, boolean simulate) {
        ItemStackHandler items = blender.getInventory();
        ItemStack kept = items.getStackInSlot(slot);
        if (!inBowl(kept)) return ItemStack.EMPTY;
        ItemStack bucketed = bucketed(kept);
        net.minecraft.world.item.Item empty = bucketed.hasCraftingRemainingItem() ? bucketed.getCraftingRemainingItem().getItem() : net.minecraft.world.item.Items.BUCKET;
        java.util.List<ItemStack> spare = spare(blender);
        boolean beside = items.getStackInSlot(CONTAINER).is(empty);
        int left = -1;
        for (int i = 0; i < spare.size() && left < 0 && !beside; i++) if (spare.get(i).is(empty)) left = i;
        if (!beside && left < 0) return ItemStack.EMPTY;
        if (simulate) return bucketed;
        if (beside) items.extractItem(CONTAINER, 1, false);
        else {
            spare.get(left).shrink(1);
            if (spare.get(left).isEmpty()) spare.remove(left);
        }
        items.setStackInSlot(slot, kept.copyWithCount(kept.getCount() - 1));
        return bucketed;
    }

    /** {@link #ladle(BlenderBlockEntity, int, boolean)} for pipes: the last place of the bowl that keeps something. */
    static ItemStack ladle(BlenderBlockEntity blender, boolean simulate) {
        for (int slot = INPUTS - 1; slot >= 0; slot--) {
            ItemStack ladled = ladle(blender, slot, simulate);
            if (ladled.isEmpty()) continue;
            if (!simulate) changed(blender);
            return ladled;
        }
        return ItemStack.EMPTY;
    }

    /**
     * The place of the bowl with the water bucket a finished round left (Bakeries never uses one up), which pipes may take
     * with Create installed, where no package is taken while the bowl holds anything: only when it is all the bowl
     * holds and the arm is down (a bowl being filled by hand has its arm up). -1: none.
     */
    static int leftWater(BlenderBlockEntity blender) {
        if (Shelves.standsOpen(blender)) return -1;
        ItemStackHandler items = blender.getInventory();
        int water = -1;
        for (int slot = 0; slot < INPUTS; slot++) {
            ItemStack stack = items.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            if (!stack.is(net.minecraft.world.item.Items.WATER_BUCKET)) return -1;
            water = slot;
        }
        return water;
    }

    private static void changed(BlenderBlockEntity blender) {
        blender.setChanged();
        if (blender.getLevel() != null) blender.getLevel().sendBlockUpdated(blender.getBlockPos(), blender.getBlockState(), blender.getBlockState(), 3);
    }

    private static InteractionResult done(BlenderBlockEntity blender, net.minecraft.sounds.SoundEvent sound) {
        Level level = blender.getLevel();
        level.playSound(null, blender.getBlockPos(), sound, SoundSource.BLOCKS, 0.8F, 1.0F);
        remember(blender);
        blender.setChanged();
        level.sendBlockUpdated(blender.getBlockPos(), blender.getBlockState(), blender.getBlockState(), 3);
        return InteractionResult.SUCCESS;
    }

    /** The bowl holds exactly a recipe's ingredients: that is what pipes may bring from now on. */
    static void remember(BlenderBlockEntity blender) {
        Level level = blender.getLevel();
        ItemStackHandler items = blender.getInventory(), filter = blender.getFiltrationinventory();
        Optional<RecipeHolder<BlenderRecipe>> recipe = level.getRecipeManager().getRecipeFor(BlenderRecipe.Type.INSTANCE, new RecipeWrapper(items), level);
        if (recipe.isEmpty()) return;
        for (int slot = 0; slot < INPUTS; slot++) filter.setStackInSlot(slot, items.getStackInSlot(slot).copyWithCount(1));
        filter.setStackInSlot(CONTAINER, recipe.get().value().getContainer().copyWithCount(1));
    }

    static boolean forget(BlenderBlockEntity blender) {
        ItemStackHandler filter = blender.getFiltrationinventory();
        boolean any = false;
        for (int slot = 0; slot < filter.getSlots(); slot++) {
            any |= !filter.getStackInSlot(slot).isEmpty();
            filter.setStackInSlot(slot, ItemStack.EMPTY);
        }
        if (any) blender.setChanged();
        return any;
    }

    /**
     * A package unpacked into the blender (compat/CreateCompat): it is taken when the bowl is empty and the package holds
     * exactly one recipe's ingredients, each once, with or without containers for it (the recipe's container must then
     * already stand beside the bowl or come in the package). Anything else is not taken at all.
     */
    public static boolean unpack(BlenderBlockEntity blender, java.util.List<ItemStack> stacks, boolean simulate) {
        Level level = blender.getLevel();
        if (level == null) return false;
        ItemStackHandler items = blender.getInventory();
        for (int slot = 0; slot < INPUTS; slot++) if (!items.getStackInSlot(slot).isEmpty()) return false;
        java.util.List<ItemStack> units = new java.util.ArrayList<>();
        for (ItemStack stack : stacks) {
            if (units.size() + stack.getCount() > 73) return false; // 9 ingredients and a stack of containers at most
            for (int i = 0; i < stack.getCount(); i++) units.add(stack.copyWithCount(1));
        }
        if (units.isEmpty()) return false;
        ItemStack beside = items.getStackInSlot(CONTAINER);
        for (RecipeHolder<BlenderRecipe> holder : recipes(level)) {
            java.util.List<Ingredient> wanted = holder.value().getInputItems().stream().filter(ingredient -> !ingredient.isEmpty()).toList();
            ItemStack container = holder.value().getContainer();
            int extra = units.size() - wanted.size();
            if (wanted.isEmpty() || extra < 0 || (extra > 0 && container.isEmpty())) continue;
            int[] place = new int[units.size()];
            java.util.Arrays.fill(place, -1);
            if (!assign(wanted, units, place, 0)) continue;
            if (!container.isEmpty()) {
                // An ingredient that leaves the recipe's container behind brings it along (see mix).
                boolean own = false;
                for (int i = 0; i < units.size() && !own; i++)
                    own = place[i] >= 0 && !units.get(i).is(net.minecraft.world.item.Items.WATER_BUCKET) && units.get(i).getCraftingRemainingItem().is(container.getItem());
                if (extra > 0 && !beside.isEmpty() && !beside.is(container.getItem())) continue;
                if (!own && !beside.is(container.getItem()) && extra < 1) continue;
                if (beside.getCount() + extra > container.getMaxStackSize()) continue;
            }
            ItemStack kind = ItemStack.EMPTY;
            boolean fits = true;
            for (int i = 0; i < units.size() && fits; i++) {
                if (place[i] >= 0) continue;
                fits = units.get(i).is(container.getItem()) && (beside.isEmpty() || ItemStack.isSameItemSameComponents(beside, units.get(i)))
                        && (kind.isEmpty() || ItemStack.isSameItemSameComponents(kind, units.get(i)));
                kind = units.get(i);
            }
            if (!fits) continue;
            if (simulate) return true;
            for (int i = 0; i < units.size(); i++) if (place[i] >= 0) items.setStackInSlot(place[i], units.get(i));
            if (extra > 0) items.setStackInSlot(CONTAINER, kind.copyWithCount(beside.getCount() + extra));
            blender.setChanged();
            level.sendBlockUpdated(blender.getBlockPos(), blender.getBlockState(), blender.getBlockState(), 3);
            return true;
        }
        return false;
    }

    /** Gives each ingredient from {@code index} on one of the units no other has (place[unit] = the ingredient's place). */
    static boolean assign(java.util.List<Ingredient> wanted, java.util.List<ItemStack> units, int[] place, int index) {
        if (index == wanted.size()) return true;
        for (int i = 0; i < units.size(); i++) {
            if (place[i] >= 0 || !wanted.get(index).test(units.get(i))) continue;
            place[i] = index;
            if (assign(wanted, units, place, index + 1)) return true;
            place[i] = -1;
        }
        return false;
    }

    /**
     * What pipes see with Create installed: nothing goes in. Out come what the blender made (the first place; when there
     * is none, what is kept in the bowl, in a bucket standing by the machine: {@link #ladle}), the empty containers on
     * the left, and last the water bucket a finished round left in the bowl ({@link #leftWater}).
     */
    public record Out(BlenderBlockEntity blender) implements net.neoforged.neoforge.items.IItemHandler {
        static final int WATER = 1 + SPARE_KINDS;

        @Override public int getSlots() { return 2 + SPARE_KINDS; }
        @Override public int getSlotLimit(int slot) { return 64; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return false; }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return stack; }

        @Override public ItemStack getStackInSlot(int slot) {
            if (slot == 0) {
                ItemStack made = blender.getInventory().getStackInSlot(OUTPUT);
                return made.isEmpty() ? ladle(blender, true) : made;
            }
            if (slot == WATER) {
                int water = leftWater(blender);
                return water < 0 ? ItemStack.EMPTY : blender.getInventory().getStackInSlot(water);
            }
            java.util.List<ItemStack> spare = spare(blender);
            return slot - 1 < spare.size() ? spare.get(slot - 1) : ItemStack.EMPTY;
        }

        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (amount < 1) return ItemStack.EMPTY;
            if (slot == WATER) {
                int water = leftWater(blender);
                if (water < 0) return ItemStack.EMPTY;
                ItemStack taken = blender.getInventory().getStackInSlot(water).copyWithCount(1);
                if (!simulate) {
                    blender.getInventory().extractItem(water, 1, false);
                    changed(blender);
                }
                return taken;
            }
            if (slot == 0 && blender.getInventory().getStackInSlot(OUTPUT).isEmpty()) return ladle(blender, simulate);
            if (slot > 0) {
                java.util.List<ItemStack> spare = spare(blender);
                if (amount < 1 || slot - 1 >= spare.size()) return ItemStack.EMPTY;
                ItemStack kept = spare.get(slot - 1);
                ItemStack taken = kept.copyWithCount(Math.min(amount, kept.getCount()));
                if (!simulate) {
                    kept.shrink(taken.getCount());
                    if (kept.isEmpty()) spare.remove(slot - 1);
                    blender.setChanged();
                    if (blender.getLevel() != null) blender.getLevel().sendBlockUpdated(blender.getBlockPos(), blender.getBlockState(), blender.getBlockState(), 3);
                }
                return taken;
            }
            ItemStack made = blender.getInventory().extractItem(OUTPUT, amount, simulate);
            if (!simulate && !made.isEmpty() && blender.getLevel() != null) {
                blender.setChanged();
                blender.getLevel().sendBlockUpdated(blender.getBlockPos(), blender.getBlockState(), blender.getBlockState(), 3);
            }
            return made;
        }
    }

    /**
     * What pipes see without Create: Bakeries' own handler (in: what the filter names; out: what was made), but that its
     * place for what was made, while empty, also gives what is kept in the bowl, in a bucket standing by the machine.
     */
    public record Piped(BlenderBlockEntity blender, net.neoforged.neoforge.items.IItemHandler own) implements net.neoforged.neoforge.items.IItemHandler {
        @Override public int getSlots() { return own.getSlots(); }
        @Override public int getSlotLimit(int slot) { return own.getSlotLimit(slot); }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return own.isItemValid(slot, stack); }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return own.insertItem(slot, stack, simulate); }

        @Override public ItemStack getStackInSlot(int slot) {
            ItemStack stack = own.getStackInSlot(slot);
            return slot == OUTPUT && stack.isEmpty() ? ladle(blender, true) : stack;
        }

        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot == OUTPUT && amount > 0 && own.getStackInSlot(slot).isEmpty()) return ladle(blender, simulate);
            return own.extractItem(slot, amount, simulate);
        }
    }

    /** In place of Bakeries' own tick (BlenderBlockEntityMixin): nothing while the arm is up, else the mixing. */
    public static void craftTick(Level level, BlockPos pos, BlenderBlockEntity blender) {
        if (Shelves.standsOpen(blender)) return;
        boolean running = mix(level, pos, blender);
        BlockState state = blender.getBlockState();
        if (state.getValue(BlenderBlock.POWERED) != running) level.setBlock(pos, state.setValue(BlenderBlock.POWERED, running), 3);
    }

    /** One tick of the mixing; whether the whisk turns. */
    private static boolean mix(Level level, BlockPos pos, BlenderBlockEntity blender) {
        ItemStackHandler items = blender.getInventory();
        Optional<RecipeHolder<BlenderRecipe>> found = level.getRecipeManager().getRecipeFor(BlenderRecipe.Type.INSTANCE, new RecipeWrapper(items), level);
        // The whole bowl is no recipe: what is in it besides what is kept there may make something else to keep.
        boolean[] used = new boolean[INPUTS];
        for (int slot = 0; slot < INPUTS; slot++) used[slot] = !items.getStackInSlot(slot).isEmpty();
        boolean partOfBowl = false;
        if (found.isEmpty()) {
            ItemStackHandler rest = new ItemStackHandler(items.getSlots());
            boolean anyKept = false;
            for (int slot = 0; slot < INPUTS; slot++) {
                ItemStack stack = items.getStackInSlot(slot);
                if (inBowl(stack)) { anyKept = true; used[slot] = false; } else rest.setStackInSlot(slot, stack.copy());
            }
            if (anyKept) found = level.getRecipeManager().getRecipeFor(BlenderRecipe.Type.INSTANCE, new RecipeWrapper(rest), level);
            partOfBowl = true;
        }
        if (found.isEmpty()) return stop(blender);
        BlenderRecipe recipe = found.get().value();
        ItemStack result = recipe.getResultItem(level.registryAccess()).copy();
        boolean keep = keptKind(result);
        if (partOfBowl && !keep) return stop(blender);
        ItemStack made = items.getStackInSlot(OUTPUT);
        if (!keep && !made.isEmpty() && (!ItemStack.isSameItemSameComponents(made, result) || made.getCount() + result.getCount() > made.getMaxStackSize())) return stop(blender);
        // What is kept in the bowl needs a place there once this round's ingredients are used.
        if (keep) {
            boolean place = false;
            for (int slot = 0; slot < INPUTS && !place; slot++)
                place = items.getStackInSlot(slot).isEmpty() || (used[slot] && items.getStackInSlot(slot).getCount() == 1 && !items.getStackInSlot(slot).is(net.minecraft.world.item.Items.WATER_BUCKET));
            if (!place) return stop(blender);
        }
        ItemStack container = keep ? ItemStack.EMPTY : recipe.getContainer();
        java.util.List<ItemStack> emptied = emptied(items, used);
        // The container: the one beside the bowl first (one that came with a package must not be left standing there,
        // where no pipe reaches it), else the one an ingredient leaves, else one on the left.
        boolean beside = !container.isEmpty() && items.getStackInSlot(CONTAINER).is(container.getItem());
        boolean own = !container.isEmpty() && !beside && emptied.stream().anyMatch(stack -> stack.is(container.getItem()));
        java.util.List<ItemStack> spare = spare(blender);
        boolean left = !container.isEmpty() && !beside && !own && spare.stream().anyMatch(stack -> stack.is(container.getItem()));
        if (!container.isEmpty() && !beside && !own && !left) return stop(blender);
        if (blender.cookingTotalTime < 100) {
            blender.cookingTotalTime++;
            if (level instanceof net.minecraft.server.level.ServerLevel server)
                for (int slot = 0; slot < INPUTS; slot++)
                    if (!items.getStackInSlot(slot).isEmpty())
                        server.sendParticles(new net.minecraft.core.particles.ItemParticleOption(net.minecraft.core.particles.ParticleTypes.ITEM, items.getStackInSlot(slot)),
                                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 1, 0.0, 0.0, 0.0, 0.075);
            return true;
        }
        // Bakeries never uses a water bucket up.
        for (int slot = 0; slot < INPUTS; slot++)
            if (used[slot] && !items.getStackInSlot(slot).is(net.minecraft.world.item.Items.WATER_BUCKET)) items.extractItem(slot, 1, false);
        if (beside) {
            items.extractItem(CONTAINER, 1, false);
        } else if (own) {
            for (int i = 0; i < emptied.size(); i++) if (emptied.get(i).is(container.getItem())) { emptied.remove(i); break; }
        } else if (left) {
            for (int i = 0; i < spare.size(); i++) {
                if (!spare.get(i).is(container.getItem())) continue;
                spare.get(i).shrink(1);
                if (spare.get(i).isEmpty()) spare.remove(i);
                break;
            }
        }
        if (keep) {
            for (int slot = 0; slot < INPUTS; slot++)
                if (items.getStackInSlot(slot).isEmpty()) { items.setStackInSlot(slot, keptInBowl(result)); break; }
        } else {
            items.setStackInSlot(OUTPUT, made.isEmpty() ? result : made.copyWithCount(made.getCount() + result.getCount()));
        }
        keep(blender, emptied);
        blender.cookingTotalTime = 0;
        blender.setChanged();
        level.sendBlockUpdated(pos, blender.getBlockState(), blender.getBlockState(), 3);
        return false;
    }

    private static boolean stop(BlenderBlockEntity blender) {
        blender.cookingTotalTime = 0;
        return false;
    }

    /**
     * The empty containers one round of mixing leaves behind: one for each place of the bowl used whose ingredient has one.
     * What is kept in the bowl was never in a bucket and leaves none.
     */
    static java.util.List<ItemStack> emptied(ItemStackHandler items, boolean[] used) {
        java.util.List<ItemStack> emptied = new java.util.ArrayList<>();
        for (int slot = 0; slot < INPUTS; slot++) {
            ItemStack stack = items.getStackInSlot(slot);
            if (used[slot] && !stack.isEmpty() && !inBowl(stack) && !stack.is(net.minecraft.world.item.Items.WATER_BUCKET) && stack.hasCraftingRemainingItem())
                emptied.add(stack.getCraftingRemainingItem());
        }
        return emptied;
    }

    /** A broken blender spills what is kept in its bowl (BlenderBlockEntityMixin, before Bakeries' own drops). */
    public static void spill(BlenderBlockEntity blender) {
        ItemStackHandler items = blender.getInventory();
        for (int slot = 0; slot < INPUTS; slot++) if (inBowl(items.getStackInSlot(slot))) items.setStackInSlot(slot, ItemStack.EMPTY);
    }

    /** Onto the machine's left; what does not fit there (a fifth kind, a full stack) drops on that side. */
    private static void keep(BlenderBlockEntity blender, java.util.List<ItemStack> emptied) {
        java.util.List<ItemStack> spare = spare(blender);
        for (ItemStack stack : emptied) {
            if (stack.isEmpty()) continue;
            ItemStack rest = stack.copy();
            for (int i = 0; i < spare.size() && !rest.isEmpty(); i++) {
                ItemStack kept = spare.get(i);
                if (!ItemStack.isSameItemSameComponents(kept, rest)) continue;
                int moved = Math.min(rest.getCount(), kept.getMaxStackSize() - kept.getCount());
                kept.grow(moved);
                rest.shrink(moved);
            }
            if (rest.isEmpty()) continue;
            if (spare.size() < SPARE_KINDS) spare.add(rest);
            else dropBeside(blender, rest);
        }
    }

    private static void dropBeside(BlenderBlockEntity blender, ItemStack stack) {
        Level level = blender.getLevel();
        if (level == null) return;
        // Left as seen from the front; the front is the side opposite FACING.
        Direction left = Shelves.front(blender.getBlockState()).getClockWise();
        net.minecraft.world.level.block.Block.popResource(level, blender.getBlockPos().relative(left), stack);
    }

    /** A broken blender drops the containers on its left too (BlenderBlockEntityMixin, after Bakeries' own drops). */
    public static void dropSpare(BlenderBlockEntity blender) {
        Level level = blender.getLevel();
        if (level == null) return;
        for (ItemStack stack : spare(blender)) net.minecraft.world.level.block.Block.popResource(level, blender.getBlockPos(), stack);
        spare(blender).clear();
    }

    public static void saveSpare(BlenderBlockEntity blender, net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        for (ItemStack stack : spare(blender)) if (!stack.isEmpty()) list.add(stack.save(registries));
        tag.put("HandsOnSpare", list);
    }

    public static void loadSpare(BlenderBlockEntity blender, net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        java.util.List<ItemStack> spare = spare(blender);
        spare.clear();
        net.minecraft.nbt.ListTag list = tag.getList("HandsOnSpare", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) ItemStack.parse(registries, list.getCompound(i)).ifPresent(spare::add);
    }
}
