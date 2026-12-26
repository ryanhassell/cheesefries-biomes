package org.realisticworldgen.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.pack.PackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;

/** Override only the bundled defaults. Saved biome sources still resolve their original registry keys strictly. */
public final class CheesefriesBiomes implements ModInitializer {
    private static final String ID = "cheesefries_biomes";

    @Override public void onInitialize() {
        enable("planet_presets");
        new BubbleLakeBreak().register();
        new SteppeBearing().register();
        OasisDates.register();
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
            if (generated && DecorationOrigin.allows(chunk)
                    && level.getChunkSource().getGenerator() instanceof PlanetChunkGenerator generator) {
                MoorBracken.place(generator, chunk, level.getSeed());
                ForestBerryGaps.place(generator, chunk, level.getSeed());
                LomasForage.place(generator, chunk, level.getSeed());
                MoorGrus.place(generator, chunk, level.getSeed());
            }
        });
        if (FabricLoader.getInstance().isModLoaded("cheesefries_mobs")) enable("animal_spawns");
    }

    private static void enable(String pack) {
        var mod = FabricLoader.getInstance().getModContainer(ID).orElseThrow();
        if (!ResourceLoader.registerBuiltinPack(Identifier.fromNamespaceAndPath(ID, pack), mod, PackActivationType.ALWAYS_ENABLED)) {
            throw new IllegalStateException("Missing built-in biome pack " + pack);
        }
    }
}
