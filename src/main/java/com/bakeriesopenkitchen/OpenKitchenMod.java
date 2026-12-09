package com.bakeriesopenkitchen;

import com.mojang.logging.LogUtils;
import com.renyigesai.bakeries.common.blocks.blander.BlenderBlockEntity;
import com.renyigesai.bakeries.common.blocks.dough_crafting_table.DoughCraftingTableBlockEntity;
import com.renyigesai.bakeries.common.blocks.fermentation_box.FermentationBoxBlockEntity;
import com.renyigesai.bakeries.common.blocks.oven.OvenBlockEntity;
import com.renyigesai.bakeries.common.init.BakeriesBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.Logger;

/**
 * 烘焙坊：明厨 (Bakeries: Open Kitchen), written 2026-12-03 for the 云港 pack (author): an addon for Bakeries
 * (Renyigesai, 1.21.1-NeoForge-1.0.7) that makes its four machines with a screen work without one. It needs Bakeries and
 * nothing else; with Create installed the machines are fed by packages and emptied by arms and funnels
 * ({@link #packagesOnly}, compat/CreateCompat).
 * <ul>
 *   <li>Oven and fermentation box ({@link OvenOpenKitchen}, {@link FermentationOpenKitchen}): dough goes onto the shelves and comes
 *   off by right click; what is on the shelf shows how far it is.</li>
 *   <li>Blender ({@link BlenderOpenKitchen}): ingredients are dropped into the bowl one by one.</li>
 *   <li>Dough crafting table ({@link DoughTableOpenKitchen}): dough lies on the board already divided into what it will become;
 *   the scroll wheel picks another shape.</li>
 * </ul>
 * Nothing is written on the screen except the oven's temperature while its knob is looked at (author: as little text as
 * possible). The rules for the player are in the README next to the build.
 */
@Mod(OpenKitchenMod.MOD_ID)
public final class OpenKitchenMod {
    public static final String MOD_ID = "bakeries_open_kitchen";
    /**
     * The mod was called 烘焙坊：动手做 (Bakeries: Hands-On, bakeries_hands_on) until 2026-12-05, when it was renamed because
     * another Bakeries addon already has that name (author). What a world saved under the old id holds is read as ours by
     * the aliases in {@link #alias}: the two blocks, their block entities and Create's arm type. The NBT keys this mod
     * writes into Bakeries' own block entities ("HandsOn", "HandsOnSpare", "HandsOnInBowl", "HandsOnOpen", "HandsOnTop")
     * keep their old names for the same reason.
     */
    public static final String OLD_ID = "bakeries_hands_on";

    /** Makes the old id {@code bakeries_hands_on:<path>} of each of {@code names} stand for ours ({@link #OLD_ID}). */
    public static void alias(net.neoforged.neoforge.registries.DeferredRegister<?> register, String... names) {
        for (String name : names)
            register.addAlias(ResourceLocation.fromNamespaceAndPath(OLD_ID, name), ResourceLocation.fromNamespaceAndPath(MOD_ID, name));
    }
    public static final Logger LOG = LogUtils.getLogger();
    private static final boolean CREATE = ModList.get().isLoaded("create");

    /**
     * 2026-12-03 (author: automation as in Create: Central Kitchen, "只用打包机输入，动力臂/漏斗输出"): with Create
     * installed nothing is put into the four machines through their item handlers (hoppers, funnels, arms); a package
     * that a packager unpacks into one is taken whole or not at all (compat/CreateCompat). Finished things come out through
     * the item handlers as before. Without Create the item handlers take things in as they did.
     */
    public static boolean packagesOnly() { return CREATE; }

    public OpenKitchenMod(IEventBus modBus) {
        modBus.addListener(OpenKitchenMod::payloads);
        // Before Bakeries' own right-click listeners and before the block's use(), which would open the screen.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, OpenKitchenMod::rightClick);
        // The cupboard's top and what stands on it: cake slices, cakes cut and finished there, moulds filled there.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, WorktopOpenKitchen::rightClick);
        OpenKitchenBlocks.register(modBus);
        if (FMLEnvironment.dist == Dist.CLIENT) com.bakeriesopenkitchen.client.OpenKitchenClient.init(modBus);
        // Named in full and only behind this check: the class refers to Create's and must not load without it.
        if (CREATE) com.bakeriesopenkitchen.compat.CreateCompat.init(modBus);
        // Fired only where game tests are enabled (development runs and the GameTest server).
        // -Dcloudy_port.tests.only=A,B (the workspace's play.ps1 test) runs only the named classes; empty: all.
        modBus.addListener((RegisterGameTestsEvent event) -> {
            String only = System.getProperty("cloudy_port.tests.only", "").trim();
            java.util.List<String> named = only.isEmpty() ? java.util.List.of() : java.util.Arrays.asList(only.split("[,\\s]+"));
            java.util.List<String> registered = new java.util.ArrayList<>();
            if (named.isEmpty() || named.contains("OpenKitchenGameTests")) { event.register(OpenKitchenGameTests.class); registered.add("OpenKitchenGameTests"); }
            if (CREATE && (named.isEmpty() || named.contains("CreateCompatGameTests"))) { event.register(CreateCompatGameTests.class); registered.add("CreateCompatGameTests"); }
            LOG.info("GameTest classes registered: {}", registered);
        });
    }

