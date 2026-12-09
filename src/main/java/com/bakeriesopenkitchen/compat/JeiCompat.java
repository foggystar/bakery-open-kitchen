package com.bakeriesopenkitchen.compat;

import com.bakeriesopenkitchen.CakeLayers;
import com.bakeriesopenkitchen.FillingMould;
import com.bakeriesopenkitchen.OpenKitchenMod;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import com.renyigesai.bakeries.common.blocks.custom_cake.CakePartData;
import com.renyigesai.bakeries.common.utils.measurer.CakePartMeasurer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 烘焙坊：明厨 in JEI (2026-12-03, author: "给前面的厨台添加 JEI"): what is done on a cupboard's top, so that it is
 * found by looking a thing up. JEI finds this class by its annotation and nothing else loads it; it is the only one here
 * that names JEI's classes.
 * <ul>
 *   <li>Cakes, layer on layer (CakeLayers): the layers as they lie, the first at the bottom, and the cake; with soaking slices in
 *   coffee, cutting a cake base on the cupboard and the red velvet cake.</li>
 *   <li>Moulds (FillingMould): the empty mould, what goes in, and what Bakeries makes of it.</li>
 *   <li>Bakeries' own custom cake on baking paper (2026-12-04, author: "给油纸叠蛋糕写一条JEI"; Bakeries' JEI has no page
 *   for it, its guide book had one): the paper, a cake base, then a filling, a cream and a topping, one of each at
 *   most ({@link #cakeParts}).</li>
 * </ul>
 * The cupboard is the workstation of the first two pages, the baking paper of the third.
 */
@JeiPlugin
public final class JeiCompat implements IModPlugin {
    /**
     * What goes on, in the order it goes on (at most nine; the page shows the first at the bottom), what it makes, and what is left in hand or on the top; with a few words on
     * a place's tooltip where it needs them ({@code notes} by place, {@code madeNotes} on the result).
     */
    record Step(List<Ingredient> wanted, ItemStack made, List<ItemStack> left, List<List<Component>> notes, List<Component> madeNotes) {
        Step(List<Ingredient> wanted, ItemStack made, List<ItemStack> left) { this(wanted, made, left, List.of(), List.of()); }
    }

    /** The longest list of things that go on, one under another: a cake's five layers. */
    static final int ROWS = 5;

    static final RecipeType<Step> CAKES = RecipeType.create(OpenKitchenMod.MOD_ID, "worktop", Step.class);
    static final RecipeType<Step> MOULDS = RecipeType.create(OpenKitchenMod.MOD_ID, "mould", Step.class);
    static final RecipeType<Step> PAPER = RecipeType.create(OpenKitchenMod.MOD_ID, "paper_cake", Step.class);

    /** The custom cake's four kinds of part, in the order the page shows them, with the word for each. */
    static final String[][] PART_KINDS = {
            {CakePartMeasurer.CAKE_BASE, "base"}, {CakePartMeasurer.CAKE_FILLING, "filling"},
            {CakePartMeasurer.CAKE_CREAM, "cream"}, {CakePartMeasurer.CAKE_TOPPING, "topping"}};

    /**
     * Bakeries 1.0.7's cake parts (data/bakeries/cake_parts), for when its list is not there to read: Bakeries reads the
     * files only on a server, when it starts, so a client playing on another's server has none. Items of mods that are not
     * loaded are left out (those parts have a load_id and are not loaded either).
     */
    static final String[][] KNOWN_PARTS = {
            {CakePartMeasurer.CAKE_BASE, "bakeries:cake_base"}, {CakePartMeasurer.CAKE_BASE, "bakeries:red_velvet_cake_base"},
            {CakePartMeasurer.CAKE_BASE, "bakeries:matcha_cake"}, {CakePartMeasurer.CAKE_BASE, "bakeries:basque_cake"},
            {CakePartMeasurer.CAKE_BASE, "create:blaze_cake"},
            {CakePartMeasurer.CAKE_FILLING, "bakeries:mashed_taro"}, {CakePartMeasurer.CAKE_FILLING, "bakeries:bearnaise"},
            {CakePartMeasurer.CAKE_CREAM, "bakeries:foamed_cream"}, {CakePartMeasurer.CAKE_CREAM, "bakeries:cheese_cream"},
            {CakePartMeasurer.CAKE_CREAM, "bakeries:meat_floss"},
            {CakePartMeasurer.CAKE_TOPPING, "minecraft:apple"}, {CakePartMeasurer.CAKE_TOPPING, "minecraft:sweet_berries"},
            {CakePartMeasurer.CAKE_TOPPING, "minecraft:glow_berries"}, {CakePartMeasurer.CAKE_TOPPING, "kaleidoscope_cookery:caterpillar"},
            {CakePartMeasurer.CAKE_TOPPING, "immortalers_delight:himekaido"}, {CakePartMeasurer.CAKE_TOPPING, "delighto_flight:moon_rabbish"}};

    static Item item(String id) { return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); }

    static Ingredient of(String id) { return Ingredient.of(item(id)); }

    static Component note(String key) { return Component.translatable("jei.bakeries_open_kitchen.paper_cake." + key).withStyle(ChatFormatting.GRAY); }

    /** What can go on a custom cake, by kind: Bakeries' own list when it has read it (a datapack's parts too), else {@link #KNOWN_PARTS}. */
    static Map<String, List<ItemStack>> cakeParts() {
        Map<String, List<ItemStack>> parts = new LinkedHashMap<>();
        for (String[] kind : PART_KINDS) parts.put(kind[0], new ArrayList<>());
        List<CakePartData> read = CakePartMeasurer.getAllParts();
        if (!read.isEmpty()) {
            for (CakePartData part : read) {
                List<ItemStack> kind = parts.get(part.getType());
                if (kind != null) for (ItemStack stack : part.getIngredient().getItems()) kind.add(stack.copy());
            }
        } else {
            for (String[] part : KNOWN_PARTS) {
                Item item = item(part[1]);
                if (item != Items.AIR) parts.get(part[0]).add(new ItemStack(item));
            }
        }
        for (List<ItemStack> kind : parts.values()) kind.sort(Comparator.comparing(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()));
        return parts;
    }

    /**
     * The custom cake: the paper, then a part of each kind there is, each place saying whether it must be there. The page
     * shows it as the cake stands (2026-12-04, author): topping, cream, filling, base, and the paper under it all.
     */
    static Step paperCake() {
        List<Ingredient> wanted = new ArrayList<>();
        List<List<Component>> notes = new ArrayList<>();
        wanted.add(of("bakeries:silicone_paper"));
        notes.add(List.of(note("paper")));
        for (Map.Entry<String, List<ItemStack>> kind : cakeParts().entrySet()) {
            if (kind.getValue().isEmpty()) continue;
            wanted.add(Ingredient.of(kind.getValue().stream()));
            String word = java.util.Arrays.stream(PART_KINDS).filter(k -> k[0].equals(kind.getKey())).findFirst().orElseThrow()[1];
            notes.add(word.equals("base") ? List.of(note("base")) : List.of(note(word), note("order")));
        }
        return new Step(wanted, new ItemStack(item("bakeries:custom_cake")), List.of(), notes, List.of(note("extras"), note("eat")));
    }

    @Override
    public ResourceLocation getPluginUid() { return ResourceLocation.fromNamespaceAndPath(OpenKitchenMod.MOD_ID, "jei"); }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        IGuiHelper gui = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new StepCategory(gui, CAKES, "jei.bakeries_open_kitchen.worktop", "bakeries:cupboard"),
                new StepCategory(gui, MOULDS, "jei.bakeries_open_kitchen.mould", "bakeries:cupboard"),
                new StepCategory(gui, PAPER, "jei.bakeries_open_kitchen.paper_cake", "bakeries:silicone_paper"));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        List<Step> cakes = new ArrayList<>();
        for (CakeLayers.Recipe recipe : CakeLayers.recipes())
            cakes.add(new Step(recipe.steps(), new ItemStack(item(recipe.result()), Math.max(recipe.pile(), 1)), List.of()));
        cakes.add(new Step(List.of(of(CakeLayers.CUT), of(CakeLayers.CUT), of(CakeLayers.FULL_POT)),
                new ItemStack(item(CakeLayers.SOAKED), 2), List.of(new ItemStack(item("bakeries:moka_pot")))));
        cakes.add(new Step(List.of(of("bakeries:cake_base"), of("bakeries:bread_knife")),
                new ItemStack(item(CakeLayers.CUT), 2), List.of(new ItemStack(item("bakeries:bread_knife")))));
        cakes.add(new Step(List.of(of("bakeries:red_velvet_cake_base"), of("bakeries:cheese_cream")), new ItemStack(item("bakeries:red_velvet_cake")), List.of()));
        registration.addRecipes(CAKES, cakes);
        List<Step> moulds = new ArrayList<>();
        for (FillingMould.Rule rule : FillingMould.rules()) {
            List<Ingredient> wanted = new ArrayList<>();
            wanted.add(of(rule.kind().mould));
            for (int i = 0; i < rule.count(); i++) wanted.add(rule.what());
            ItemStack[] shown = rule.what().getItems();
            List<ItemStack> left = rule.liquid() && shown.length > 0 && shown[0].hasCraftingRemainingItem() ? List.of(shown[0].getCraftingRemainingItem()) : List.of();
            moulds.add(new Step(wanted, new ItemStack(item(rule.result())), left));
        }
        registration.addRecipes(MOULDS, moulds);
        registration.addRecipes(PAPER, List.of(paperCake()));
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalysts(CAKES, item("bakeries:cupboard"));
        registration.addRecipeCatalysts(MOULDS, item("bakeries:cupboard"));
        registration.addRecipeCatalysts(PAPER, item("bakeries:silicone_paper"));
    }

    /**
     * The things as they stand when they are all on, at most {@value #ROWS}: what goes on first is at the bottom, what goes
     * on last at the top (2026-12-07, author: "叠蛋糕和模具装料的上下顺序也反一下", after the paper page, which was
     * turned this way up on 2026-12-04; before that the pages read from the top down in the order of the clicks). The
     * result on the right; what is left (the knife, the emptied pot or bucket) over it, in the next row up, as the thing
     * it came with is over what it was used on (2026-12-07, author: "产物也需要反一下"; it was under the result).
     */
    static final class StepCategory implements IRecipeCategory<Step> {
        private final RecipeType<Step> type;
        private final String title;
        private final IDrawable icon;

        StepCategory(IGuiHelper gui, RecipeType<Step> type, String title, String icon) {
            this.type = type;
            this.title = title;
            this.icon = gui.createDrawableItemStack(new ItemStack(item(icon)));
        }

        @Override public RecipeType<Step> getRecipeType() { return type; }
        @Override public Component getTitle() { return Component.translatable(title); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 100; }
        @Override public int getHeight() { return ROWS * 18; }

        /** The result's row: the middle one, or the second where something is left and has to fit over it. */
        static int madeAt(Step recipe) {
            int middle = (Math.min(recipe.wanted().size(), ROWS) * 18 - 18) / 2;
            return 1 + (recipe.left().isEmpty() ? middle : Math.max(middle, 18));
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, Step recipe, IFocusGroup focuses) {
            int rows = Math.min(recipe.wanted().size(), ROWS), at = madeAt(recipe);
            for (int i = 0; i < rows; i++) {
                List<Component> notes = i < recipe.notes().size() ? recipe.notes().get(i) : List.of();
                var slot = builder.addInputSlot(1, 1 + (rows - 1 - i) * 18).setStandardSlotBackground().addIngredients(recipe.wanted().get(i));
                if (!notes.isEmpty()) slot.addRichTooltipCallback((view, tooltip) -> tooltip.addAll(notes));
            }
            var made = builder.addOutputSlot(61, at).setStandardSlotBackground().addItemStack(recipe.made());
            if (!recipe.madeNotes().isEmpty()) made.addRichTooltipCallback((view, tooltip) -> tooltip.addAll(recipe.madeNotes()));
            for (int i = 0; i < recipe.left().size() && i < 1; i++)
                builder.addSlot(RecipeIngredientRole.OUTPUT, 61, at - 18).setStandardSlotBackground().addItemStack(recipe.left().get(i));
        }

        @Override
        public void createRecipeExtras(IRecipeExtrasBuilder builder, Step recipe, IFocusGroup focuses) {
            builder.addRecipeArrow(26, 1 + madeAt(recipe));
        }
    }
}
