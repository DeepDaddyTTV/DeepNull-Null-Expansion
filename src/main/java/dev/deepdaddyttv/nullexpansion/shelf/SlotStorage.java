package dev.deepdaddyttv.nullexpansion.shelf;

import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.TransferVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** What pipes at a dock use: numbered slots that always show what is there now, and a way to undo a transaction. */
public abstract class SlotStorage<T extends TransferVariant<?>, S> extends SnapshotParticipant<S> implements SlottedStorage<T> {
    protected abstract T resource(int slot);

    protected abstract long amount(int slot);

    protected abstract long capacity(int slot);

    protected abstract long insert(int slot, T resource, long amount, TransactionContext transaction);

    protected abstract long extract(int slot, T resource, long amount, TransactionContext transaction);

    @Override
    public long insert(T resource, long amount, TransactionContext transaction) {
        long inserted = 0;
        for (int slot = 0; slot < getSlotCount() && inserted < amount; slot++) {
            inserted += insert(slot, resource, amount - inserted, transaction);
        }
        return inserted;
    }

    @Override
    public long extract(T resource, long amount, TransactionContext transaction) {
        long extracted = 0;
        for (int slot = 0; slot < getSlotCount() && extracted < amount; slot++) {
            extracted += extract(slot, resource, amount - extracted, transaction);
        }
        return extracted;
    }

    @Override
    public SingleSlotStorage<T> getSlot(int slot) {
        return new Slot(slot);
    }

    @Override
    public Iterator<StorageView<T>> iterator() {
        List<StorageView<T>> slots = new ArrayList<>();
        for (int slot = 0; slot < getSlotCount(); slot++) {
            slots.add(new Slot(slot));
        }
        return slots.iterator();
    }

    private final class Slot implements SingleSlotStorage<T> {
        private final int slot;

        private Slot(int slot) {
            this.slot = slot;
        }

        @Override
        public long insert(T resource, long amount, TransactionContext transaction) {
            return SlotStorage.this.insert(slot, resource, amount, transaction);
        }

        @Override
        public long extract(T resource, long amount, TransactionContext transaction) {
            return SlotStorage.this.extract(slot, resource, amount, transaction);
        }

        @Override
        public boolean isResourceBlank() {
            return getResource().isBlank();
        }

        @Override
        public T getResource() {
            return resource(slot);
        }

        @Override
        public long getAmount() {
            return amount(slot);
        }

        @Override
        public long getCapacity() {
            return capacity(slot);
        }
    }
}
