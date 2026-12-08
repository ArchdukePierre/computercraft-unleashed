// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed;

import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;
import org.jspecify.annotations.Nullable;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public abstract class MachinePeripheral implements IPeripheral {
    private final Set<IComputerAccess> computers = ConcurrentHashMap.newKeySet();
    private final MachineBlockEntity machine;

    protected MachinePeripheral(MachineBlockEntity machine) {
        this.machine = machine;
    }

    @Override
    public void attach(IComputerAccess computer) {
        computers.add(computer);
        machine.computersChanged();
    }

    @Override
    public void detach(IComputerAccess computer) {
        computers.remove(computer);
        machine.computersChanged();
    }

    public boolean hasComputers() {
        return !computers.isEmpty();
    }

    public void queueEvent(String event, @Nullable Object... args) {
        for (var computer : computers) {
            var all = new Object[args.length + 1];
            all[0] = computer.getAttachmentName();
            System.arraycopy(args, 0, all, 1, args.length);
            computer.queueEvent(event, all);
        }
    }

    @Override
    public @Nullable Object getTarget() {
        return machine;
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        return other == this;
    }
}
