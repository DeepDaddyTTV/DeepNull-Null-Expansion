package dev.deepdaddyttv.nullexpansion.compat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/** Collects what goes into a registry until {@link #register()}, as on NeoForge, so both versions list their entries the same way. */
public class DeferredRegister<R> {
    private final ResourceKey<? extends Registry<R>> registry;
    protected final String namespace;
    private final List<DeferredHolder<R, ? extends R>> entries = new ArrayList<>();

    private DeferredRegister(ResourceKey<? extends Registry<R>> registry, String namespace) {
        this.registry = registry;
        this.namespace = namespace;
    }

    public static <R> DeferredRegister<R> create(ResourceKey<? extends Registry<R>> registry, String namespace) {
        return new DeferredRegister<>(registry, namespace);
    }

    public static Items createItems(String namespace) {
        return new Items(namespace);
    }

    public <T extends R> DeferredHolder<R, T> register(String path, Supplier<? extends T> supplier) {
        return add(new DeferredHolder<>(ResourceLocation.fromNamespaceAndPath(namespace, path), supplier));
    }

    protected final <H extends DeferredHolder<R, ? extends R>> H add(H entry) {
        entries.add(entry);
        return entry;
    }

    public List<DeferredHolder<R, ? extends R>> getEntries() {
        return List.copyOf(entries);
    }

    @SuppressWarnings("unchecked")
    public void register() {
        Registry<R> target = (Registry<R>) BuiltInRegistries.REGISTRY.get(registry.location());
        entries.forEach(entry -> entry.register(target));
    }

    public static final class Items extends DeferredRegister<Item> {
        private Items(String namespace) {
            super(Registries.ITEM, namespace);
        }

        public <T extends Item> DeferredItem<T> registerItem(String path, Function<Item.Properties, ? extends T> item) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(namespace, path);
            return add(new DeferredItem<>(id, () -> item.apply(new Item.Properties())));
        }

        public DeferredItem<Item> registerSimpleItem(String path) {
            return registerItem(path, Item::new);
        }
    }
}
