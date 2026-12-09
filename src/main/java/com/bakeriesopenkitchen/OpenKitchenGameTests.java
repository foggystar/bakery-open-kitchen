package com.bakeriesopenkitchen;

import com.mojang.authlib.GameProfile;
import com.renyigesai.bakeries.common.blocks.blander.BlenderBlockEntity;
import com.renyigesai.bakeries.common.blocks.cupboard.CupboardBlockEntity;
import com.renyigesai.bakeries.common.blocks.dough_crafting_table.DoughCraftingTableBlockEntity;
import com.renyigesai.bakeries.common.blocks.fermentation_box.FermentationBoxBlockEntity;
import com.renyigesai.bakeries.common.blocks.oven.OvenBlockEntity;
import com.renyigesai.bakeries.common.blocks.toaster.ToasterBlockEntity;
import com.renyigesai.bakeries.common.init.BakeriesDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.UUID;

/**
 * 烘焙坊：明厨: the four machines worked by hand and by pipe, on the server. The player is a fake one; a click goes the
 * way a real one does (the right-click event, then the block). A fake player opens no screen whatever is asked of it, so
 * With Create installed (as in the pack) pipes put nothing in ({@link OpenKitchenMod#packagesOnly}; CreateCompatGameTests has
 * the packages), without it they do: the checks on that follow which it is.
 * "no screen" is told by the click's result: with a stick in hand on an empty machine Bakeries' own block answers CONSUME
 * (it opens its screen), ours answers PASS. What the client draws is not tested here.
 */
@PrefixGameTestTemplate(false)
public final class OpenKitchenGameTests {
    static final String NS = OpenKitchenMod.MOD_ID, EMPTY = "empty";
    static final BlockPos AT = new BlockPos(3, 2, 3);

