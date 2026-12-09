package com.bakeriesopenkitchen;

import com.renyigesai.bakeries.common.init.BakeriesRecipeTypes;
import com.renyigesai.bakeries.common.recipe.FermentationBoxRecipe;
import com.renyigesai.bakeries.common.recipe.oven.OvenRecipe;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Which oven or fermentation recipe an item has, by item. Asked every tick for every shelf and every frame by the
 * renderers, so the answers are kept: one table per side (the server thread and the render thread never share one), thrown
 * away every five seconds so a datapack reload is picked up.
 * <p>
 * Bakeries' own lookup cannot be used on the client: OvenRecipe.matches answers false there.
 */
public final class Recipes<R extends Recipe<?>> {
    public static final Recipes<OvenRecipe> OVEN = new Recipes<>(() -> OvenRecipe.Type.INSTANCE);
    public static final Recipes<FermentationBoxRecipe> FERMENTATION = new Recipes<>(BakeriesRecipeTypes.FERMENTATION_BOX_TYPE::get);

    private final Supplier<? extends RecipeType<R>> type;
    private final Side client = new Side(), server = new Side();

    private final class Side {
        final Map<Item, Optional<R>> known = new IdentityHashMap<>();
        long stamp = Long.MIN_VALUE;
    }

    private Recipes(Supplier<? extends RecipeType<R>> type) { this.type = type; }

    /** The recipe whose single ingredient this stack is. */
    public Optional<R> find(Level level, ItemStack stack) {
        if (level == null || stack.isEmpty()) return Optional.empty();
        Side side = level.isClientSide ? client : server;
        long stamp = level.getGameTime() / 100;
        if (side.stamp != stamp) { side.known.clear(); side.stamp = stamp; }
        Optional<R> known = side.known.get(stack.getItem());
        if (known != null) return known;
        Optional<R> found = Optional.empty();
        for (RecipeHolder<R> holder : allOf(level)) {
            var ingredients = holder.value().getIngredients();
            if (!ingredients.isEmpty() && ingredients.get(0).test(stack)) { found = Optional.of(holder.value()); break; }
        }
        side.known.put(stack.getItem(), found);
        return found;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private java.util.List<RecipeHolder<R>> allOf(Level level) {
        // R's input type is not spelled out here; getAllRecipesFor only reads the type's table.
        return (java.util.List) level.getRecipeManager().getAllRecipesFor((RecipeType) type.get());
    }
}
