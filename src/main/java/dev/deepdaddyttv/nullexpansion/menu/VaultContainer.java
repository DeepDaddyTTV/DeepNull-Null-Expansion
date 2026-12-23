package dev.deepdaddyttv.nullexpansion.menu;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Server-side slots read straight from where the items are saved, so nothing is ever held in two places. */
public abstract class VaultContainer implements Container {
    private final int size;
    private final Runnable save;

    protected VaultContainer(int size, Runnable save) {
        this.size = size;
        this.save = save;
    }

    @Override
    public int getContainerSize() {
        return size;
    }

    @Override
    public boolean isEmpty() {
        for (int slot = 0; slot < size; slot++) {
            if (!getItem(slot).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        ItemStack taken = getItem(slot).split(count);
        if (getItem(slot).isEmpty()) {
            setItem(slot, ItemStack.EMPTY);
        }
        setChanged();
        return taken;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        ItemStack stack = getItem(slot);
        setItem(slot, ItemStack.EMPTY);
        return stack;
    }

    @Override
    public void setChanged() {
        save.run();
    }

    @Override
    public boolean stillValid(Player user) {
        return true;
    }

    @Override
    public void clearContent() {
        for (int slot = 0; slot < size; slot++) {
            setItem(slot, ItemStack.EMPTY);
        }
    }
}
