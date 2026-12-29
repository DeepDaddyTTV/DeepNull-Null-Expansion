package dev.deepdaddyttv.nullexpansion.compat;

import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;

import java.util.function.Supplier;

/** An entry of a {@link DeferredRegister}. */
public class DeferredHolder<R, T extends R> implements Supplier<T> {
    private final Identifier id;
    private final Supplier<? extends T> supplier;
    private T value;

    DeferredHolder(Identifier id, Supplier<? extends T> supplier) {
        this.id = id;
        this.supplier = supplier;
    }

    public Identifier getId() {
        return id;
    }

    void register(Registry<R> registry) {
        value = Registry.register(registry, id, supplier.get());
    }

    @Override
    public T get() {
        if (value == null) {
            throw new IllegalStateException("Not registered yet: " + id);
        }
        return value;
    }
}
