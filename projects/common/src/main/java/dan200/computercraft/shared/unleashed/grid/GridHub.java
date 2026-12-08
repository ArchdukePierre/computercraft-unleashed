// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.grid;

import dan200.computercraft.api.filesystem.Mount;
import dan200.computercraft.api.filesystem.WritableMount;
import dan200.computercraft.api.lua.IArguments;
import dan200.computercraft.api.lua.ILuaContext;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.MethodResult;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.api.peripheral.NotAttachedException;
import dan200.computercraft.api.peripheral.WorkMonitor;
import dan200.computercraft.core.computer.GuardedLuaContext;
import dan200.computercraft.core.methods.MethodSupplier;
import dan200.computercraft.core.methods.PeripheralMethod;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

final class GridHub {
    private final Object lock = new Object();
    private final Supplier<MethodSupplier<PeripheralMethod>> methods;
    private Map<String, IPeripheral> devices = Map.of();
    private final Map<IComputerAccess, Map<String, Device>> computers = new HashMap<>();

    GridHub(Supplier<MethodSupplier<PeripheralMethod>> methods) {
        this.methods = methods;
    }

    void attach(IComputerAccess computer) {
        synchronized (lock) {
            var wrappers = new ConcurrentHashMap<String, Device>();
            computers.put(computer, wrappers);
            for (var entry : devices.entrySet()) attachDevice(computer, wrappers, entry.getKey(), entry.getValue());
        }
    }

    void detach(IComputerAccess computer) {
        synchronized (lock) {
            var wrappers = computers.remove(computer);
            if (wrappers == null) return;
            for (var device : wrappers.values()) device.detach();
            wrappers.clear();
        }
    }

    void setDevices(Map<String, IPeripheral> next) {
        synchronized (lock) {
            devices = Map.copyOf(next);
            for (var entry : computers.entrySet()) {
                var wrappers = entry.getValue();
                for (var name : Set.copyOf(wrappers.keySet())) {
                    var now = next.get(name);
                    var device = wrappers.get(name);
                    if (device != null && (now == null || !now.equals(device.peripheral))) {
                        wrappers.remove(name);
                        device.detach();
                    }
                }
                for (var device : next.entrySet()) {
                    if (!wrappers.containsKey(device.getKey())) attachDevice(entry.getKey(), wrappers, device.getKey(), device.getValue());
                }
            }
        }
    }

    private void attachDevice(IComputerAccess computer, Map<String, Device> wrappers, String name, IPeripheral peripheral) {
        var device = new Device(computer, name, peripheral, methods.get().getSelfMethods(peripheral));
        wrappers.put(name, device);
        device.attach();
    }

    List<String> names() {
        synchronized (lock) {
            return List.copyOf(devices.keySet());
        }
    }

    Map<String, IPeripheral> devices() {
        synchronized (lock) {
            return devices;
        }
    }

    Collection<String> namesFor(IComputerAccess computer) {
        var wrappers = wrappers(computer);
        return wrappers == null ? Set.of() : new HashSet<>(wrappers.keySet());
    }

    @Nullable
    IPeripheral peripheral(IComputerAccess computer, String name) {
        var device = device(computer, name);
        return device == null ? null : device.peripheral;
    }

    Collection<String> methodNames(IComputerAccess computer, String name) {
        var device = device(computer, name);
        return device == null ? Set.of() : device.methods.keySet();
    }

    MethodResult call(IComputerAccess computer, ILuaContext context, String name, String method, IArguments arguments) throws LuaException {
        var device = device(computer, name);
        if (device == null) throw new LuaException("No peripheral: " + name);
        return device.call(context, method, arguments);
    }

    private @Nullable Map<String, Device> wrappers(IComputerAccess computer) {
        synchronized (lock) {
            return computers.get(computer);
        }
    }

    private @Nullable Device device(IComputerAccess computer, String name) {
        var wrappers = wrappers(computer);
        return wrappers == null ? null : wrappers.get(name);
    }

    private final class Device implements IComputerAccess, GuardedLuaContext.Guard {
        private final IComputerAccess computer;
        private final String name;
        private final IPeripheral peripheral;
        private final Map<String, PeripheralMethod> methods;
        private final Set<String> mounts = new HashSet<>();
        private volatile boolean attached;
        private @Nullable GuardedLuaContext context;

        Device(IComputerAccess computer, String name, IPeripheral peripheral, Map<String, PeripheralMethod> methods) {
            this.computer = computer;
            this.name = name;
            this.peripheral = peripheral;
            this.methods = methods;
        }

        void attach() {
            attached = true;
            peripheral.attach(this);
            computer.queueEvent("peripheral", name);
        }

        void detach() {
            peripheral.detach(this);
            computer.queueEvent("peripheral_detach", name);
            attached = false;
            synchronized (this) {
                for (var mount : mounts) computer.unmount(mount);
                mounts.clear();
            }
        }

        MethodResult call(ILuaContext context, String method, IArguments arguments) throws LuaException {
            var function = methods.get(method);
            if (function == null) throw new LuaException("No such method " + method);
            var wrapped = this.context;
            if (wrapped == null || !wrapped.wraps(context)) wrapped = this.context = new GuardedLuaContext(context, this);
            return function.apply(peripheral, wrapped, this, arguments);
        }

        @Override
        public boolean checkValid() {
            return attached;
        }

        private void check() {
            if (!attached) throw new NotAttachedException();
        }

        @Override
        public synchronized @Nullable String mount(String desiredLocation, Mount mount, String driveName) {
            check();
            var mounted = computer.mount(desiredLocation, mount, driveName);
            if (mounted != null) mounts.add(mounted);
            return mounted;
        }

        @Override
        public synchronized @Nullable String mountWritable(String desiredLocation, WritableMount mount, String driveName) {
            check();
            var mounted = computer.mountWritable(desiredLocation, mount, driveName);
            if (mounted != null) mounts.add(mounted);
            return mounted;
        }

        @Override
        public synchronized void unmount(@Nullable String location) {
            check();
            computer.unmount(location);
            mounts.remove(location);
        }

        @Override
        public int getID() {
            check();
            return computer.getID();
        }

        @Override
        public void queueEvent(String event, @Nullable Object... arguments) {
            check();
            computer.queueEvent(event, arguments);
        }

        @Override
        public String getAttachmentName() {
            check();
            return name;
        }

        @Override
        public Map<String, IPeripheral> getAvailablePeripherals() {
            check();
            return devices();
        }

        @Override
        public @Nullable IPeripheral getAvailablePeripheral(String name) {
            check();
            return devices().get(name);
        }

        @Override
        public WorkMonitor getMainThreadMonitor() {
            check();
            return computer.getMainThreadMonitor();
        }
    }
}
