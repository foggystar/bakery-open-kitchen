package com.bakeriesopenkitchen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;

/**
 * The oven and the fermentation box are the same thing to a hand: a door, and behind it two shelves of three places, one
 * item each (2026-12-03, author: the door is opened and shut by hand, things go in and out only while it is open, the
 * machine works only while it is shut; one thing at a click, everything when sneaking).
 * <ul>
 *   <li>The door: a click on the strip with the knobs opens or shuts it. A click anywhere else on a shut machine opens it
 *   and does nothing more.</li>
 *   <li>Open, something the machine works on in hand: one goes into the place pointed at (if that is taken, the first free
 *   one). Sneaking: every free place is filled from the stack.</li>
 *   <li>Open, anything else in hand or no free place: the item pointed at comes out; pointing at nothing, the first
 *   finished one, and with an empty hand the first one of any kind. Sneaking: everything comes out.</li>
 * </ul>
 * Pipes do not mind the door. Places are numbered as Bakeries draws them: 0–2 left to right on the upper shelf, 3–5 on
 * the lower.
 */
public abstract class Shelves {
    /** {@link #slotAt}: not pointing at a place. */
    public static final int NONE = -1;
    /** {@link #slotAt}: pointing at the strip with the knobs; a click there opens or shuts the door. */
    public static final int CONTROLS = -2;

    final BlockEntity be;

    Shelves(BlockEntity be) { this.be = be; }

    abstract ItemStackHandler items();
    /** Still to be worked on here (dough); everything else on a shelf is finished. */
    abstract boolean raw(ItemStack stack);
    /** The place under a point of the front, in the block's own frame ({@link #local}). */
    abstract int slotAt(Vec3 local);
    /** The place's timers start over (something else lies there now, or nothing). */
    abstract void reset(int slot);
    /** Save and tell the clients. */
    abstract void changed();
    /** The door was just opened or shut by hand. */
    void doorMoved(boolean open) {}

    /** Kept with the block entity (NeoForge saves this tag with it); the clients are told by the door's block event. */
    static final String OPEN = "HandsOnOpen";

    public static boolean isOpen(BlockEntity be) { return be.getPersistentData().getBoolean(OPEN); }

    /** Opens or shuts the door (the blender: lifts or lowers its arm). */
    static void setOpen(BlockEntity be, boolean open) {
        be.getPersistentData().putBoolean(OPEN, open);
        be.setChanged();
        door(be, open);
        Level level = be.getLevel();
        if (level != null)
            level.playSound(null, be.getBlockPos(), open ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.6F, 1.2F);
    }

    /**
     * Every five seconds an open door is sent again: a client that came by later (the door's state is not in the block
     * entity's own update) sees it open then. Returns whether the door is open, which is when the machine does not work.
     */
    static boolean standsOpen(BlockEntity be) {
        if (!isOpen(be)) return false;
        Level level = be.getLevel();
        if (level != null && level.getGameTime() % 100 == 0) door(be, true);
        return true;
    }

    /**
     * A point in the block's own frame, the one Bakeries' renderers draw in: x to the right as seen from the front, y up
     * from the bottom of the block, z towards the front (the door), x and z from the middle. FACING is the direction the
     * player looked in when placing it, so the front is on the other side.
     */
    public static Vec3 local(BlockState state, BlockPos pos, Vec3 point) {
        double x = point.x - (pos.getX() + 0.5), z = point.z - (pos.getZ() + 0.5), y = point.y - pos.getY();
        return switch (state.getValue(BlockStateProperties.HORIZONTAL_FACING)) {
            case SOUTH -> new Vec3(-x, y, -z);
            case WEST -> new Vec3(-z, y, x);
            case EAST -> new Vec3(z, y, -x);
            default -> new Vec3(x, y, z);
        };
    }

    public static Direction front(BlockState state) {
        return state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
    }

    /** The place a click points at: only a click on the front points at one. */
    int target(BlockHitResult hit) {
        BlockState state = be.getBlockState();
        return hit.getDirection() == front(state) ? slotAt(local(state, be.getBlockPos(), hit.getLocation())) : NONE;
    }

