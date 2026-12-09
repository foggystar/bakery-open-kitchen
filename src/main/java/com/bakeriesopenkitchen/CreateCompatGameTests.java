package com.bakeriesopenkitchen;

import com.bakeriesopenkitchen.compat.CreateCompat;
import com.renyigesai.bakeries.common.blocks.blander.BlenderBlockEntity;
import com.renyigesai.bakeries.common.blocks.dough_crafting_table.DoughCraftingTableBlockEntity;
import com.renyigesai.bakeries.common.blocks.fermentation_box.FermentationBoxBlockEntity;
import com.renyigesai.bakeries.common.blocks.oven.OvenBlockEntity;
import com.simibubi.create.api.packager.unpacking.UnpackingHandler;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmInteractionPoint;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.List;

import static com.bakeriesopenkitchen.OpenKitchenGameTests.AT;
import static com.bakeriesopenkitchen.OpenKitchenGameTests.EMPTY;
import static com.bakeriesopenkitchen.OpenKitchenGameTests.NS;
import static com.bakeriesopenkitchen.OpenKitchenGameTests.block;
import static com.bakeriesopenkitchen.OpenKitchenGameTests.check;
import static com.bakeriesopenkitchen.OpenKitchenGameTests.item;
import static com.bakeriesopenkitchen.OpenKitchenGameTests.pipe;

/**
 * 烘焙坊：明厨 with Create (compat/CreateCompat): what a packager would unpack into the four machines, through the
 * handlers registered with Create, and what pipes and arms may do. Registered only when Create is installed. No packager
 * is built here: Create looks the handler up by the block and calls it, first with simulate.
 */