    static void payloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(DoughTableOpenKitchen.Cycle.TYPE, DoughTableOpenKitchen.Cycle.CODEC, DoughTableOpenKitchen.Cycle::handle);
    }

    /**
     * What pipes, hoppers and funnels see. Called in place of Bakeries' own registration (BakeriesEventsMixin): a block
     * entity's first provider wins, and Bakeries' load before ours. The toaster keeps what Bakeries gave it.
     */
    public static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, BakeriesBlocks.Entities.OVEN_BLOCK_ENTITY.get(), (oven, side) -> new OvenOpenKitchen.Items(oven));
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, BakeriesBlocks.Entities.FERMENTATION_BOX_ENTITY.get(), (box, side) -> new FermentationOpenKitchen.Items(box));
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, BakeriesBlocks.Entities.BLENDER_ENTITY.get(),
                (blender, side) -> packagesOnly() ? new BlenderOpenKitchen.Out(blender) : new BlenderOpenKitchen.Piped(blender, blender.getCapabilitieHandler()));
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, BakeriesBlocks.Entities.TOASTER_ENTITY.get(), (toaster, side) -> toaster.getItems());
        // Top: dough onto the board. Bottom: what the board makes of it. The sides stay the table's own 27 slots.
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, BakeriesBlocks.Entities.DOUGH_CRAFTING_TABLE_ENTITY.get(),
                (table, side) -> packagesOnly() ? new DoughTableOpenKitchen.Out(table)
                        : side == Direction.UP ? new DoughTableOpenKitchen.In(table) : side == Direction.DOWN ? new DoughTableOpenKitchen.Out(table) : null);
    }

    /**
     * A right click on one of the four machines never reaches the block (which would open its screen). The exception is
     * the usual one: sneaking with something the machine has no use for places or uses that thing against the block.
     */
    static void rightClick(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockEntity be = level.getBlockEntity(pos);
        // The dough table: only its top is ours, its sides open the cupboard inside as before.
        boolean table = be instanceof DoughCraftingTableBlockEntity;
        if (!(table || be instanceof OvenBlockEntity || be instanceof FermentationBoxBlockEntity || be instanceof BlenderBlockEntity)) return;
        BlockHitResult hit = event.getHitVec();
        if (table && hit.getDirection() != Direction.UP) return;
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();
        if (!player.isSpectator() && player.isSecondaryUseActive() && !held.isEmpty() && !wants(level, be, held)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.PASS);
        if (player.isSpectator() || event.getHand() != InteractionHand.MAIN_HAND) return;
        if (level.isClientSide) { event.setCancellationResult(InteractionResult.SUCCESS); return; }
        InteractionResult result = switch (be) {
            case OvenBlockEntity oven -> OvenOpenKitchen.use(oven, player, held, hit);
            case FermentationBoxBlockEntity box -> FermentationOpenKitchen.use(box, player, held, hit);
            case BlenderBlockEntity blender -> BlenderOpenKitchen.use(blender, player, held, hit);
            case DoughCraftingTableBlockEntity board -> DoughTableOpenKitchen.use(board, player, held);
            default -> InteractionResult.PASS;
        };
        event.setCancellationResult(result);
    }

    static boolean wants(Level level, BlockEntity be, ItemStack held) {
        return switch (be) {
            case OvenBlockEntity oven -> Recipes.OVEN.find(level, held).isPresent();
            case FermentationBoxBlockEntity box -> Recipes.FERMENTATION.find(level, held).isPresent();
            case BlenderBlockEntity blender -> BlenderOpenKitchen.ingredient(level, held) || BlenderOpenKitchen.container(level, held);
            case DoughCraftingTableBlockEntity board -> DoughTableOpenKitchen.isDough(level, held);
            default -> false;
        };
    }
}
