package org.realisticworldgen.fabric;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.food.Foods;
import net.minecraft.world.item.component.Consumables;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OasisDatesTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static DataComponentMap apply(DataComponentMap original) {
        var builder = DataComponentMap.builder().addAll(original);
        OasisDates.addFood(original, builder);
        return builder.build();
    }

    @Test void wholeClusterIsOnePlainFruitWithNoRemainderOrStackChange() {
        var base = DataComponents.COMMON_ITEM_COMPONENTS;
        var dates = apply(base);
        var berries = FoodRules.VANILLA.stream().filter(row -> row.item().equals("minecraft:sweet_berries"))
                .findFirst().orElseThrow().plain();
        assertEquals(berries, dates.get(DataComponents.FOOD));
        assertFalse(berries.canAlwaysEat());
        assertSame(Consumables.DEFAULT_FOOD, dates.get(DataComponents.CONSUMABLE));
        assertEquals(base.get(DataComponents.MAX_STACK_SIZE), dates.get(DataComponents.MAX_STACK_SIZE));
        assertFalse(dates.has(DataComponents.USE_REMAINDER));
        assertEquals(base.size() + 2, dates.size());
        assertEquals(dates, apply(dates));
    }

    @Test void respectExistingFoodOrUseBehaviorEvenWhenOnlyOneComponentIsPresent() {
        var food = DataComponentMap.builder().set(DataComponents.FOOD, Foods.APPLE).build();
        var use = DataComponentMap.builder().set(DataComponents.CONSUMABLE, Consumables.DEFAULT_DRINK).build();
        assertEquals(food, apply(food));
        assertEquals(use, apply(use));
    }
}