@PrefixGameTestTemplate(false)
public final class CreateCompatGameTests {
    private static boolean unpack(GameTestHelper h, BlockPos pos, List<ItemStack> items, boolean simulate) {
        UnpackingHandler handler = UnpackingHandler.REGISTRY.get(h.getLevel().getBlockState(pos).getBlock());
        check(handler != null, "No unpacking handler is registered for " + h.getLevel().getBlockState(pos));
        return handler.unpack(h.getLevel(), pos, h.getLevel().getBlockState(pos), Direction.UP, items, null, simulate);
    }

    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void packagesAreTakenWholeOrNotAtAll(GameTestHelper h) {
        check(OpenKitchenMod.packagesOnly(), "Create is installed and pipes may still put things in");
        Item dough = item("bakeries:round_bread_dough"), sweet = item("bakeries:sweet_dough"), fermented = item("bakeries:sweet_dough_fermentation"), cream = item("bakeries:bottle_cream");
        // Oven: six places.
        BlockPos pos = h.absolutePos(AT);
        h.setBlock(AT, block("bakeries:oven").defaultBlockState());
        OvenBlockEntity oven = (OvenBlockEntity) h.getLevel().getBlockEntity(pos);
        check(!unpack(h, pos, List.of(new ItemStack(dough, 2), new ItemStack(Items.STICK)), true), "The oven takes a package with a stick in it");
        check(!unpack(h, pos, List.of(new ItemStack(dough, 7)), true), "The oven takes seven dough");
        check(unpack(h, pos, List.of(new ItemStack(dough, 4)), true) && oven.isEmpty(), "Asking first put something in the oven");
        check(unpack(h, pos, List.of(new ItemStack(dough, 4)), false) && oven.getItem(3).is(dough) && oven.getItem(4).isEmpty(), "Four dough by package: " + oven.getItem(3) + ", " + oven.getItem(4));
        check(!unpack(h, pos, List.of(new ItemStack(dough, 3)), true) && unpack(h, pos, List.of(new ItemStack(dough, 2)), false) && !oven.getItem(5).isEmpty(), "Two places were free");
        IItemHandler pipe = pipe(h, pos, Direction.UP);
        oven.getItemHandler().setStackInSlot(0, ItemStack.EMPTY);
        check(!pipe.insertItem(0, new ItemStack(dough), true).isEmpty(), "A pipe can put dough into the oven");
        check(pipe.extractItem(1, 1, true).isEmpty(), "A pipe can take unbaked dough out of the oven");
        // The arm can be pointed at it.
        check(ArmInteractionPoint.isInteractable(h.getLevel(), pos, h.getLevel().getBlockState(pos)), "A mechanical arm cannot be pointed at the oven");
        check(CreateCompat.MACHINE.get().canCreatePoint(h.getLevel(), pos, h.getLevel().getBlockState(pos)), "Our arm point does not speak for the oven");
        // Fermentation box.
        h.setBlock(AT, block("bakeries:fermentation_box").defaultBlockState());
        FermentationBoxBlockEntity box = (FermentationBoxBlockEntity) h.getLevel().getBlockEntity(pos);
        check(!unpack(h, pos, List.of(new ItemStack(fermented)), true), "The box takes fermented dough");
        check(unpack(h, pos, List.of(new ItemStack(sweet, 6)), false) && box.getItem(5).is(sweet), "Six dough by package: " + box.getItem(5));
        check(!pipe(h, pos, Direction.UP).insertItem(0, new ItemStack(sweet), true).isEmpty(), "A pipe can put dough into the box");
        box.clearContent();
        // Blender: exactly a recipe (one bottle of cream alone is butter).
        h.setBlock(AT, block("bakeries:blender").defaultBlockState());
        BlenderBlockEntity blender = (BlenderBlockEntity) h.getLevel().getBlockEntity(pos);
        check(!unpack(h, pos, List.of(new ItemStack(cream), new ItemStack(Items.STICK)), true), "The blender takes cream and a stick");
        check(!unpack(h, pos, List.of(new ItemStack(cream, 2)), true), "The blender takes two cream for a recipe of one");
        check(unpack(h, pos, List.of(new ItemStack(cream)), false) && blender.getInventory().getStackInSlot(0).is(cream), "Cream by package: " + blender.getInventory().getStackInSlot(0));
        check(!unpack(h, pos, List.of(new ItemStack(cream)), true), "The blender takes a package while its bowl is full");
        IItemHandler out = pipe(h, pos, Direction.DOWN);
        check(out instanceof BlenderOpenKitchen.Out && !out.insertItem(0, new ItemStack(cream), true).isEmpty() && out.extractItem(0, 1, true).isEmpty(), "Pipes at the blender: " + out);
        blender.clearContent();
        // Dough table: one kind of dough it divides.
        h.setBlock(AT, block("bakeries:dough_crafting_table").defaultBlockState());
        DoughCraftingTableBlockEntity table = (DoughCraftingTableBlockEntity) h.getLevel().getBlockEntity(pos);
        check(!unpack(h, pos, List.of(new ItemStack(fermented), new ItemStack(Items.STICK)), true), "The table takes dough and a stick");
        check(unpack(h, pos, List.of(new ItemStack(fermented, 3)), false) && DoughTableOpenKitchen.board(table).openKitchen$dough().getCount() == 3, "Three dough by package: " + DoughTableOpenKitchen.board(table).openKitchen$dough());
        IItemHandler below = pipe(h, pos, Direction.DOWN), above = pipe(h, pos, Direction.UP);
        check(above instanceof DoughTableOpenKitchen.Out && !above.insertItem(0, new ItemStack(fermented), true).isEmpty(), "A pipe can put dough onto the board: " + above);
        check(!below.extractItem(0, 1, true).isEmpty(), "A pipe cannot take the pieces");
        DoughTableOpenKitchen.board(table).openKitchen$dough(ItemStack.EMPTY);
        h.succeed();
    }

