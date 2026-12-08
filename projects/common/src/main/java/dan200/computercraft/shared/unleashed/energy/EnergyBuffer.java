// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.energy;

import net.minecraft.nbt.CompoundTag;

import java.util.concurrent.atomic.AtomicLong;

public final class EnergyBuffer {
    private final AtomicLong stored = new AtomicLong();
    private final long capacity;
    private final long maxReceive;
    private final long maxExtract;

    public EnergyBuffer(long capacity, long maxReceive, long maxExtract) {
        this.capacity = capacity;
        this.maxReceive = maxReceive;
        this.maxExtract = maxExtract;
    }

    public long receive(long amount, boolean simulate) {
        if (amount <= 0) return 0;
        while (true) {
            var now = stored.get();
            var taken = Math.min(Math.min(amount, maxReceive), capacity - now);
            if (taken <= 0) return 0;
            if (simulate || stored.compareAndSet(now, now + taken)) return taken;
        }
    }

    public long extract(long amount, boolean simulate) {
        if (amount <= 0) return 0;
        while (true) {
            var now = stored.get();
            var given = Math.min(Math.min(amount, maxExtract), now);
            if (given <= 0) return 0;
            if (simulate || stored.compareAndSet(now, now - given)) return given;
        }
    }

    public boolean spend(long amount) {
        if (amount <= 0) return true;
        while (true) {
            var now = stored.get();
            if (now < amount) return false;
            if (stored.compareAndSet(now, now - amount)) return true;
        }
    }

    public long generate(long amount) {
        if (amount <= 0) return 0;
        while (true) {
            var now = stored.get();
            var added = Math.min(amount, capacity - now);
            if (added <= 0) return 0;
            if (stored.compareAndSet(now, now + added)) return added;
        }
    }

    public long stored() {
        return stored.get();
    }

    public long capacity() {
        return capacity;
    }

    public long maxReceive() {
        return maxReceive;
    }

    public long maxExtract() {
        return maxExtract;
    }

    public double fraction() {
        return capacity <= 0 ? 0 : (double) stored.get() / capacity;
    }

    public void set(long amount) {
        stored.set(Math.max(0, Math.min(capacity, amount)));
    }

    public void save(CompoundTag tag) {
        tag.putLong("Energy", stored.get());
    }

    public void load(CompoundTag tag) {
        set(tag.getLong("Energy"));
    }
}