    InteractionResult use(Player player, ItemStack held, BlockHitResult hit) {
        Level level = be.getLevel();
        if (level == null) return InteractionResult.PASS;
        int target = target(hit);
        if (target == CONTROLS || !isOpen(be)) {
            boolean open = !isOpen(be);
            setOpen(be, open);
            doorMoved(open);
            return InteractionResult.SUCCESS;
        }
        ItemStackHandler items = items();
        boolean sneaking = player.isSecondaryUseActive();
        if (!held.isEmpty() && raw(held)) {
            int put = 0;
            if (sneaking) {
                for (int slot = 0; slot < items.getSlots() && !held.isEmpty(); slot++)
                    if (items.getStackInSlot(slot).isEmpty()) { put(player, held, slot); put++; }
            } else {
                int slot = target >= 0 && items.getStackInSlot(target).isEmpty() ? target : firstEmpty(items);
                if (slot >= 0) { put(player, held, slot); put++; }
            }
            if (put > 0) {
                level.playSound(null, be.getBlockPos(), SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 1.0F);
                changed();
                return InteractionResult.SUCCESS;
            }
        }
        List<Integer> taken = new ArrayList<>();
        if (sneaking) {
            for (int slot = 0; slot < items.getSlots(); slot++) if (!items.getStackInSlot(slot).isEmpty()) taken.add(slot);
        } else {
            int slot = target >= 0 && !items.getStackInSlot(target).isEmpty() ? target : NONE;
            for (int i = 0; slot < 0 && i < items.getSlots(); i++)
                if (!items.getStackInSlot(i).isEmpty() && !raw(items.getStackInSlot(i))) slot = i;
            for (int i = 0; slot < 0 && held.isEmpty() && i < items.getSlots(); i++)
                if (!items.getStackInSlot(i).isEmpty()) slot = i;
            if (slot >= 0) taken.add(slot);
        }
        if (taken.isEmpty()) return InteractionResult.PASS;
        for (int slot : taken) {
            ItemStack stack = items.getStackInSlot(slot);
            items.setStackInSlot(slot, ItemStack.EMPTY);
            reset(slot);
            ItemHandlerHelper.giveItemToPlayer(player, stack);
        }
        level.playSound(null, be.getBlockPos(), SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.8F, 1.0F);
        changed();
        return InteractionResult.SUCCESS;
    }

    /**
     * A package: everything in it must be something the machine works on and all of it must fit, or none of it is taken.
     * Create asks first with {@code simulate}.
     */
    boolean unpack(List<ItemStack> stacks, boolean simulate) {
        ItemStackHandler items = items();
        int free = 0, wanted = 0;
        for (int slot = 0; slot < items.getSlots(); slot++) if (items.getStackInSlot(slot).isEmpty()) free++;
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) continue;
            if (!raw(stack)) return false;
            wanted += stack.getCount();
        }
        if (wanted == 0 || wanted > free) return false;
        if (simulate) return true;
        int slot = 0;
        for (ItemStack stack : stacks) {
            for (int i = 0; i < stack.getCount(); i++) {
                while (!items.getStackInSlot(slot).isEmpty()) slot++;
                items.setStackInSlot(slot, stack.copyWithCount(1));
                reset(slot);
            }
        }
        changed();
        return true;
    }

    private void put(Player player, ItemStack held, int slot) {
        items().setStackInSlot(slot, held.copyWithCount(1));
        if (!player.getAbilities().instabuild) held.shrink(1);
        reset(slot);
    }

    static int firstEmpty(ItemStackHandler items) {
        for (int slot = 0; slot < items.getSlots(); slot++) if (items.getStackInSlot(slot).isEmpty()) return slot;
        return NONE;
    }

    /**
     * The door's block event (0: open, 1: close), as Bakeries sends it when its screen opens and closes. The client swings
     * the door on its own; while the machine is lit Bakeries' client keeps it shut whatever is sent.
     */
    static void door(BlockEntity be, boolean open) {
        Level level = be.getLevel();
        if (level != null) level.blockEvent(be.getBlockPos(), be.getBlockState().getBlock(), 0, open ? 0 : 1);
    }
}