    /**
     * 2026-12-06 (author: a package of two raw whites, two sugar and a bucket; the whites could be taken neither by hand
     * nor by funnel, the bucket stood beside the bowl, and no further package was taken): pipes take what is kept in the
     * bowl in the package's bucket, after which the bowl is empty again. Then a package whose ingredient brings its own
     * container and a container besides: the one beside the bowl is used, the ingredient's goes to the left. And the
     * water bucket a round left in the bowl is taken by pipes once it is all the bowl holds and the arm is down.
     */
    @GameTest(templateNamespace = NS, template = EMPTY, timeoutTicks = 600)
    public static void blenderLeavesNothingBehindThatPipesCannotTake(GameTestHelper h) {
        h.setBlock(AT, block("bakeries:blender").defaultBlockState());
        BlockPos pos = h.absolutePos(AT);
        BlenderBlockEntity blender = (BlenderBlockEntity) h.getLevel().getBlockEntity(pos);
        var items = blender.getInventory();
        var spare = BlenderOpenKitchen.spare(blender);
        Item whites = item("bakeries:foamed_protein_bucket"), cream = item("bakeries:bottle_cream");
        List<ItemStack> forWhites = List.of(new ItemStack(item("bakeries:raw_protein"), 2), new ItemStack(Items.SUGAR, 2), new ItemStack(Items.BUCKET));
        List<ItemStack> forCream = List.of(new ItemStack(item("bakeries:bottle_milk")), new ItemStack(Items.GLASS_BOTTLE));
        check(unpack(h, pos, forWhites, false) && items.getStackInSlot(BlenderOpenKitchen.CONTAINER).is(Items.BUCKET), "The package for whites: beside the bowl " + items.getStackInSlot(BlenderOpenKitchen.CONTAINER));
        IItemHandler out = pipe(h, pos, Direction.DOWN);
        int[] stage = {0};
        h.succeedWhen(() -> {
            if (stage[0] == 0) {
                if (out.getStackInSlot(0).isEmpty()) throw new GameTestAssertException("No whites yet: " + blender.cookingTotalTime);
                stage[0] = 1;
                check(!unpack(h, pos, forWhites, true), "A package is taken while the whites are in the bowl");
                check(out.extractItem(0, 64, true).is(whites) && items.getStackInSlot(BlenderOpenKitchen.CONTAINER).is(Items.BUCKET), "Asking took the bucket");
                ItemStack taken = out.extractItem(0, 64, false);
                check(taken.is(whites) && taken.getCount() == 1 && !taken.has(net.minecraft.core.component.DataComponents.CUSTOM_DATA), "Taken by pipe: " + taken);
                check(blender.isEmpty() && spare.isEmpty(), "Left in the blender after the whites were taken, on the left " + spare);
                check(unpack(h, pos, forWhites, true), "The next package is not taken");
                check(unpack(h, pos, forCream, false) && items.getStackInSlot(BlenderOpenKitchen.CONTAINER).is(Items.GLASS_BOTTLE), "The package for cream: beside the bowl " + items.getStackInSlot(BlenderOpenKitchen.CONTAINER));
            }
            if (!items.getStackInSlot(BlenderOpenKitchen.OUTPUT).is(cream)) throw new GameTestAssertException("No cream yet: " + blender.cookingTotalTime);
            check(items.getStackInSlot(BlenderOpenKitchen.CONTAINER).isEmpty() && spare.size() == 1 && spare.getFirst().is(Items.GLASS_BOTTLE) && out.extractItem(1, 1, true).is(Items.GLASS_BOTTLE),
                    "The package's bottle should be used and the milk's put on the left: beside " + items.getStackInSlot(BlenderOpenKitchen.CONTAINER) + ", left " + spare);
            // The water bucket of a finished round.
            int water = BlenderOpenKitchen.Out.WATER;
            items.setStackInSlot(3, new ItemStack(Items.WATER_BUCKET));
            items.setStackInSlot(5, new ItemStack(Items.SUGAR));
            check(out.getStackInSlot(water).isEmpty() && out.extractItem(water, 1, false).isEmpty(), "Pipes take the water out of a bowl that holds more");
            items.setStackInSlot(5, ItemStack.EMPTY);
            Shelves.setOpen(blender, true);
            check(out.extractItem(water, 1, false).isEmpty(), "Pipes take the water while the arm is up");
            Shelves.setOpen(blender, false);
            check(out.getStackInSlot(water).is(Items.WATER_BUCKET) && out.extractItem(water, 1, true).is(Items.WATER_BUCKET) && items.getStackInSlot(3).is(Items.WATER_BUCKET), "Asking for the water took it");
            check(out.extractItem(water, 1, false).is(Items.WATER_BUCKET) && items.getStackInSlot(3).isEmpty(), "Pipes cannot take the water bucket a round left");
        });
    }
}
