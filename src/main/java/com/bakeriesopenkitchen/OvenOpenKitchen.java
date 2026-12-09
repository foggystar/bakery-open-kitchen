package com.bakeriesopenkitchen;

import com.renyigesai.bakeries.common.blocks.oven.OvenBlock;
import com.renyigesai.bakeries.common.blocks.oven.OvenBlockEntity;
import com.renyigesai.bakeries.common.recipe.oven.OvenRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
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
 * The oven without its screen. Bakeries' rules stay as they are: each place bakes on its own for the recipe's time while
 * the temperature is at least the recipe's minimum; at the end it is the baked thing (marked perfect at exactly the
 * recipe's perfect temperature), or charcoal if the temperature is above the recipe's maximum.
 * <ul>
 *   <li>Putting in and taking out: {@link Shelves}.</li>
 *   <li>Temperature: the upper knob on the right of the front turns with it; the scroll wheel over that strip changes it
 *   (5° a notch, 1° sneaking; client). A new oven is at {@value #DEFAULT_TEMPERATURE}° instead of 0.</li>
 *   <li>How far it is: the dough swells and browns on the shelf; too hot, it goes black and the oven smokes; too cold, the
 *   oven is not lit and nothing moves (client, drawn from the recipe and Bakeries' own counters).</li>
 *   <li>The door ({@link Shelves}): while it is open nothing bakes and the fire is out; what was baking goes on where
 *   it stopped when the door is shut again.</li>
 *   <li>Done: Bakeries rings its bell and the fire goes out.</li>
 *   <li>Pipes and hoppers put in only what the oven bakes, into free places, and take out only what is finished
 *   ({@link Items}); Bakeries let them take the dough back out.</li>
 * </ul>
 * Two things of Bakeries' are put right on the way: a place's progress is cleared when it is emptied (it was kept, so
 * the next dough there finished early), and the progress is read back when the oven is loaded (it was saved under one
 * name and read under another, so it was lost and never reached the client).
 */
public final class OvenOpenKitchen {
    public static final int DEFAULT_TEMPERATURE = 180;
    /** The strip with the knobs: the right 3 of the front's 16 pixels (x 5/16 … 8/16 from the middle). */
    static final double CONTROLS_FROM = 0.3;

    private OvenOpenKitchen() {}

    public static Optional<OvenRecipe> recipe(Level level, ItemStack stack) { return Recipes.OVEN.find(level, stack); }

    static Shelves shelves(OvenBlockEntity oven) {
        return new Shelves(oven) {
            @Override ItemStackHandler items() { return oven.getItemHandler(); }
            @Override boolean raw(ItemStack stack) { return recipe(oven.getLevel(), stack).isPresent(); }
            @Override int slotAt(Vec3 local) { return OvenOpenKitchen.slotAt(local); }
            @Override void reset(int slot) { OvenOpenKitchen.reset(oven, slot); }
            @Override void changed() { OvenBlockEntity.updateBlock(oven); }
            @Override void doorMoved(boolean open) {
                // Bakeries' tick, which also puts the fire out, does not run while the door is open.
                Level level = oven.getLevel();
                if (open && level != null && oven.getBlockState().getValue(OvenBlock.LIT))
                    level.setBlock(oven.getBlockPos(), oven.getBlockState().setValue(OvenBlock.LIT, false), 3);
            }
        };
    }

    /** Bakeries draws the three places of a shelf at x −0.2875, −0.0625 and 0.1625; the shelves' tops are at 0.5 and 0.25. */
    static int slotAt(Vec3 local) {
        if (local.x >= CONTROLS_FROM) return Shelves.CONTROLS;
        int column = local.x < -0.175 ? 0 : local.x < 0.05 ? 1 : 2;
        return (local.y >= 0.5 ? 0 : 3) + column;
    }

    /** Whether a point the player looks at is on the strip with the knobs (the client's scroll wheel and readout). */
    public static boolean onControls(BlockState state, BlockPos pos, BlockHitResult hit) {
        return hit.getDirection() == Shelves.front(state) && Shelves.local(state, pos, hit.getLocation()).x >= CONTROLS_FROM;
    }

    static void reset(OvenBlockEntity oven, int slot) {
        oven.cooking_times[slot] = 0;
        oven.max_cooking_times[slot] = 0;
    }

    /** A package unpacked into the oven (compat/CreateCompat): only things it bakes, and only if all of them fit. */
    public static boolean unpack(OvenBlockEntity oven, java.util.List<ItemStack> stacks, boolean simulate) {
        return oven.getLevel() != null && shelves(oven).unpack(stacks, simulate);
    }

    static InteractionResult use(OvenBlockEntity oven, Player player, ItemStack held, BlockHitResult hit) {
        return shelves(oven).use(player, held, hit);
    }

    /** Before Bakeries' own tick, which does not run when this says so: the door is open (OvenBlockEntityMixin). */
    public static boolean doorOpen(OvenBlockEntity oven) { return Shelves.standsOpen(oven); }

    /** After Bakeries' own tick (OvenBlockEntityMixin). */
    public static void serverTick(Level level, BlockPos pos, OvenBlockEntity oven) {
        boolean lit = oven.getBlockState().getValue(OvenBlock.LIT);
        if (lit && level instanceof ServerLevel server && level.getGameTime() % 10 == 0) {
            boolean tooHot = false;
            for (int slot = 0; slot < oven.getItemHandler().getSlots() && !tooHot; slot++) {
                Optional<OvenRecipe> recipe = recipe(level, oven.getItemHandler().getStackInSlot(slot));
                tooHot = recipe.isPresent() && oven.getTemperature() > recipe.get().getMaxTemperature();
            }
            double x = pos.getX() + 0.5, y = pos.getY() + 1.02, z = pos.getZ() + 0.5;
            if (tooHot) {
                Direction front = Shelves.front(oven.getBlockState());
                server.sendParticles(ParticleTypes.SMOKE, x + front.getStepX() * 0.5, pos.getY() + 0.6, z + front.getStepZ() * 0.5, 4, 0.15, 0.1, 0.15, 0.01);
                server.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z, 1, 0.15, 0.0, 0.15, 0.005);
            } else {
                server.sendParticles(ParticleTypes.WHITE_SMOKE, x, y, z, 1, 0.15, 0.0, 0.15, 0.005);
            }
        }
    }

    /** Bakeries saves these two under the names read here and reads them back under others (OvenBlockEntityMixin). */
    public static void loadTimes(CompoundTag tag, int[] times, int[] maxTimes) {
        read(tag, "cooking_times", times);
        read(tag, "max_cooking_times", maxTimes);
    }

    private static void read(CompoundTag tag, String key, int[] into) {
        if (!tag.contains(key, Tag.TAG_INT_ARRAY)) return;
        int[] saved = tag.getIntArray(key);
        System.arraycopy(saved, 0, into, 0, Math.min(saved.length, into.length));
    }

    /** What pipes see: six places of one; in goes only what the oven bakes, out comes only what it no longer does. */
    public record Items(OvenBlockEntity oven) implements IItemHandler {
        @Override public int getSlots() { return oven.getItemHandler().getSlots(); }
        @Override public ItemStack getStackInSlot(int slot) { return oven.getItemHandler().getStackInSlot(slot); }
        @Override public int getSlotLimit(int slot) { return 1; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return !OpenKitchenMod.packagesOnly() && recipe(oven.getLevel(), stack).isPresent(); }

        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack.isEmpty() || !getStackInSlot(slot).isEmpty() || !isItemValid(slot, stack)) return stack;
            if (!simulate) {
                oven.getItemHandler().setStackInSlot(slot, stack.copyWithCount(1));
                reset(oven, slot);
                OvenBlockEntity.updateBlock(oven);
            }
            return stack.copyWithCount(stack.getCount() - 1);
        }

        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            ItemStack stack = getStackInSlot(slot);
            if (amount < 1 || stack.isEmpty() || recipe(oven.getLevel(), stack).isPresent()) return ItemStack.EMPTY;
            if (simulate) return stack.copy();
            oven.getItemHandler().setStackInSlot(slot, ItemStack.EMPTY);
            reset(oven, slot);
            OvenBlockEntity.updateBlock(oven);
            return stack;
        }
    }
}
