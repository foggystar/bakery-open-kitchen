package com.bakeriesopenkitchen;

import com.renyigesai.bakeries.api.items.IFermentationItem;
import com.renyigesai.bakeries.common.blocks.fermentation_box.FermentationBoxBlockEntity;
import com.renyigesai.bakeries.common.init.BakeriesDataComponents;
import com.renyigesai.bakeries.common.recipe.FermentationBoxRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.Optional;

/**
 * The fermentation box without its screen. Its rule is Bakeries' own again (2026-12-03, author: "要改回设时长"; for half
 * a day nothing was set and dough had to be taken out in time):
 * <ul>
 *   <li>The player sets how long the box ferments, {@value #MIN_TIME}–{@value #MAX_TIME} ticks, as on Bakeries' screen;
 *   here with the scroll wheel on the strip of knobs along the top of the front ({@link #onControls}; the client sends
 *   Bakeries' own packet). A new box stands at {@value #DEFAULT_TIME}.</li>
 *   <li>Dough ferments from the moment it lies on a shelf, each place counting for itself, and turns into the fermented
 *   dough when its count reaches the set time. It is "perfect" (Bakeries' component; the dough table gives more for it)
 *   when the set time is within {@value #WINDOW} ticks of the day's perfect time, which follows the biome and a number
 *   rolled each day. Fermented dough can lie in the box for as long as it likes.</li>
 *   <li>Bakeries shows the day's range on its screen. Here the set time, drawn under the crosshair while the knobs are
 *   looked at, turns gold when it is in that range ({@link #inWindow}).</li>
 *   <li>The door ({@link Shelves}): while it is open nothing ferments; the counts go on where they stopped when it is
 *   shut again. A bell rings when dough turns.</li>
 * </ul>
 * Pipes put in only dough the box ferments and take out only what has turned ({@link Items}).
 * <p>
 * Bakeries' own fermenting does not run (FermentationBoxBlockEntityMixin cancels it): it marked a result perfect on the
 * recipe's own stack, so after one perfect dough every later one was perfect too. Its set time, its counters per place
 * and its daily temperature are used as they are.
 */
public final class FermentationOpenKitchen {
    /** How far the set time may be from the day's perfect time; Bakeries' own tolerance. */
    public static final int WINDOW = 100;
    /** Bakeries ferments from 430 ticks up and lets the time be set up to 1200. */
    public static final int MIN_TIME = 430, MAX_TIME = 1200;
    /** Bakeries' base time, perfect at 23° (a temperate biome on a middling day); a new box of Bakeries' stands at 0. */
    public static final int DEFAULT_TIME = 600;
    /** The strip with the knobs: the top three pixels of the front. */
    static final double CONTROLS_FROM = 13 / 16.0;

    private FermentationOpenKitchen() {}

    public static Optional<FermentationBoxRecipe> recipe(Level level, ItemStack stack) { return Recipes.FERMENTATION.find(level, stack); }

    public static boolean perfect(ItemStack stack) {
        return Boolean.TRUE.equals(stack.get(BakeriesDataComponents.PERFECT_FERMENTATION.get()));
    }

    /** Whether dough that turns with the time set now comes out perfect. */
    public static boolean inWindow(FermentationBoxBlockEntity box) {
        return Math.abs(box.getFermentationMaxTime() - box.getPerfectTime()) <= WINDOW;
    }

    /** How far dough that is still rising has come, 0–1 (the renderer grows it by this). */
    public static float risen(FermentationBoxBlockEntity box, int slot, float partialTick) {
        return Math.clamp((box.getFermentationTime()[slot] + partialTick) / Math.max(box.getFermentationMaxTime(), MIN_TIME), 0F, 1F);
    }

    static Shelves shelves(FermentationBoxBlockEntity box) {
        return new Shelves(box) {
            @Override ItemStackHandler items() { return box.getHandlerItems(); }
            @Override boolean raw(ItemStack stack) { return recipe(box.getLevel(), stack).isPresent(); }
            @Override int slotAt(Vec3 local) { return FermentationOpenKitchen.slotAt(local); }
            @Override void reset(int slot) { box.getFermentationTime()[slot] = 0; }
            @Override void changed() { box.updateBlock(); }
        };
    }

    /** Bakeries draws the three places of a shelf at x −0.225, 0 and 0.225; the upper shelf's top is at 0.5. */
    static int slotAt(Vec3 local) {
        if (local.y >= CONTROLS_FROM) return Shelves.CONTROLS;
        int column = local.x < -0.1125 ? 0 : local.x < 0.1125 ? 1 : 2;
        return (local.y >= 0.5 ? 0 : 3) + column;
    }

    /** Whether a point the player looks at is on the strip with the knobs (the client's scroll wheel and readout). */
    public static boolean onControls(BlockState state, BlockPos pos, BlockHitResult hit) {
        return hit.getDirection() == Shelves.front(state) && Shelves.local(state, pos, hit.getLocation()).y >= CONTROLS_FROM;
    }

    /** A package unpacked into the box (compat/CreateCompat): only dough it ferments, and only if all of it fits. */
    public static boolean unpack(FermentationBoxBlockEntity box, java.util.List<ItemStack> stacks, boolean simulate) {
        return box.getLevel() != null && shelves(box).unpack(stacks, simulate);
    }

