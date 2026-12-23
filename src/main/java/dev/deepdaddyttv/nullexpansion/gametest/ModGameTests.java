package dev.deepdaddyttv.nullexpansion.gametest;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class ModGameTests {
    private static final Identifier EMPTY_STRUCTURE = NullExpansion.id("empty");
    private static final int MAX_TICKS = 200;
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
            DeferredRegister.create(Registries.TEST_FUNCTION, NullExpansion.MODID);
    private static final List<Identifier> TESTS = new ArrayList<>();

    static {
        test("setup/deepnull_is_loaded", SetupGameTests::deepNullIsLoaded);
    }

    private ModGameTests() {
    }

    public static void register(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
        modEventBus.addListener(ModGameTests::registerGameTests);
    }

    private static void test(String path, Consumer<GameTestHelper> body) {
        TEST_FUNCTIONS.register(path, () -> body);
        TESTS.add(NullExpansion.id(path));
    }

    private static void registerGameTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(
                NullExpansion.id("default"), new TestEnvironmentDefinition.AllOf());
        for (Identifier id : TESTS) {
            TestData<Holder<TestEnvironmentDefinition<?>>> data = new TestData<>(
                    environment, EMPTY_STRUCTURE, MAX_TICKS, 0, true, Rotation.NONE, false, 1, 1, false, 0);
            event.registerTest(id, testData ->
                    new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), testData), data);
        }
    }
}
