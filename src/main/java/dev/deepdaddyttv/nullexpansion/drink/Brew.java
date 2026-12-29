package dev.deepdaddyttv.nullexpansion.drink;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.deepdaddyttv.nullexpansion.shelf.LenientItems;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** What a DrinkNull with an Auto-Brew Upgrade brews, and how far it is. */
public final class Brew {
    public static final int DEFAULT_AMOUNT = 64;
    /** Ticks without work after which another dock may take a step over. */
    private static final int ABANDONED = 20;
    public static final Codec<Brew> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            LenientItems.CODEC.optionalFieldOf("potion", ItemStack.EMPTY).forGetter(Brew::potion),
            Codec.INT.optionalFieldOf("amount", DEFAULT_AMOUNT).forGetter(Brew::amount),
            Codec.BOOL.optionalFieldOf("running", false).forGetter(Brew::running),
            LenientItems.CODEC.optionalFieldOf("batch", ItemStack.EMPTY).forGetter(Brew::batch),
            Codec.INT.optionalFieldOf("progress", 0).forGetter(Brew::progress)
    ).apply(instance, Brew::new));

    private ItemStack potion;
    private int amount;
    private boolean running;
    private ItemStack batch;
    private int progress;
    /** The dock that works on the current step, and when it last did. Not saved. */
    private @Nullable GlobalPos worker;
    private long workedAt;

    public Brew() {
        this(ItemStack.EMPTY, DEFAULT_AMOUNT, false, ItemStack.EMPTY, 0);
    }

    private Brew(ItemStack potion, int amount, boolean running, ItemStack batch, int progress) {
        this.potion = potion;
        this.amount = Math.max(1, amount);
        this.running = running && !potion.isEmpty();
        this.batch = batch;
        this.progress = Math.max(0, progress);
    }

    /** The one potion this DrinkNull brews, or empty while none is chosen. */
    public ItemStack potion() {
        return potion;
    }

    public void setPotion(ItemStack stack) {
        potion = stack.copyWithCount(Math.min(1, stack.getCount()));
        progress = 0;
        running &= !potion.isEmpty();
    }

    /** It stops when this many are stored. */
    public int amount() {
        return amount;
    }

    public void setAmount(int count) {
        amount = Math.max(1, count);
    }

    public boolean running() {
        return running;
    }

    public void setRunning(boolean on) {
        running = on && !potion.isEmpty();
        progress = 0;
    }

    /** The bottles between two steps, no longer water and not yet the potion. Empty before the first step is done. */
    ItemStack batch() {
        return batch;
    }

    void setBatch(ItemStack stack) {
        batch = stack;
    }

    /** Ticks into the current step. */
    public int progress() {
        return progress;
    }

    void setProgress(int ticks) {
        progress = ticks;
    }

    void work(GlobalPos dock, long gameTime) {
        worker = dock;
        workedAt = gameTime;
    }

    /** With Ender Upgrades several docks can share this. Only the one that began a step goes on with it, unless it stopped working. */
    boolean isWorkedElsewhere(GlobalPos dock, long gameTime) {
        return progress > 0 && worker != null && !worker.equals(dock) && Math.abs(gameTime - workedAt) < ABANDONED;
    }
}