    static Item item(String id) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        if (item == Items.AIR) throw new GameTestAssertException("No item " + id);
        return item;
    }

    static Block block(String id) {
        Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
        if (block == Blocks.AIR) throw new GameTestAssertException("No block " + id);
        return block;
    }

    static ServerPlayer player(GameTestHelper h) {
        return FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "open_kitchen"));
    }

    /**
     * A right click with {@code held} in the main hand on a face of the block at {@code pos} (absolute). The hand is the
     * last hotbar place, so what the player is given (first free place first) is not in the hand and not overwritten.
     */
    static InteractionResult click(GameTestHelper h, ServerPlayer player, BlockPos pos, Direction face, Vec3 point, ItemStack held, boolean sneaking) {
        player.setShiftKeyDown(sneaking);
        player.getInventory().selected = 8;
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        return player.gameMode.useItemOn(player, h.getLevel(), held, InteractionHand.MAIN_HAND, new BlockHitResult(point, face, pos, false));
    }

    /**
     * A point on the front of a machine placed in its default state (FACING north: the front looks south, and the block's
     * own frame is the world's): x from the middle, y from the bottom.
     */
    static Vec3 front(BlockPos pos, double x, double y) { return new Vec3(pos.getX() + 0.5 + x, pos.getY() + y, pos.getZ() + 1.0); }
    static Vec3 top(BlockPos pos) { return new Vec3(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5); }

    static void check(boolean condition, String message) { if (!condition) throw new GameTestAssertException(message); }

    static IItemHandler pipe(GameTestHelper h, BlockPos pos, Direction side) {
        return h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, side);
    }

    // ---------------------------------------------------------------- toaster (Bakeries' own, a fix only)
    /** A full toaster takes nothing from the hand (Bakeries took one and had no place for it: ToasterBlockMixin). */
    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void fullToasterLeavesTheHandAlone(GameTestHelper h) {
        h.setBlock(AT, block("bakeries:toaster"));
        BlockPos pos = h.absolutePos(AT);
        ServerPlayer player = player(h);
        ItemStack beef = new ItemStack(Items.BEEF, 3);
        click(h, player, pos, Direction.UP, top(pos), beef, false);
        click(h, player, pos, Direction.UP, top(pos), beef, false);
        check(beef.getCount() == 1, "two pieces of beef should go in, " + beef.getCount() + " left in hand");
        click(h, player, pos, Direction.UP, top(pos), beef, false);
        check(beef.getCount() == 1, "the full toaster took the third piece: " + beef.getCount() + " left in hand");
        if (!(h.getLevel().getBlockEntity(pos) instanceof ToasterBlockEntity toaster)) throw new GameTestAssertException("no toaster");
        for (int i = 0; i < toaster.getItems().getSlots(); i++)
            check(toaster.getItems().getStackInSlot(i).is(Items.BEEF) && toaster.getItems().getStackInSlot(i).getCount() == 1, "place " + i + " holds " + toaster.getItems().getStackInSlot(i));
        h.succeed();
    }

    // ---------------------------------------------------------------- oven
    /**
     * 2026-12-05 the mod was renamed from bakeries_hands_on (OpenKitchenMod.OLD_ID): blocks in a chunk saved under the old
     * id (a block state in a chunk's palette) and their block entities still load as ours.
     */
    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void oldIdsStillLoad(GameTestHelper h) {
        for (String name : new String[]{"cake_layers", "filling_mould"}) {
            ResourceLocation old = ResourceLocation.fromNamespaceAndPath(OpenKitchenMod.OLD_ID, name), ours = ResourceLocation.fromNamespaceAndPath(NS, name);
            check(BuiltInRegistries.BLOCK.get(ours) != Blocks.AIR && BuiltInRegistries.BLOCK.get(old) == BuiltInRegistries.BLOCK.get(ours), "Old block id " + old);
            check(BuiltInRegistries.BLOCK_ENTITY_TYPE.get(ours) != null && BuiltInRegistries.BLOCK_ENTITY_TYPE.get(old) == BuiltInRegistries.BLOCK_ENTITY_TYPE.get(ours), "Old block entity id " + old);
            CompoundTag state = new CompoundTag();
            state.putString("Name", old.toString());
            var read = net.minecraft.world.level.block.state.BlockState.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, state).result();
            check(read.isPresent() && read.get().is(BuiltInRegistries.BLOCK.get(ours)), "A block state saved as " + old + " reads as " + read);
        }
        CompoundTag saved = new CompoundTag();
        saved.putString("id", OpenKitchenMod.OLD_ID + ":cake_layers");
        var loaded = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(h.absolutePos(AT), OpenKitchenBlocks.CAKE_LAYERS.get().defaultBlockState(), saved, h.getLevel().registryAccess());
        check(loaded instanceof CakeLayers.Layers, "A cake_layers block entity saved under the old id loads as " + loaded);
        h.succeed();
    }

    @GameTest(templateNamespace = NS, template = EMPTY, timeoutTicks = 600)
    public static void ovenBakesWhatIsPutOnItsShelves(GameTestHelper h) {
        h.setBlock(AT, block("bakeries:oven").defaultBlockState());
        BlockPos pos = h.absolutePos(AT);
        OvenBlockEntity oven = (OvenBlockEntity) h.getLevel().getBlockEntity(pos);
        ServerPlayer player = player(h);
        Item dough = item("bakeries:round_bread_dough"), bread = item("bakeries:round_bread");
        check(oven.getTemperature() == OvenOpenKitchen.DEFAULT_TEMPERATURE, "A new oven is at " + oven.getTemperature() + "°");
        // The door is shut: the first click only opens it. Open, a stick does nothing (and no screen opens).
        ItemStack stack = new ItemStack(dough, 8);
        check(!Shelves.isOpen(oven), "A new oven's door is open");
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.6), stack, false) == InteractionResult.SUCCESS && Shelves.isOpen(oven) && oven.isEmpty() && stack.getCount() == 8,
                "A click on the shut oven should open it and no more: open " + Shelves.isOpen(oven) + ", " + stack.getCount() + " in hand");
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.6), new ItemStack(Items.STICK), false) == InteractionResult.PASS, "A stick on an empty oven did something (its screen?)");
        // One at a click, into the place pointed at (the upper shelf's middle); sneaking, every free place.
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.6), stack, false) == InteractionResult.SUCCESS, "Dough was not taken");
        check(oven.getItem(1).is(dough) && oven.getItem(0).isEmpty() && stack.getCount() == 7, "One dough at a click: " + oven.getItem(1) + ", " + stack.getCount() + " in hand");
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.6), stack, true) == InteractionResult.SUCCESS, "Sneaking, dough was not taken");
        for (int slot = 0; slot < 6; slot++) check(oven.getItem(slot).is(dough) && oven.getItem(slot).getCount() == 1, "Place " + slot + " holds " + oven.getItem(slot));
        check(stack.getCount() == 2, "8 dough, 6 places: " + stack.getCount() + " left in hand");
        IItemHandler pipe = pipe(h, pos, Direction.DOWN);
        check(pipe instanceof OvenOpenKitchen.Items, "Pipes see " + pipe);
        check(pipe.extractItem(0, 1, true).isEmpty(), "A pipe can take unbaked dough out");
        check(!pipe.insertItem(0, new ItemStack(Items.STICK), true).isEmpty(), "A pipe can put a stick in");
        // Nothing bakes while the door is open; a click on the knobs shuts it.
        h.runAfterDelay(10, () -> {
            check(oven.cooking_times[0] == 0 && !oven.getBlockState().getValue(com.renyigesai.bakeries.common.blocks.oven.OvenBlock.LIT), "Baking with the door open: " + oven.cooking_times[0]);
            check(click(h, player, pos, Direction.SOUTH, front(pos, 0.4, 0.5), ItemStack.EMPTY, false) == InteractionResult.SUCCESS && !Shelves.isOpen(oven), "A click on the knobs did not shut the door");
        });
        // 180° is this recipe's perfect temperature (155–205, 200 ticks).
        boolean[] taken = {false};
        h.succeedWhen(() -> {
            if (!taken[0]) {
                if (!oven.getItem(0).is(bread)) throw new GameTestAssertException("Still baking: " + oven.cooking_times[0] + " of " + oven.max_cooking_times[0]);
                taken[0] = true;
                check(Boolean.TRUE.equals(oven.getItem(0).get(BakeriesDataComponents.PERFECT.get())), "Baked at the perfect temperature, not marked perfect");
                check(!pipe.extractItem(0, 1, true).isEmpty(), "A pipe cannot take the bread out");
                check(!Shelves.isOpen(oven), "The door opened by itself");
                check(click(h, player, pos, Direction.SOUTH, front(pos, -0.06, 0.3), ItemStack.EMPTY, false) == InteractionResult.SUCCESS && Shelves.isOpen(oven) && !oven.getItem(4).isEmpty(),
                        "A click on the shut oven should open it and take nothing");
                // The lower shelf's middle place is pointed at.
                check(click(h, player, pos, Direction.SOUTH, front(pos, -0.06, 0.3), ItemStack.EMPTY, false) == InteractionResult.SUCCESS, "The bread pointed at was not taken");
                check(oven.getItem(4).isEmpty() && player.getInventory().countItem(bread) == 1, "Place 4 holds " + oven.getItem(4) + ", the player has " + player.getInventory().countItem(bread));
                check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.6), ItemStack.EMPTY, true) == InteractionResult.SUCCESS, "Sneaking took nothing");
                check(oven.isEmpty() && player.getInventory().countItem(bread) == 6, "After taking all: the player has " + player.getInventory().countItem(bread));
            }
        });
    }

    /** Bakeries saved a place's progress under one name and read it under another; the progress is what the client draws. */
    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void ovenKeepsItsProgressWhenLoaded(GameTestHelper h) {
        h.setBlock(AT, block("bakeries:oven").defaultBlockState());
        OvenBlockEntity oven = (OvenBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(AT));
        oven.cooking_times[2] = 77;
        oven.max_cooking_times[2] = 200;
        oven.setTemperature(225);
        // Copies: an int array tag holds the very array it was given, so clearing the oven's would clear the tag's.
        CompoundTag saved = oven.saveWithoutMetadata(h.getLevel().registryAccess()).copy();
        CompoundTag sent = oven.getUpdateTag(h.getLevel().registryAccess()).copy();
        for (CompoundTag tag : new CompoundTag[] {saved, sent}) {
            oven.cooking_times[2] = 0;
            oven.max_cooking_times[2] = 0;
            oven.loadWithComponents(tag, h.getLevel().registryAccess());
            check(oven.cooking_times[2] == 77 && oven.max_cooking_times[2] == 200 && oven.getTemperature() == 225,
                    "Loaded: " + oven.cooking_times[2] + " of " + oven.max_cooking_times[2] + " at " + oven.getTemperature() + "°");
        }
        h.succeed();
    }

    // ---------------------------------------------------------------- fermentation box
    @GameTest(templateNamespace = NS, template = EMPTY, timeoutTicks = 600)
    public static void fermentationBoxFermentsForTheSetTime(GameTestHelper h) {
        h.setBlock(AT, block("bakeries:fermentation_box").defaultBlockState());
        BlockPos pos = h.absolutePos(AT);
        FermentationBoxBlockEntity box = (FermentationBoxBlockEntity) h.getLevel().getBlockEntity(pos);
        ServerPlayer player = player(h);
        Item dough = item("bakeries:sweet_dough"), fermented = item("bakeries:sweet_dough_fermentation");
        // A new box stands at the default once it has ticked; the knob (Bakeries' packet ends in these calls) stops at
        // the least time that ferments. The day's perfect time is put where 430 is in its range.
        box.setPerfectTime(500);
        FermentationOpenKitchen.serverTick(h.getLevel(), pos, box);
        check(box.getFermentationMaxTime() == FermentationOpenKitchen.DEFAULT_TIME, "A new box is set to " + box.getFermentationMaxTime());
        check(FermentationOpenKitchen.inWindow(box), "600 is not in the range around 500");
        box.subFermentationMaxTime(box, 175);
        FermentationOpenKitchen.serverTick(h.getLevel(), pos, box);
        check(box.getFermentationMaxTime() == FermentationOpenKitchen.MIN_TIME, "Turned all the way down the box is set to " + box.getFermentationMaxTime());
        // The strip of knobs takes no dough: a click there opens the door. Open, a stick does nothing; sneaking, the dough
        // in hand fills the free places.
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.9), new ItemStack(dough), false) == InteractionResult.SUCCESS && box.isEmpty() && Shelves.isOpen(box), "A click on the knobs should open the door and put nothing in");
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.6), new ItemStack(Items.STICK), false) == InteractionResult.PASS, "A stick on an empty box did something (its screen?)");
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.6), new ItemStack(dough, 2), true) == InteractionResult.SUCCESS, "Dough was not taken");
        check(box.getItem(0).is(dough) && box.getItem(1).is(dough) && box.getItem(2).isEmpty(), "Two dough: " + box.getItem(0) + ", " + box.getItem(1) + ", " + box.getItem(2));
        IItemHandler pipe = pipe(h, pos, Direction.DOWN);
        check(pipe instanceof FermentationOpenKitchen.Items, "Pipes see " + pipe);
        check(pipe.extractItem(0, 1, true).isEmpty(), "A pipe can take rising dough out");
        check(pipe.insertItem(2, new ItemStack(dough), true).isEmpty() != OpenKitchenMod.packagesOnly() && !pipe.insertItem(2, new ItemStack(fermented), true).isEmpty(), "A pipe should bring dough (without Create) and nothing else");
        // Most of the 430 ticks are skipped. The first place turns with the time in the day's range; then the day's
        // range moves away (as it does at midnight) and the second place turns without the mark.
        for (int i = 0; i < 5; i++) FermentationOpenKitchen.serverTick(h.getLevel(), pos, box);
        check(box.getFermentationTime()[0] == 0, "Fermenting with the door open: " + box.getFermentationTime()[0]);
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.9), ItemStack.EMPTY, false) == InteractionResult.SUCCESS && !Shelves.isOpen(box), "A click on the knobs did not shut the door");
        box.getFermentationTime()[0] = 400;
        box.getFermentationTime()[1] = 380;
        boolean[] first = {false};
        h.succeedWhen(() -> {
            if (!first[0]) {
                if (!box.getItem(0).is(fermented)) throw new GameTestAssertException("Still rising: " + box.getFermentationTime()[0]);
                first[0] = true;
                check(FermentationOpenKitchen.perfect(box.getItem(0)), "Set in the day's range, not marked perfect: " + box.getItem(0));
                check(box.getItem(1).is(dough), "The second place turned with the first: " + box.getItem(1));
                check(!pipe.extractItem(0, 1, true).isEmpty() && pipe.extractItem(1, 1, true).isEmpty(), "A pipe should take the fermented dough and leave the rising one");
                box.setPerfectTime(700);
                check(!FermentationOpenKitchen.inWindow(box), "430 is in the range around 700");
            }
            if (!box.getItem(1).is(fermented)) throw new GameTestAssertException("Second still rising: " + box.getFermentationTime()[1]);
            check(!FermentationOpenKitchen.perfect(box.getItem(1)), "Set outside the day's range, marked perfect: " + box.getItem(1));
            // It does not go over: the first is still perfect. The door is shut: one click opens it, the next takes what
            // is pointed at, the upper shelf's left place.
            check(click(h, player, pos, Direction.SOUTH, front(pos, -0.225, 0.6), ItemStack.EMPTY, false) == InteractionResult.SUCCESS && Shelves.isOpen(box) && !box.getItem(0).isEmpty(), "A click on the shut box should open it and take nothing");
            check(click(h, player, pos, Direction.SOUTH, front(pos, -0.225, 0.6), ItemStack.EMPTY, false) == InteractionResult.SUCCESS, "The dough pointed at was not taken");
            ItemStack got = player.getInventory().getItem(0);
            check(box.getItem(0).isEmpty() && got.is(fermented) && FermentationOpenKitchen.perfect(got), "Taken: " + got);
        });
    }

    // ---------------------------------------------------------------- blender
    @GameTest(templateNamespace = NS, template = EMPTY, timeoutTicks = 400)
    public static void blenderTakesIngredientsByHandAndRemembersTheRecipe(GameTestHelper h) {
        h.setBlock(AT, block("bakeries:blender").defaultBlockState());
        BlockPos pos = h.absolutePos(AT);
        BlenderBlockEntity blender = (BlenderBlockEntity) h.getLevel().getBlockEntity(pos);
        ServerPlayer player = player(h);
        // One bottle of cream alone is butter.
        Item cream = item("bakeries:bottle_cream"), butter = item("bakeries:butter_cube");
        // The arm is down: the first click on the bowl only lifts it. Up, a stick does nothing (and no screen opens).
        ItemStack stack = new ItemStack(cream, 2);
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.2), stack, false) == InteractionResult.SUCCESS && Shelves.isOpen(blender) && stack.getCount() == 2, "A click on the blender with its arm down should lift the arm and no more");
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.2), new ItemStack(Items.STICK), false) == InteractionResult.PASS, "A stick on an empty blender did something (its screen?)");
        IItemHandler pipe = pipe(h, pos, Direction.UP);
        check(!pipe.insertItem(0, new ItemStack(cream), true).isEmpty(), "A blender that was shown no recipe takes cream from a pipe");
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.2), stack, false) == InteractionResult.SUCCESS, "Cream was not taken");
        check(blender.getInventory().getStackInSlot(0).is(cream) && stack.getCount() == 1, "One cream into the bowl: " + blender.getInventory().getStackInSlot(0) + ", in hand " + stack.getCount());
        check(blender.getFiltrationinventory().getStackInSlot(0).is(cream), "The recipe in the bowl was not remembered: " + blender.getFiltrationinventory().getStackInSlot(0));
        // It does not run while the arm is up; a click on the arm (the top of the machine) lowers it.
        h.runAfterDelay(10, () -> {
            check(blender.cookingTotalTime == 0, "Running with the arm up: " + blender.cookingTotalTime);
            check(click(h, player, pos, Direction.UP, top(pos), ItemStack.EMPTY, false) == InteractionResult.SUCCESS && !Shelves.isOpen(blender), "A click on the arm did not lower it");
        });
        boolean[] made = {false};
        h.succeedWhen(() -> {
            if (made[0]) return;
            if (!blender.getInventory().getStackInSlot(BlenderOpenKitchen.OUTPUT).is(butter)) throw new GameTestAssertException("Still running: " + blender.cookingTotalTime);
            made[0] = true;
            check(pipe.insertItem(0, new ItemStack(cream), true).isEmpty() != OpenKitchenMod.packagesOnly(), "A pipe should bring cream for the remembered recipe (without Create)");
            check(!pipe.insertItem(0, new ItemStack(Items.STICK), true).isEmpty(), "A pipe can bring a stick");
            check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.2), ItemStack.EMPTY, false) == InteractionResult.SUCCESS && Shelves.isOpen(blender) && !blender.getInventory().getStackInSlot(BlenderOpenKitchen.OUTPUT).isEmpty(),
                    "A click on the blender with its arm down should lift the arm and take nothing");
            check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.2), ItemStack.EMPTY, false) == InteractionResult.SUCCESS, "The butter was not taken");
            check(blender.getInventory().getStackInSlot(BlenderOpenKitchen.OUTPUT).isEmpty() && player.getInventory().countItem(butter) == 1, "After taking: the player has " + player.getInventory().countItem(butter));
            // Sneaking with an empty hand on the empty blender forgets the recipe.
            check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.2), ItemStack.EMPTY, true) == InteractionResult.SUCCESS, "Nothing was forgotten");
            check(blender.getFiltrationinventory().getStackInSlot(0).isEmpty() && !pipe.insertItem(0, new ItemStack(cream), true).isEmpty(), "The recipe is still remembered");
        });
    }

    /**
     * Cake batter is two buckets (whipped whites, yolk batter) into a bucket: one of the two buckets the ingredients leave
     * holds it, the other stands on the machine's left. Bakeries wanted a third bucket beside the bowl and threw both out.
     */
    @GameTest(templateNamespace = NS, template = EMPTY, timeoutTicks = 400)
    public static void blenderUsesTheContainersItsIngredientsLeave(GameTestHelper h) {
        h.setBlock(AT, block("bakeries:blender").defaultBlockState());
        BlockPos pos = h.absolutePos(AT);
        BlenderBlockEntity blender = (BlenderBlockEntity) h.getLevel().getBlockEntity(pos);
        ServerPlayer player = player(h);
        Item whites = item("bakeries:foamed_protein_bucket"), yolk = item("bakeries:egg_yolk_paste_bucket"), batter = item("bakeries:cake_paste_bucket");
        check(new ItemStack(whites).getCraftingRemainingItem().is(Items.BUCKET), "Whipped whites leave " + new ItemStack(whites).getCraftingRemainingItem());
        // A click on the side of the upper half is a click on the machine, not on the arm: it lifts the arm once and no more.
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.8), ItemStack.EMPTY, false) == InteractionResult.SUCCESS && Shelves.isOpen(blender), "The arm was not lifted");
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.8), new ItemStack(whites), false) == InteractionResult.SUCCESS && Shelves.isOpen(blender), "A click on the upper half lowered the arm");
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.8), new ItemStack(yolk), false) == InteractionResult.SUCCESS, "The yolk batter was not taken");
        check(blender.getInventory().getStackInSlot(BlenderOpenKitchen.CONTAINER).isEmpty(), "A container stands beside the bowl");
        check(click(h, player, pos, Direction.UP, top(pos), ItemStack.EMPTY, false) == InteractionResult.SUCCESS && !Shelves.isOpen(blender), "A click on the top did not lower the arm");
        h.succeedWhen(() -> {
            if (!blender.getInventory().getStackInSlot(BlenderOpenKitchen.OUTPUT).is(batter)) throw new GameTestAssertException("Still running: " + blender.cookingTotalTime);
            var spare = BlenderOpenKitchen.spare(blender);
            check(spare.size() == 1 && spare.getFirst().is(Items.BUCKET) && spare.getFirst().getCount() == 1, "On the left: " + spare);
            check(blender.getUpdateTag(h.getLevel().registryAccess()).getList("HandsOnSpare", 10).size() == 1, "The containers on the left are not sent to the clients");
            // Arm up, then: what was made, then the spare bucket.
            click(h, player, pos, Direction.UP, top(pos), ItemStack.EMPTY, false);
            click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.2), ItemStack.EMPTY, false);
            click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.2), ItemStack.EMPTY, false);
            check(player.getInventory().countItem(batter) == 1 && player.getInventory().countItem(Items.BUCKET) == 1 && spare.isEmpty(),
                    "Taken: " + player.getInventory().countItem(batter) + " batter, " + player.getInventory().countItem(Items.BUCKET) + " buckets, left " + spare);
        });
    }

    // ---------------------------------------------------------------- cupboard
    static java.util.List<ItemStack> layers(GameTestHelper h, BlockPos pos) {
        if (!(h.getLevel().getBlockEntity(pos) instanceof CakeLayers.Layers layers)) throw new GameTestAssertException("No cake slices at " + pos + ": " + h.getLevel().getBlockState(pos));
        return layers.layers;
    }

    static boolean isBlock(GameTestHelper h, BlockPos pos, String id) { return h.getLevel().getBlockState(pos).is(block(id)); }

    /**
     * Slices go only on a cupboard, two of a kind; a full moka pot soaks them and is emptied; the top one is lifted off
     * to spread cheese cream on the other, and with the cocoa the stack is a tiramisu.
     */
    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void cakeSlicesStackOnACupboardIntoATiramisu(GameTestHelper h) {
        ServerPlayer player = player(h);
        Item cut = item(CakeLayers.CUT), soaked = item(CakeLayers.SOAKED), cheese = item("bakeries:cheese_cream");
        // Not on stone.
        BlockPos stone = h.absolutePos(AT.west(2));
        h.setBlock(AT.west(2), Blocks.STONE.defaultBlockState());
        check(click(h, player, stone, Direction.UP, top(stone), new ItemStack(cut), false) != InteractionResult.SUCCESS && h.getLevel().getBlockState(stone.above()).isAir(), "A slice went onto stone");
        h.setBlock(AT, block("bakeries:cupboard").defaultBlockState());
        BlockPos cupboard = h.absolutePos(AT), above = cupboard.above();
        ItemStack slices = new ItemStack(cut, 3);
        check(click(h, player, cupboard, Direction.UP, top(cupboard), slices, false) == InteractionResult.SUCCESS && layers(h, above).size() == 1 && slices.getCount() == 2, "One slice at a click onto the cupboard");
        check(click(h, player, above, Direction.UP, top(above), slices, false) == InteractionResult.SUCCESS && layers(h, above).size() == 2, "A second slice on the first");
        check(click(h, player, above, Direction.UP, top(above), slices, false) != InteractionResult.SUCCESS && layers(h, above).size() == 2 && slices.getCount() == 1, "A third slice went on");
        check(click(h, player, above, Direction.UP, top(above), new ItemStack(item("bakeries:foamed_cream")), false) != InteractionResult.SUCCESS, "Cream went onto two bare slices");
        // Coffee soaks both; the pot is emptied.
        check(click(h, player, above, Direction.UP, top(above), new ItemStack(item(CakeLayers.FULL_POT)), false) == InteractionResult.SUCCESS, "The coffee was not poured");
        check(player.getMainHandItem().is(item("bakeries:moka_pot")), "The pot in hand: " + player.getMainHandItem());
        check(layers(h, above).stream().allMatch(layer -> layer.is(soaked)), "Soaked: " + layers(h, above));
        // Lift the top one off, spread the bottom one, put it back, spread, dust: a tiramisu.
        check(click(h, player, above, Direction.UP, top(above), ItemStack.EMPTY, false) == InteractionResult.SUCCESS && layers(h, above).size() == 1 && player.getInventory().countItem(soaked) == 1, "The top slice was not lifted off");
        check(click(h, player, above, Direction.UP, top(above), new ItemStack(item("bakeries:cocoa_powder")), false) != InteractionResult.SUCCESS, "Cocoa went straight onto a slice");
        check(click(h, player, above, Direction.UP, top(above), new ItemStack(cheese, 2), true) == InteractionResult.SUCCESS && layers(h, above).size() == 2, "Sneaking, one cheese cream should go on (the next step is a slice)");
        check(click(h, player, above, Direction.UP, top(above), new ItemStack(soaked), false) == InteractionResult.SUCCESS, "The soaked slice did not go back on");
        check(click(h, player, above, Direction.UP, top(above), new ItemStack(cheese), false) == InteractionResult.SUCCESS && layers(h, above).size() == 4, "Second cheese cream");
        CompoundTag sent = h.getLevel().getBlockEntity(above).getUpdateTag(h.getLevel().registryAccess());
        check(sent.getList("Layers", 10).size() == 4, "The layers are not sent to the clients: " + sent);
        check(click(h, player, above, Direction.UP, top(above), new ItemStack(item("bakeries:cocoa_powder")), false) == InteractionResult.SUCCESS, "The cocoa did not go on");
        check(isBlock(h, above, "bakeries:tiramisu"), "Not a tiramisu: " + h.getLevel().getBlockState(above));
        h.succeed();
    }

    /** A cake base cut on a cupboard, made a cream cake; a slice and taro, taro cakes; the red velvet cake; broken, it drops. */
    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void cakesAreMadeOnACupboard(GameTestHelper h) {
        ServerPlayer player = player(h);
        Item cut = item(CakeLayers.CUT), cream = item("bakeries:foamed_cream");
        for (BlockPos at : new BlockPos[] {AT, AT.east(2), AT.south(2), AT.north(2)}) h.setBlock(at, block("bakeries:cupboard").defaultBlockState());
        // The cake base, cut where it stands: two slices, the knife worn.
        BlockPos above = h.absolutePos(AT.above());
        h.setBlock(AT.above(), block("bakeries:cake_base").defaultBlockState());
        ItemStack knife = new ItemStack(item("bakeries:bread_knife"));
        check(click(h, player, above, Direction.UP, top(above), knife, false) == InteractionResult.SUCCESS && layers(h, above).size() == 2 && knife.getDamageValue() == 1, "The cake base was not cut on the cupboard");
        check(click(h, player, above, Direction.UP, top(above), ItemStack.EMPTY, false) == InteractionResult.SUCCESS && layers(h, above).size() == 1, "The top slice was not lifted off");
        for (ItemStack next : new ItemStack[] {new ItemStack(cream), new ItemStack(cut), new ItemStack(cream)})
            check(click(h, player, above, Direction.UP, top(above), next, false) == InteractionResult.SUCCESS, "Did not go on: " + next + " onto " + layers(h, above));
        check(click(h, player, above, Direction.UP, top(above), new ItemStack(Items.SWEET_BERRIES), false) == InteractionResult.SUCCESS && isBlock(h, above, "bakeries:cream_cake"), "Not a cream cake: " + h.getLevel().getBlockState(above));
        // A slice and mashed taro: two taro cakes.
        BlockPos taro = h.absolutePos(AT.east(2));
        click(h, player, taro, Direction.UP, top(taro), new ItemStack(cut), false);
        check(click(h, player, taro.above(), Direction.UP, top(taro.above()), new ItemStack(item("bakeries:mashed_taro")), false) == InteractionResult.SUCCESS && isBlock(h, taro.above(), "bakeries:taro_cake"), "Not taro cake: " + h.getLevel().getBlockState(taro.above()));
        check(h.getLevel().getBlockState(taro.above()).toString().contains("pile=2"), "Not two taro cakes: " + h.getLevel().getBlockState(taro.above()));
        // The red velvet cake base and cheese cream.
        BlockPos velvet = h.absolutePos(AT.south(2).above());
        h.setBlock(AT.south(2).above(), block("bakeries:red_velvet_cake_base").defaultBlockState());
        check(click(h, player, velvet, Direction.UP, top(velvet), new ItemStack(item("bakeries:cheese_cream")), false) == InteractionResult.SUCCESS && isBlock(h, velvet, "bakeries:red_velvet_cake"), "Not a red velvet cake");
        // On stone the knife is Bakeries' own: no slices block.
        h.setBlock(AT.west(2), Blocks.STONE.defaultBlockState());
        h.setBlock(AT.west(2).above(), block("bakeries:cake_base").defaultBlockState());
        BlockPos onStone = h.absolutePos(AT.west(2).above());
        click(h, player, onStone, Direction.UP, top(onStone), new ItemStack(item("bakeries:bread_knife")), false);
        check(!h.getLevel().getBlockState(onStone).is(OpenKitchenBlocks.CAKE_LAYERS.get()), "Slices block on stone");
        // A cupboard broken under a slice: the slice drops.
        BlockPos last = h.absolutePos(AT.north(2));
        click(h, player, last, Direction.UP, top(last), new ItemStack(cut), false);
        h.setBlock(AT.north(2), Blocks.AIR.defaultBlockState());
        check(h.getLevel().getBlockState(last.above()).isAir(), "The slice outlived its cupboard");
        h.assertItemEntityPresent(cut, AT.north(2).above(), 2.0);
        h.succeed();
    }

    /** Moulds are filled on a cupboard: batter poured (the bucket emptied at once), three doughs laid in; turned out by hand. */
    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void mouldsAreFilledOnACupboard(GameTestHelper h) {
        ServerPlayer player = player(h);
        Item batter = item("bakeries:cake_paste_bucket"), dough = item("bakeries:round_bread_dough");
        h.setBlock(AT, block("bakeries:cupboard").defaultBlockState());
        BlockPos above = h.absolutePos(AT.above());
        h.setBlock(AT.above(), block("bakeries:mould_two").defaultBlockState());
        check(click(h, player, above, Direction.UP, top(above), new ItemStack(batter), false) == InteractionResult.SUCCESS && h.getLevel().getBlockState(above).is(OpenKitchenBlocks.FILLING_MOULD.get()), "The batter was not poured");
        check(player.getMainHandItem().is(Items.BUCKET), "In hand after pouring: " + player.getMainHandItem());
        check(click(h, player, above, Direction.UP, top(above), ItemStack.EMPTY, false) == InteractionResult.SUCCESS && h.getLevel().getBlockState(above).isAir()
                && player.getInventory().countItem(item("bakeries:mould_cake_paste")) == 1, "The filled mould was not turned out");
        // The toast mould: sneaking, three of four doughs go in; one out again, and back; then turned out.
        h.setBlock(AT.above(), block("bakeries:mould").defaultBlockState());
        ItemStack doughs = new ItemStack(dough, 4);
        check(click(h, player, above, Direction.UP, top(above), doughs, true) == InteractionResult.SUCCESS && doughs.getCount() == 1, "Sneaking, three doughs should go in: " + doughs.getCount() + " left");
        check(h.getLevel().getBlockEntity(above) instanceof FillingMould.Contents contents && contents.contents.size() == 3, "Three doughs in the mould");
        check(click(h, player, above, Direction.UP, top(above), ItemStack.EMPTY, false) == InteractionResult.SUCCESS && player.getInventory().countItem(item("bakeries:mould_toast_dough")) == 1, "The toast dough was not turned out");
        // One dough in and out again: Bakeries' empty mould is back.
        h.setBlock(AT.above(), block("bakeries:mould").defaultBlockState());
        click(h, player, above, Direction.UP, top(above), new ItemStack(dough), false);
        check(click(h, player, above, Direction.UP, top(above), ItemStack.EMPTY, false) == InteractionResult.SUCCESS && isBlock(h, above, "bakeries:mould"), "Not an empty mould again: " + h.getLevel().getBlockState(above));
        // On stone a mould takes no batter (Bakeries' own click picks the mould up instead).
        h.setBlock(AT.west(2), Blocks.STONE.defaultBlockState());
        h.setBlock(AT.west(2).above(), block("bakeries:mould_two").defaultBlockState());
        BlockPos onStone = h.absolutePos(AT.west(2).above());
        click(h, player, onStone, Direction.UP, top(onStone), new ItemStack(batter), false);
        check(!h.getLevel().getBlockState(onStone).is(OpenKitchenBlocks.FILLING_MOULD.get()) && player.getMainHandItem().is(batter), "A mould on stone was filled");
        h.succeed();
    }

    /** What lay on the old hidden top of a cupboard comes back with the next right click there. */
    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void theOldTopIsGivenBack(GameTestHelper h) {
        h.setBlock(AT, block("bakeries:cupboard").defaultBlockState());
        BlockPos pos = h.absolutePos(AT);
        CupboardBlockEntity cupboard = (CupboardBlockEntity) h.getLevel().getBlockEntity(pos);
        WorktopOpenKitchen.top(cupboard).add(new ItemStack(Items.APPLE, 2));
        CompoundTag saved = cupboard.saveWithoutMetadata(h.getLevel().registryAccess());
        WorktopOpenKitchen.top(cupboard).clear();
        cupboard.loadWithComponents(saved, h.getLevel().registryAccess());
        ServerPlayer player = player(h);
        check(click(h, player, pos, Direction.UP, top(pos), ItemStack.EMPTY, false) == InteractionResult.SUCCESS && player.getInventory().countItem(Items.APPLE) == 2
                && WorktopOpenKitchen.top(cupboard).isEmpty(), "The old top was not given back");
        h.succeed();
    }

    /**
     * Whipped whites stay in the bowl, the yolk batter is made beside them, and the two are cake batter, put out into the
     * bucket the milk... no: into a bucket standing on the left. No bucket appears from nowhere: the only one is the one
     * put on the left by hand. Bottled milk makes bottled cream in its own bottle, with no bottle left over.
     */
    @GameTest(templateNamespace = NS, template = EMPTY, timeoutTicks = 800)
    public static void blenderKeepsWhitesAndYolkBatterInTheBowl(GameTestHelper h) {
        h.setBlock(AT, block("bakeries:blender").defaultBlockState());
        BlockPos pos = h.absolutePos(AT);
        BlenderBlockEntity blender = (BlenderBlockEntity) h.getLevel().getBlockEntity(pos);
        ServerPlayer player = player(h);
        Item whites = item("bakeries:foamed_protein_bucket"), yolkBatter = item("bakeries:egg_yolk_paste_bucket"), batter = item("bakeries:cake_paste_bucket");
        var items = blender.getInventory();
        var spare = BlenderOpenKitchen.spare(blender);
        click(h, player, pos, Direction.UP, top(pos), ItemStack.EMPTY, false);
        for (String id : new String[] {"bakeries:raw_protein", "bakeries:raw_protein", "minecraft:sugar", "minecraft:sugar"})
            check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.2), new ItemStack(item(id)), false) == InteractionResult.SUCCESS, "Not into the bowl: " + id);
        click(h, player, pos, Direction.UP, top(pos), ItemStack.EMPTY, false);
        int[] stage = {0};
        h.succeedWhen(() -> {
            if (stage[0] == 0) {
                if (!items.getStackInSlot(0).is(whites) && !items.getStackInSlot(1).is(whites) && !items.getStackInSlot(2).is(whites) && !items.getStackInSlot(3).is(whites))
                    throw new GameTestAssertException("Whites not made yet: " + blender.cookingTotalTime);
                stage[0] = 1;
                check(items.getStackInSlot(BlenderOpenKitchen.OUTPUT).isEmpty() && spare.isEmpty(), "The whites went out, or left something: " + items.getStackInSlot(BlenderOpenKitchen.OUTPUT) + " " + spare);
                // An empty hand does not take them out.
                click(h, player, pos, Direction.UP, top(pos), ItemStack.EMPTY, false);
                check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.2), ItemStack.EMPTY, false) == InteractionResult.PASS && player.getInventory().countItem(whites) == 0, "The whites came out into a hand");
                for (String id : new String[] {"bakeries:raw_egg_yolk", "bakeries:raw_egg_yolk", "bakeries:whole_wheat_flour", "bakeries:whole_wheat_flour", "bakeries:bottle_milk"})
                    check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.2), new ItemStack(item(id)), false) == InteractionResult.SUCCESS, "Not into the bowl: " + id);
                // The cake batter's bucket: one, on the left (as an ingredient's bucket would be).
                spare.add(new ItemStack(Items.BUCKET));
                click(h, player, pos, Direction.UP, top(pos), ItemStack.EMPTY, false);
            }
            if (!items.getStackInSlot(BlenderOpenKitchen.OUTPUT).is(batter)) throw new GameTestAssertException("No cake batter yet: " + blender.cookingTotalTime);
            for (int slot = 0; slot < BlenderOpenKitchen.INPUTS; slot++) check(items.getStackInSlot(slot).isEmpty(), "Left in the bowl: " + items.getStackInSlot(slot));
            // The milk's bottle is on the left; the bucket from there holds the batter; nothing else.
            check(spare.size() == 1 && spare.getFirst().is(Items.GLASS_BOTTLE) && spare.getFirst().getCount() == 1, "On the left: " + spare);
        });
    }

    /** Bottled milk to bottled cream in its own bottle; and what is kept in the bowl comes out into a bucket, or is spilt. */
    @GameTest(templateNamespace = NS, template = EMPTY, timeoutTicks = 400)
    public static void blenderLeavesNoBottleOverAndScoops(GameTestHelper h) {
        h.setBlock(AT, block("bakeries:blender").defaultBlockState());
        BlockPos pos = h.absolutePos(AT);
        BlenderBlockEntity blender = (BlenderBlockEntity) h.getLevel().getBlockEntity(pos);
        ServerPlayer player = player(h);
        var items = blender.getInventory();
        var spare = BlenderOpenKitchen.spare(blender);
        // Kept whites: scooped out sneaking with a bucket, not taken by hand.
        items.setStackInSlot(4, BlenderOpenKitchen.keptInBowl(new ItemStack(item("bakeries:foamed_protein_bucket"))));
        click(h, player, pos, Direction.UP, top(pos), ItemStack.EMPTY, false);
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.2), new ItemStack(Items.BUCKET), true) == InteractionResult.SUCCESS && items.getStackInSlot(4).isEmpty(), "The whites were not scooped out");
        ItemStack scooped = player.getMainHandItem();
        check(scooped.is(item("bakeries:foamed_protein_bucket")) && !scooped.has(net.minecraft.core.component.DataComponents.CUSTOM_DATA), "Scooped: " + scooped);
        // Bottled milk: cream in its own bottle, none left over.
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.2), new ItemStack(item("bakeries:bottle_milk")), false) == InteractionResult.SUCCESS, "The milk did not go in");
        click(h, player, pos, Direction.UP, top(pos), ItemStack.EMPTY, false);
        h.succeedWhen(() -> {
            if (!items.getStackInSlot(BlenderOpenKitchen.OUTPUT).is(item("bakeries:bottle_cream"))) throw new GameTestAssertException("No cream yet: " + blender.cookingTotalTime);
            check(spare.isEmpty() && items.getStackInSlot(BlenderOpenKitchen.CONTAINER).isEmpty(), "Left over: " + spare + ", beside " + items.getStackInSlot(BlenderOpenKitchen.CONTAINER));
            // Broken with whites kept in it: they are spilt, not dropped as a bucket of whites.
            items.setStackInSlot(0, BlenderOpenKitchen.keptInBowl(new ItemStack(item("bakeries:foamed_protein_bucket"))));
            h.setBlock(AT, Blocks.AIR.defaultBlockState());
            h.assertItemEntityNotPresent(item("bakeries:foamed_protein_bucket"), AT, 3.0);
        });
    }

    /**
     * What is kept in the bowl comes out into an empty bucket standing by the machine (2026-12-06, author: whites made
     * with a bucket beside the bowl could not be taken): by hand with the one beside the bowl, by pipe with one on the left.
     */
    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void blenderLadlesWhatItKeepsIntoABucketByIt(GameTestHelper h) {
        h.setBlock(AT, block("bakeries:blender").defaultBlockState());
        BlockPos pos = h.absolutePos(AT);
        BlenderBlockEntity blender = (BlenderBlockEntity) h.getLevel().getBlockEntity(pos);
        ServerPlayer player = player(h);
        var items = blender.getInventory();
        var spare = BlenderOpenKitchen.spare(blender);
        Item whites = item("bakeries:foamed_protein_bucket"), yolk = item("bakeries:egg_yolk_paste_bucket");
        items.setStackInSlot(4, BlenderOpenKitchen.keptInBowl(new ItemStack(whites)));
        click(h, player, pos, Direction.UP, top(pos), ItemStack.EMPTY, false);
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.2), ItemStack.EMPTY, false) == InteractionResult.PASS && !items.getStackInSlot(4).isEmpty(), "Whites taken with no bucket anywhere");
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.2), new ItemStack(Items.BUCKET), false) == InteractionResult.SUCCESS && items.getStackInSlot(BlenderOpenKitchen.CONTAINER).is(Items.BUCKET),
                "The bucket did not go beside the bowl: " + items.getStackInSlot(BlenderOpenKitchen.CONTAINER));
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.2), ItemStack.EMPTY, false) == InteractionResult.SUCCESS && items.getStackInSlot(4).isEmpty() && items.getStackInSlot(BlenderOpenKitchen.CONTAINER).isEmpty(),
                "An empty hand did not take the whites in the bucket beside the bowl: " + items.getStackInSlot(4) + ", beside " + items.getStackInSlot(BlenderOpenKitchen.CONTAINER));
        int found = player.getInventory().findSlotMatchingItem(new ItemStack(whites));
        check(found >= 0 && player.getInventory().countItem(whites) == 1 && player.getInventory().countItem(Items.BUCKET) == 0, "The player has " + player.getInventory().countItem(whites) + " whites and " + player.getInventory().countItem(Items.BUCKET) + " buckets");
        // By pipe (the place for what was made, wherever the handler has it), with the bucket on the left.
        items.setStackInSlot(2, BlenderOpenKitchen.keptInBowl(new ItemStack(yolk)));
        IItemHandler pipe = pipe(h, pos, Direction.DOWN);
        int made = pipe instanceof BlenderOpenKitchen.Out ? 0 : BlenderOpenKitchen.OUTPUT;
        check(pipe.getStackInSlot(made).isEmpty() && pipe.extractItem(made, 1, false).isEmpty() && !items.getStackInSlot(2).isEmpty(), "A pipe takes yolk batter with no bucket anywhere");
        spare.add(new ItemStack(Items.BUCKET));
        check(pipe.getStackInSlot(made).is(yolk) && pipe.extractItem(made, 1, true).is(yolk) && !items.getStackInSlot(2).isEmpty() && spare.size() == 1, "Asking a pipe changed something: " + items.getStackInSlot(2) + " " + spare);
        ItemStack piped = pipe.extractItem(made, 1, false);
        check(piped.is(yolk) && piped.getCount() == 1 && !piped.has(net.minecraft.core.component.DataComponents.CUSTOM_DATA) && items.getStackInSlot(2).isEmpty() && spare.isEmpty(), "By pipe: " + piped + ", in the bowl " + items.getStackInSlot(2) + ", on the left " + spare);
        h.succeed();
    }

    /** The top of a cupboard does not open it (2026-12-06, author); its sides do, and a block is set down on it. */
    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void cupboardTopDoesNotOpenIt(GameTestHelper h) {
        h.setBlock(AT, block("bakeries:cupboard").defaultBlockState());
        BlockPos pos = h.absolutePos(AT);
        ServerPlayer player = player(h);
        check(click(h, player, pos, Direction.UP, top(pos), ItemStack.EMPTY, false) == InteractionResult.PASS && player.containerMenu == player.inventoryMenu, "An empty hand on the top of a cupboard did something (its screen?)");
        check(click(h, player, pos, Direction.SOUTH, front(pos, 0, 0.5), ItemStack.EMPTY, false) == InteractionResult.CONSUME, "A side of the cupboard no longer opens it");
        if (player.containerMenu != player.inventoryMenu) player.doCloseContainer();
        check(click(h, player, pos, Direction.UP, top(pos), new ItemStack(Items.STONE), false).consumesAction() && h.getLevel().getBlockState(pos.above()).is(Blocks.STONE),
                "A block in the hand was not set down on the cupboard: " + h.getLevel().getBlockState(pos.above()));
        h.succeed();
    }

    // ---------------------------------------------------------------- dough crafting table
    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void doughTableDividesDoughOnItsBoard(GameTestHelper h) {
        h.setBlock(AT, block("bakeries:dough_crafting_table").defaultBlockState());
        BlockPos pos = h.absolutePos(AT);
        var level = h.getLevel();
        DoughCraftingTableBlockEntity table = (DoughCraftingTableBlockEntity) level.getBlockEntity(pos);
        DoughTableOpenKitchen.Board board = DoughTableOpenKitchen.board(table);
        ServerPlayer player = player(h);
        // With Bakeries' fermentation on (its default) the table takes fermented dough; the dough as mixed has no shapes.
        Item dough = item("bakeries:sweet_dough_fermentation");
        check(!DoughTableOpenKitchen.isDough(level, new ItemStack(item("bakeries:sweet_dough"))), "Unfermented sweet dough has shapes: is Bakeries' fermentationGameplay off?");
        check(click(h, player, pos, Direction.UP, top(pos), new ItemStack(Items.STICK), false) == InteractionResult.PASS, "A stick on an empty board did something (its screen?)");
        check(click(h, player, pos, Direction.UP, top(pos), new ItemStack(dough, 3), false) == InteractionResult.SUCCESS, "Dough was not taken");
        check(DoughTableOpenKitchen.board(table).openKitchen$dough().getCount() == 1, "A click put " + DoughTableOpenKitchen.board(table).openKitchen$dough() + " on the board, not one");
        // The two left in the hand (hotbar slot 8) go on together when sneaking.
        check(click(h, player, pos, Direction.UP, top(pos), player.getInventory().getItem(8), true) == InteractionResult.SUCCESS, "The rest of the stack was not taken");
        check(board.openKitchen$dough().is(dough) && board.openKitchen$dough().getCount() == 3 && player.getMainHandItem().isEmpty(), "Three dough onto the board: " + board.openKitchen$dough());
        // Fermented sweet dough has two shapes; the wheel goes shape, shape, whole, and round again.
        var shapes = DoughTableOpenKitchen.shapes(level, board.openKitchen$dough());
        check(shapes.size() == 2, "Fermented sweet dough has " + shapes.size() + " shapes");
        ItemStack first = DoughTableOpenKitchen.pieces(level, board);
        check(!first.isEmpty() && first.getCount() > 1, "The first shape gives " + first);
        DoughTableOpenKitchen.cycle(table, 1);
        ItemStack second = DoughTableOpenKitchen.pieces(level, board);
        check(!second.isEmpty() && !second.is(first.getItem()), "The second shape gives " + second);
        DoughTableOpenKitchen.cycle(table, 1);
        check(DoughTableOpenKitchen.pieces(level, board).isEmpty() && DoughTableOpenKitchen.WHOLE.equals(board.openKitchen$choice()), "The third step leaves the dough whole: " + board.openKitchen$choice());
        DoughTableOpenKitchen.cycle(table, 1);
        check(DoughTableOpenKitchen.pieces(level, board).is(first.getItem()), "The wheel does not come round");
        DoughTableOpenKitchen.cycle(table, 1);
        // By hand: one dough's pieces.
        check(click(h, player, pos, Direction.UP, top(pos), ItemStack.EMPTY, false) == InteractionResult.SUCCESS, "The pieces were not taken");
        check(player.getInventory().countItem(second.getItem()) == second.getCount() && board.openKitchen$dough().getCount() == 2,
                "One dough cut: the player has " + player.getInventory().countItem(second.getItem()) + ", " + board.openKitchen$dough().getCount() + " dough left");
        // Saved and sent to the clients with the table.
        CompoundTag sent = table.getUpdateTag(level.registryAccess());
        check(table.getUpdatePacket() != null && sent.getCompound("HandsOn").contains("Dough"), "The board is not sent to the clients: " + sent);
        board.openKitchen$dough(ItemStack.EMPTY);
        table.loadWithComponents(table.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        check(board.openKitchen$dough().isEmpty(), "An empty board was saved as " + board.openKitchen$dough());
        table.loadWithComponents(sent, level.registryAccess());
        check(board.openKitchen$dough().getCount() == 2 && DoughTableOpenKitchen.pieces(level, board).is(second.getItem()), "Loaded: " + board.openKitchen$dough() + ", " + board.openKitchen$choice());
        // By pipe: dough in from above, pieces out from below; the sides are not the board.
        IItemHandler in = pipe(h, pos, Direction.UP), out = pipe(h, pos, Direction.DOWN), side = pipe(h, pos, Direction.NORTH);
        if (OpenKitchenMod.packagesOnly()) {
            check(out instanceof DoughTableOpenKitchen.Out && !in.insertItem(0, new ItemStack(dough), true).isEmpty(), "Pipes see " + in + ", " + out + ", " + side);
            check(DoughTableOpenKitchen.unpack(table, java.util.List.of(new ItemStack(dough)), false) && board.openKitchen$dough().getCount() == 3, "A package brought dough: " + board.openKitchen$dough());
        } else {
            check(in instanceof DoughTableOpenKitchen.In && out instanceof DoughTableOpenKitchen.Out && !(side instanceof DoughTableOpenKitchen.In) && !(side instanceof DoughTableOpenKitchen.Out), "Pipes see " + in + ", " + out + ", " + side);
            check(in.insertItem(0, new ItemStack(dough), false).isEmpty() && board.openKitchen$dough().getCount() == 3, "A pipe brought dough: " + board.openKitchen$dough());
            check(!in.insertItem(0, new ItemStack(Items.STICK), true).isEmpty() && in.extractItem(0, 1, true).isEmpty(), "The top takes a stick or gives dough back");
        }
        ItemStack one = out.extractItem(0, 1, false);
        check(one.is(second.getItem()) && one.getCount() == 1 && board.openKitchen$dough().getCount() == 2 && board.openKitchen$pieces().getCount() == second.getCount() - 1,
                "One piece by pipe: " + one + ", " + board.openKitchen$dough().getCount() + " dough, " + board.openKitchen$pieces() + " cut");
        ItemStack rest = out.extractItem(0, 64, false);
        check(rest.getCount() == second.getCount() - 1 && board.openKitchen$pieces().isEmpty() && board.openKitchen$dough().getCount() == 2, "The rest of that dough: " + rest);
        // Broken: what lies on the board drops.
        h.setBlock(AT, Blocks.AIR.defaultBlockState());
        h.assertItemEntityPresent(dough, AT, 2.0);
        h.succeed();
    }
}