    static InteractionResult use(FermentationBoxBlockEntity box, Player player, ItemStack held, BlockHitResult hit) {
        return shelves(box).use(player, held, hit);
    }

    /** Before Bakeries' own tick, which now only rolls the day's temperature (FermentationBoxBlockEntityMixin). */
    public static void serverTick(Level level, BlockPos pos, FermentationBoxBlockEntity box) {
        if (box.getPerfectTime() <= 0) box.setNowPerfectTime(level, pos, box); // placed without onPlace (a structure)
        int set = box.getFermentationMaxTime();
        if (set < MIN_TIME) {
            // Never set (a new box, or one from the half day without a set time): the default. Bakeries' packet lets the
            // time go down to 0, where its own box did nothing; here the knob stops at the least time that ferments.
            box.addFermentationMaxTime(box, (set == 0 ? DEFAULT_TIME : MIN_TIME) - set);
            set = box.getFermentationMaxTime();
        }
        if (Shelves.standsOpen(box)) return;
        ItemStackHandler items = box.getHandlerItems();
        int[] time = box.getFermentationTime();
        boolean changed = false, rising = false;
        for (int slot = 0; slot < items.getSlots(); slot++) {
            ItemStack stack = items.getStackInSlot(slot);
            if (stack.isEmpty()) { time[slot] = 0; continue; }
            Optional<FermentationBoxRecipe> recipe = recipe(level, stack);
            if (recipe.isEmpty()) continue;
            if (++time[slot] < set || recipe.get().getAllResults().isEmpty()) { rising = true; continue; }
            // A copy: Bakeries marked the recipe's own stack.
            ItemStack result = recipe.get().getAllResults().getFirst().copy();
            boolean perfect = inWindow(box) && result.getItem() instanceof IFermentationItem;
            if (perfect) result.set(BakeriesDataComponents.PERFECT_FERMENTATION.get(), true);
            items.setStackInSlot(slot, result);
            time[slot] = 0;
            changed = true;
            if (perfect && level instanceof ServerLevel server)
                server.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 4, 0.25, 0.2, 0.25, 0.0);
        }
        if (changed) level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 1.0F, 1.0F);
        // The client counts along by itself (clientTick); every two seconds it is put right.
        if (changed || (rising && level.getGameTime() % 40 == 0)) box.updateBlock();
    }

    /**
     * The client counts the places along between the server's updates, so the dough grows smoothly; not while it sees the
     * door open (Bakeries' own door state, moved by the block event).
     */
    public static void clientTick(Level level, FermentationBoxBlockEntity box) {
        if (box.state == FermentationBoxBlockEntity.State.OPEN || box.state == FermentationBoxBlockEntity.State.OPEN_PROCESS) return;
        ItemStackHandler items = box.getHandlerItems();
        int[] time = box.getFermentationTime();
        for (int slot = 0; slot < items.getSlots(); slot++) {
            ItemStack stack = items.getStackInSlot(slot);
            if (stack.isEmpty()) time[slot] = 0;
            else if (recipe(level, stack).isPresent()) time[slot]++;
        }
    }

    /** Whether the client sees dough rising: the door shut and dough on a shelf (the lamp on the strip of knobs is lit). */
    public static boolean rising(Level level, FermentationBoxBlockEntity box) {
        if (box.state == FermentationBoxBlockEntity.State.OPEN || box.state == FermentationBoxBlockEntity.State.OPEN_PROCESS) return false;
        ItemStackHandler items = box.getHandlerItems();
        for (int slot = 0; slot < items.getSlots(); slot++) {
            ItemStack stack = items.getStackInSlot(slot);
            if (!stack.isEmpty() && recipe(level, stack).isPresent()) return true;
        }
        return false;
    }

    /** What pipes see: six places of one; in goes only dough the box ferments, out comes only what has turned. */
    public record Items(FermentationBoxBlockEntity box) implements IItemHandler {
        @Override public int getSlots() { return box.getHandlerItems().getSlots(); }
        @Override public ItemStack getStackInSlot(int slot) { return box.getHandlerItems().getStackInSlot(slot); }
        @Override public int getSlotLimit(int slot) { return 1; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return !OpenKitchenMod.packagesOnly() && recipe(box.getLevel(), stack).isPresent(); }

        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack.isEmpty() || !getStackInSlot(slot).isEmpty() || !isItemValid(slot, stack)) return stack;
            if (!simulate) {
                box.getHandlerItems().setStackInSlot(slot, stack.copyWithCount(1));
                box.getFermentationTime()[slot] = 0;
                box.updateBlock();
            }
            return stack.copyWithCount(stack.getCount() - 1);
        }

        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            ItemStack stack = getStackInSlot(slot);
            if (amount < 1 || stack.isEmpty() || recipe(box.getLevel(), stack).isPresent()) return ItemStack.EMPTY;
            if (simulate) return stack.copy();
            box.getHandlerItems().setStackInSlot(slot, ItemStack.EMPTY);
            box.getFermentationTime()[slot] = 0;
            box.updateBlock();
            return stack;
        }
    }
}
