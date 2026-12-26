package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.food.Foods;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.component.Consumables;

/** Keep the harvested cluster placeable. Vanilla BlockItem tries hanging it before eating it. */
final class OasisDates {
    private OasisDates() {}

    static void register() {
        // Resolve after Worldgen has registered the palm, regardless of mod initialization order.
        DefaultItemComponentEvents.MODIFY.register(context -> {
            var dates = OasisContent.DATES.asItem();
            if (dates instanceof BlockItem item && item.getBlock() == OasisContent.DATES)
                context.modify(dates, builder -> addFood(dates.components(), builder));
        });
    }

    static void addFood(DataComponentMap original, DataComponentMap.Builder builder) {
        if (original.has(DataComponents.FOOD) || original.has(DataComponents.CONSUMABLE)) return;
        builder.set(DataComponents.FOOD, FoodRules.scaled(Foods.SWEET_BERRIES, FoodRules.PLAIN_FACTOR));
        builder.set(DataComponents.CONSUMABLE, Consumables.DEFAULT_FOOD);
    }
}
