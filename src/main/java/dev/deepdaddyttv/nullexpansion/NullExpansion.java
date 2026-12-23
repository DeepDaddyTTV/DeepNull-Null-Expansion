package dev.deepdaddyttv.nullexpansion;

import dev.deepdaddyttv.nullexpansion.gametest.ModGameTests;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(NullExpansion.MODID)
public final class NullExpansion {
    public static final String MODID = "nullexpansion";

    public NullExpansion(IEventBus modEventBus) {
        ModGameTests.register(modEventBus);
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }
}
