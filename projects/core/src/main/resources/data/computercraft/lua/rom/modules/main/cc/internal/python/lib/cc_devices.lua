-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The cc.devices module: a class for each kind of peripheral (Monitor,
Printer, Inventory and the rest) with find, find_all and wrap, and a typed
Event with pull_event and pull_event_raw. The classes are written in Python;
a few helpers in Lua call the peripherals and keep their tables as they are.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local type, pairs, ipairs, select = type, pairs, ipairs, select
    local tpack, tunpack = table.pack, table.unpack
    local None, builtin, tuple_of, list_of = py.None, py.builtin, py.tuple_of, py.list_of
    local to_py, to_lua = py.to_py, py.to_lua

    local function results(r)
        if r.n == 0 then return None end
        if r.n == 1 then return to_py(r[1]) end
        local out = {}
        for i = 1, r.n do out[i] = to_py(r[i]) end
        return tuple_of(out)
    end

    local function call_peripheral(name, method, ...)
        local n = select("#", ...)
        local args = { ... }
        for i = 1, n do args[i] = to_lua(args[i]) end
        local saved_depth = py.R[1]
        local r = tpack(peripheral.call(name, method, tunpack(args, 1, n)))
        py.R[1] = saved_depth
        return r
    end

    local helpers = {}
    helpers.call = builtin("call", function(name, method, ...)
        return results(call_peripheral(name, method, ...))
    end, { args = { "name", "method" }, vararg = "args" })

    helpers.call_table = builtin("call_table", function(name, method, ...)
        local t = call_peripheral(name, method, ...)[1]
        if type(t) ~= "table" then return None end
        local d = py.dict_new()
        for k, v in pairs(t) do py.dict_set(d, to_py(k), to_py(v)) end
        return d
    end, { args = { "name", "method" }, vararg = "args" })

    helpers.names = builtin("names", function()
        local out = {}
        for i, name in ipairs(peripheral.getNames()) do out[i] = name end
        return list_of(out)
    end, { args = {} })

    helpers.has_type = builtin("has_type", function(name, kind)
        if type(name) ~= "string" then return false end
        return peripheral.hasType(name, kind) == true
    end, { args = { "name", "kind" } })

    helpers.present = builtin("present", function(name)
        if type(name) ~= "string" then return false end
        return peripheral.isPresent(name) == true
    end, { args = { "name" } })

    helpers.method_name = builtin("method_name", function(name, attr)
        local methods = peripheral.getMethods(name)
        if type(methods) ~= "table" then return None end
        local set = {}
        for _, m in ipairs(methods) do set[m] = true end
        local key = py.lua_find_key(set, attr)
        if key == nil then return None end
        return key
    end, { args = { "name", "attr" } })

    helpers.pull = builtin("pull", function(filter, raw)
        local pull = raw == true and os.pullEventRaw or os.pullEvent
        local saved_depth = py.R[1]
        local event = tpack(pull(to_lua(filter)))
        py.R[1] = saved_depth
        local out = {}
        for i = 1, event.n do out[i] = to_py(event[i]) end
        return tuple_of(out)
    end, { args = { "filter", "raw" } })

    py.MODULES["cc._lua_devices"] = py.lua_module("cc._lua_devices", helpers)

    return py.python_source_module("cc.devices", [==[
from cc._lua_devices import call as _call, call_table as _call_table, names as _names, has_type as _has_type
from cc._lua_devices import present as _present, method_name as _method_name, pull as _pull

__all__ = ['Device', 'Monitor', 'Holoprojector', 'Printer', 'Speaker', 'DiskDrive', 'Modem', 'RedstoneRelay',
           'Computer', 'CommandBlock', 'QuantumRelay', 'Workbench', 'Inventory', 'FluidStorage', 'EnergyStorage',
           'SolarPanel', 'Capacitor', 'CapacitorBank', 'FusionReactor', 'QuantumProcessor', 'QuantumLink',
           'ParticleCollider', 'FieldGenerator', 'ArController', 'ARController',
           'Boiler', 'SteamTurbine', 'WindTurbine', 'HydroTurbine', 'FissionReactor', 'Rtg', 'RTG', 'BatteryBank',
           'GridInterface', 'Lamp', 'Machine', 'Centrifuge',
           'Record', 'Item', 'Fluid', 'Amplitude', 'Collision', 'Particle', 'Targets', 'FuelRod', 'Recipe', 'Event',
           'pull_event', 'pull_event_raw']

def _camel(name):
    parts = name.split('_')
    return parts[0] + ''.join(p[:1].upper() + p[1:] for p in parts[1:])

def _target(x):
    if isinstance(x, Device):
        return x.name()
    return x

def _pair(r):
    if isinstance(r, tuple):
        return (r[0], r[1] if len(r) > 1 else None)
    return (r, None)

def _text(text):
    if isinstance(text, str):
        return text
    return str(text)

def _float(x):
    if isinstance(x, (int, float)) and not isinstance(x, bool):
        return float(x)
    return x

def _floats(values):
    if not isinstance(values, list):
        return []
    return [_float(v) for v in values]

class Record(dict):
    def __getattr__(self, attr):
        if attr.startswith('__'):
            raise AttributeError(attr)
        if attr in self:
            return self[attr]
        camel = _camel(attr)
        if camel in self:
            return self[camel]
        raise AttributeError(f"{type(self).__name__} has no field '{attr}'")

def _record(value, kind=Record):
    if isinstance(value, dict):
        return kind(value)
    return None

def _records(values, kind=Record):
    if not isinstance(values, list):
        return []
    return [kind(v) for v in values if isinstance(v, dict)]

class Item(Record):
    @property
    def name(self):
        return self.get('name')

    @property
    def count(self):
        return self.get('count', 0)

class Fluid(Record):
    @property
    def name(self):
        return self.get('name')

    @property
    def amount(self):
        return self.get('amount', 0)

class Particle(Record):
    pass

class Collision(Record):
    @property
    def energy(self):
        return _float(self.get('energy', 0))

    @property
    def kind(self):
        return self.get('kind')

    @property
    def product(self):
        return self.get('product')

    @property
    def consumed(self):
        return bool(self.get('consumed', False))

    @property
    def particles(self):
        return self.get('particles', [])

def _collision(value):
    if not isinstance(value, dict):
        return None
    result = Collision(value)
    result['particles'] = _records(value.get('particles'), Particle)
    return result

class FuelRod(Record):
    @property
    def slot(self):
        return self.get('slot')

    @property
    def burnup(self):
        return _float(self.get('burnup', 0))

class Recipe(Record):
    @property
    def inputs(self):
        return self.get('inputs', [])

    @property
    def output(self):
        return self.get('output')

    @property
    def energy(self):
        return self.get('energy', 0)

    @property
    def time(self):
        return self.get('time', 0)

def _recipe(value):
    if not isinstance(value, dict):
        return None
    result = Recipe(value)
    result['inputs'] = _records(value.get('inputs'), Item)
    result['output'] = _record(value.get('output'), Item)
    return result

class Amplitude:
    __slots__ = ('re', 'im')

    def __init__(self, re=0.0, im=0.0):
        self.re = float(re)
        self.im = float(im)

    def __iter__(self):
        return iter((self.re, self.im))

    def __abs__(self):
        return (self.re * self.re + self.im * self.im) ** 0.5

    def __complex__(self):
        return complex(self.re, self.im)

    def __eq__(self, other):
        if isinstance(other, Amplitude):
            return self.re == other.re and self.im == other.im
        return NotImplemented

    def __hash__(self):
        return hash((self.re, self.im))

    def __repr__(self):
        return f"Amplitude(re={self.re!r}, im={self.im!r})"

class Targets:
    """What a field generator moves. Not a dict, so targets.items is the flag and not dict.items."""
    __slots__ = ('items', 'mobs', 'players')

    def __init__(self, items=False, mobs=False, players=False):
        self.items = bool(items)
        self.mobs = bool(mobs)
        self.players = bool(players)

    def __iter__(self):
        return iter((self.items, self.mobs, self.players))

    def __getitem__(self, key):
        if key in Targets.__slots__:
            return getattr(self, key)
        raise KeyError(key)

    def __eq__(self, other):
        if isinstance(other, Targets):
            return tuple(self) == tuple(other)
        return NotImplemented

    def __hash__(self):
        return hash(tuple(self))

    def __repr__(self):
        return f"Targets(items={self.items!r}, mobs={self.mobs!r}, players={self.players!r})"

class Device:
    TYPES = ()

    def __init__(self, name):
        self._name = name

    @classmethod
    def _is(cls, name):
        if not cls.TYPES:
            return _present(name)
        for kind in cls.TYPES:
            if _has_type(name, kind):
                return True
        return False

    @classmethod
    def find(cls):
        for name in _names():
            if cls._is(name):
                return cls(name)
        return None

    @classmethod
    def find_all(cls):
        return [cls(name) for name in _names() if cls._is(name)]

    @classmethod
    def wrap(cls, name):
        name = _target(name)
        if isinstance(name, str) and cls._is(name):
            return cls(name)
        return None

    def name(self):
        return self._name

    def call(self, method, *args):
        return _call(self._name, method, *args)

    def __getattr__(self, attr):
        if attr.startswith('_'):
            raise AttributeError(attr)
        method = _method_name(self._name, attr)
        if method is None:
            raise AttributeError(f"{type(self).__name__} '{self._name}' has no method '{attr}'")
        name = self._name

        def lua_method(*args):
            return _call(name, method, *args)
        return lua_method

    def __eq__(self, other):
        return isinstance(other, Device) and other._name == self._name

    def __hash__(self):
        return hash(self._name)

    def __repr__(self):
        return f"{type(self).__name__}({self._name!r})"

class _Terminal(Device):
    def write(self, text):
        _call(self._name, 'write', _text(text))

    def clear(self):
        _call(self._name, 'clear')

    def clear_line(self):
        _call(self._name, 'clearLine')

    def scroll(self, lines):
        _call(self._name, 'scroll', lines)

    def set_cursor_pos(self, x, y):
        _call(self._name, 'setCursorPos', x, y)

    def get_cursor_pos(self):
        return _call(self._name, 'getCursorPos')

    def set_cursor_blink(self, on):
        _call(self._name, 'setCursorBlink', on)

    def get_cursor_blink(self):
        return _call(self._name, 'getCursorBlink')

    def get_size(self):
        return _call(self._name, 'getSize')

    def set_text_colour(self, colour):
        _call(self._name, 'setTextColour', colour)

    def get_text_colour(self):
        return _call(self._name, 'getTextColour')

    def set_background_colour(self, colour):
        _call(self._name, 'setBackgroundColour', colour)

    def get_background_colour(self):
        return _call(self._name, 'getBackgroundColour')

    def is_colour(self):
        return _call(self._name, 'isColour')

    def blit(self, text, fg, bg):
        _call(self._name, 'blit', text, fg, bg)

    def set_palette_colour(self, colour, rgb, g=None, b=None):
        if g is None:
            _call(self._name, 'setPaletteColour', colour, rgb)
        else:
            _call(self._name, 'setPaletteColour', colour, rgb, g, b)

    def get_palette_colour(self, colour):
        r = _call(self._name, 'getPaletteColour', colour)
        if isinstance(r, tuple) and len(r) >= 3:
            return (int(r[0] * 255 + 0.5) << 16) | (int(r[1] * 255 + 0.5) << 8) | int(r[2] * 255 + 0.5)
        return r

    def write_at(self, x, y, text, fg=None, bg=None):
        _call(self._name, 'setCursorPos', x, y)
        if fg is not None:
            _call(self._name, 'setTextColour', fg)
        if bg is not None:
            _call(self._name, 'setBackgroundColour', bg)
        _call(self._name, 'write', _text(text))

    set_text_color = set_text_colour
    get_text_color = get_text_colour
    set_background_color = set_background_colour
    get_background_color = get_background_colour
    is_color = is_colour
    set_palette_color = set_palette_colour
    get_palette_color = get_palette_colour

class Monitor(_Terminal):
    TYPES = ('monitor',)

    def set_text_scale(self, scale):
        _call(self._name, 'setTextScale', scale)

    def get_text_scale(self):
        return _float(_call(self._name, 'getTextScale'))

class Holoprojector(_Terminal):
    TYPES = ('holoprojector',)

    def set_size(self, width, height):
        _call(self._name, 'setSize', width, height)

    def set_scale(self, scale):
        _call(self._name, 'setScale', scale)

    def get_scale(self):
        return _float(_call(self._name, 'getScale'))

    def set_opacity(self, opacity):
        _call(self._name, 'setOpacity', opacity)

    def get_opacity(self):
        return _float(_call(self._name, 'getOpacity'))

class Printer(Device):
    TYPES = ('printer',)

    def new_page(self):
        return _call(self._name, 'newPage')

    def end_page(self):
        return _call(self._name, 'endPage')

    def write(self, text):
        _call(self._name, 'write', _text(text))

    def set_cursor_pos(self, x, y):
        _call(self._name, 'setCursorPos', x, y)

    def get_cursor_pos(self):
        return _call(self._name, 'getCursorPos')

    def get_page_size(self):
        return _call(self._name, 'getPageSize')

    def set_page_title(self, title=None):
        _call(self._name, 'setPageTitle', title)

    def get_ink_level(self):
        return _call(self._name, 'getInkLevel')

    def get_paper_level(self):
        return _call(self._name, 'getPaperLevel')

class Speaker(Device):
    TYPES = ('speaker',)

    def play_note(self, instrument, volume=None, pitch=None):
        return _call(self._name, 'playNote', instrument, volume, pitch)

    def play_sound(self, name, volume=None, pitch=None):
        return _call(self._name, 'playSound', name, volume, pitch)

    def play_audio(self, samples, volume=None):
        return _call(self._name, 'playAudio', list(samples), volume)

    def stop(self):
        _call(self._name, 'stop')

class DiskDrive(Device):
    TYPES = ('drive',)

    def is_disk_present(self):
        return _call(self._name, 'isDiskPresent')

    def get_disk_label(self):
        return _call(self._name, 'getDiskLabel')

    def set_disk_label(self, label=None):
        _call(self._name, 'setDiskLabel', label)

    def has_data(self):
        return _call(self._name, 'hasData')

    def get_mount_path(self):
        return _call(self._name, 'getMountPath')

    def has_audio(self):
        return _call(self._name, 'hasAudio')

    def get_audio_title(self):
        r = _call(self._name, 'getAudioTitle')
        return r if isinstance(r, str) else None

    def play_audio(self):
        _call(self._name, 'playAudio')

    def stop_audio(self):
        _call(self._name, 'stopAudio')

    def eject_disk(self):
        _call(self._name, 'ejectDisk')

    def get_disk_id(self):
        return _call(self._name, 'getDiskID')

class Modem(Device):
    TYPES = ('modem',)

    def open(self, channel):
        _call(self._name, 'open', channel)

    def is_open(self, channel):
        return _call(self._name, 'isOpen', channel)

    def close(self, channel):
        _call(self._name, 'close', channel)

    def close_all(self):
        _call(self._name, 'closeAll')

    def transmit(self, channel, reply_channel, message):
        _call(self._name, 'transmit', channel, reply_channel, message)

    def is_wireless(self):
        return _call(self._name, 'isWireless')

    def get_names_remote(self):
        r = _call(self._name, 'getNamesRemote')
        return r if r is not None else []

    def is_present_remote(self, name):
        return _call(self._name, 'isPresentRemote', _target(name))

    def get_type_remote(self, name):
        return _call(self._name, 'getTypeRemote', _target(name))

    def has_type_remote(self, name, kind):
        return _call(self._name, 'hasTypeRemote', _target(name), kind)

    def get_methods_remote(self, name):
        return _call(self._name, 'getMethodsRemote', _target(name))

    def call_remote(self, name, method, *args):
        return _call(self._name, 'callRemote', _target(name), method, *args)

    def get_name_local(self):
        return _call(self._name, 'getNameLocal')

class RedstoneRelay(Device):
    TYPES = ('redstone_relay',)

    def set_output(self, side, on):
        _call(self._name, 'setOutput', side, on)

    def get_output(self, side):
        return _call(self._name, 'getOutput', side)

    def get_input(self, side):
        return _call(self._name, 'getInput', side)

    def set_analog_output(self, side, value):
        _call(self._name, 'setAnalogOutput', side, value)

    def get_analog_output(self, side):
        return _call(self._name, 'getAnalogOutput', side)

    def get_analog_input(self, side):
        return _call(self._name, 'getAnalogInput', side)

    def set_bundled_output(self, side, mask):
        _call(self._name, 'setBundledOutput', side, mask)

    def get_bundled_output(self, side):
        return _call(self._name, 'getBundledOutput', side)

    def get_bundled_input(self, side):
        return _call(self._name, 'getBundledInput', side)

    def test_bundled_input(self, side, mask):
        return _call(self._name, 'testBundledInput', side, mask)

class Computer(Device):
    TYPES = ('computer', 'turtle')

    def turn_on(self):
        _call(self._name, 'turnOn')

    def shutdown(self):
        _call(self._name, 'shutdown')

    def reboot(self):
        _call(self._name, 'reboot')

    def get_id(self):
        return _call(self._name, 'getID')

    def is_on(self):
        return _call(self._name, 'isOn')

    def get_label(self):
        return _call(self._name, 'getLabel')

class CommandBlock(Device):
    TYPES = ('command',)

    def get_command(self):
        return _call(self._name, 'getCommand')

    def set_command(self, command):
        _call(self._name, 'setCommand', command)

    def run_command(self):
        return _pair(_call(self._name, 'runCommand'))

class QuantumRelay(Device):
    TYPES = ('quantum_relay',)

    def is_enabled(self):
        return _call(self._name, 'isEnabled')

    def set_enabled(self, on):
        _call(self._name, 'setEnabled', on)

    def get_stats(self):
        r = _call_table(self._name, 'getStats')
        return r if r is not None else {}

class Workbench(Device):
    TYPES = ('workbench',)

    def craft(self, count=None):
        return _pair(_call(self._name, 'craft', count))

class Inventory(Device):
    TYPES = ('inventory',)

    def size(self):
        return _call(self._name, 'size')

    def list(self):
        slots = _call_table(self._name, 'list')
        if slots is None:
            return {}
        return {slot: Item(item) for slot, item in sorted(slots.items())}

    def get_item_detail(self, slot):
        item = _call_table(self._name, 'getItemDetail', slot)
        return Item(item) if item is not None else None

    def get_item_limit(self, slot):
        return _call(self._name, 'getItemLimit', slot)

    def push_items(self, to_name, from_slot, limit=None, to_slot=None):
        return _call(self._name, 'pushItems', _target(to_name), from_slot, limit, to_slot)

    def pull_items(self, from_name, from_slot, limit=None, to_slot=None):
        return _call(self._name, 'pullItems', _target(from_name), from_slot, limit, to_slot)

class FluidStorage(Device):
    TYPES = ('fluid_storage',)

    def tanks(self):
        tanks = _call_table(self._name, 'tanks')
        slots = [k for k in tanks or () if isinstance(k, int)]
        if not slots:
            return []
        return [Fluid(tanks[i]) if isinstance(tanks.get(i), dict) else None for i in range(1, max(slots) + 1)]

    def push_fluid(self, to_name, limit=None, fluid_name=None):
        return _call(self._name, 'pushFluid', _target(to_name), limit, fluid_name)

    def pull_fluid(self, from_name, limit=None, fluid_name=None):
        return _call(self._name, 'pullFluid', _target(from_name), limit, fluid_name)

class EnergyStorage(Device):
    TYPES = ('energy_storage',)

    def get_energy(self):
        return _call(self._name, 'getEnergy')

    def get_energy_capacity(self):
        return _call(self._name, 'getEnergyCapacity')

class _Powered(Device):
    def get_energy(self):
        return _call(self._name, 'getEnergy')

    def get_energy_capacity(self):
        return _call(self._name, 'getEnergyCapacity')

class SolarPanel(_Powered):
    TYPES = ('solar_panel',)

    def get_output(self):
        return _call(self._name, 'getOutput')

    def get_light(self):
        return _call(self._name, 'getLight')

    def can_see_sky(self):
        return _call(self._name, 'canSeeSky')

class Capacitor(_Powered):
    TYPES = ('capacitor',)

    def get_fill(self):
        return _float(_call(self._name, 'getFill'))

    def get_input_rate(self):
        return _call(self._name, 'getInputRate')

    def get_output_rate(self):
        return _call(self._name, 'getOutputRate')

    def set_output(self, side, on):
        _call(self._name, 'setOutput', side, on)

    def get_output(self, side):
        return _call(self._name, 'getOutput', side)

    def get_outputs(self):
        r = _call_table(self._name, 'getOutputs')
        return r if r is not None else {}

CapacitorBank = Capacitor

class FusionReactor(_Powered):
    TYPES = ('fusion_reactor',)

    def ignite(self):
        return _pair(_call(self._name, 'ignite'))

    def scram(self):
        _call(self._name, 'scram')

    def is_ignited(self):
        return _call(self._name, 'isIgnited')

    def get_temperature(self):
        return _float(_call(self._name, 'getTemperature'))

    def get_density(self):
        return _float(_call(self._name, 'getDensity'))

    def get_field_strength(self):
        return _float(_call(self._name, 'getFieldStrength'))

    def get_field_target(self):
        return _float(_call(self._name, 'getFieldTarget'))

    def set_field_strength(self, value):
        _call(self._name, 'setFieldStrength', value)

    def get_required_field(self):
        return _float(_call(self._name, 'getRequiredField'))

    def get_stability(self):
        return _float(_call(self._name, 'getStability'))

    def get_heating(self):
        return _float(_call(self._name, 'getHeating'))

    def set_heating(self, value):
        _call(self._name, 'setHeating', value)

    def get_injection_rate(self):
        return _float(_call(self._name, 'getInjectionRate'))

    def set_injection_rate(self, value):
        _call(self._name, 'setInjectionRate', value)

    def get_reaction_rate(self):
        return _float(_call(self._name, 'getReactionRate'))

    def get_power_output(self):
        return _float(_call(self._name, 'getPowerOutput'))

    def get_net_output(self):
        return _float(_call(self._name, 'getNetOutput'))

    def get_fuel(self):
        return _call(self._name, 'getFuel')

    def get_coils(self):
        return _call(self._name, 'getCoils')

class QuantumProcessor(_Powered):
    TYPES = ('quantum_processor',)

    def reset(self, qubits):
        _call(self._name, 'reset', qubits)

    def get_qubits(self):
        return _call(self._name, 'getQubits')

    def h(self, q):
        _call(self._name, 'h', q)

    def x(self, q):
        _call(self._name, 'x', q)

    def y(self, q):
        _call(self._name, 'y', q)

    def z(self, q):
        _call(self._name, 'z', q)

    def s(self, q):
        _call(self._name, 's', q)

    def t(self, q):
        _call(self._name, 't', q)

    def rx(self, q, angle):
        _call(self._name, 'rx', q, angle)

    def ry(self, q, angle):
        _call(self._name, 'ry', q, angle)

    def rz(self, q, angle):
        _call(self._name, 'rz', q, angle)

    def cnot(self, control, target):
        _call(self._name, 'cnot', control, target)

    def cz(self, a, b):
        _call(self._name, 'cz', a, b)

    def swap(self, a, b):
        _call(self._name, 'swap', a, b)

    def toffoli(self, a, b, target):
        _call(self._name, 'toffoli', a, b, target)

    def measure(self, q):
        return _call(self._name, 'measure', q)

    def measure_all(self):
        return _call(self._name, 'measureAll')

    def get_probability(self, q):
        return _float(_call(self._name, 'getProbability', q))

    def get_probabilities(self):
        return _floats(_call(self._name, 'getProbabilities'))

    def get_amplitudes(self):
        return [Amplitude(a.get('re', 0), a.get('im', 0)) for a in _records(_call(self._name, 'getAmplitudes'))]

    def run(self, circuit):
        r = _record(_call_table(self._name, 'run', circuit))
        if r is not None and not isinstance(r.get('measurements'), list):
            r['measurements'] = []
        return r

    def random(self, bits):
        return _call(self._name, 'random', bits)

class QuantumLink(_Powered):
    TYPES = ('quantum_link',)

    def is_linked(self):
        return _call(self._name, 'isLinked')

    def get_partner(self):
        return _record(_call_table(self._name, 'getPartner'))

    def send(self, message):
        return _call(self._name, 'send', message)

    def transfer_items(self, limit=None):
        return _pair(_call(self._name, 'transferItems', limit))

    def transfer_energy(self, amount):
        return _call(self._name, 'transferEnergy', amount)

    def get_items(self):
        return _records(_call(self._name, 'getItems'), Item)

class ParticleCollider(_Powered):
    TYPES = ('particle_collider',)

    def is_ring_complete(self):
        return _pair(_call(self._name, 'isRingComplete'))

    def get_ring_length(self):
        return _call(self._name, 'getRingLength')

    def get_max_energy(self):
        return _float(_call(self._name, 'getMaxEnergy'))

    def get_beam_energy(self):
        return _float(_call(self._name, 'getBeamEnergy'))

    def set_beam_energy(self, tev):
        _call(self._name, 'setBeamEnergy', tev)

    def get_collision_cost(self):
        return _call(self._name, 'getCollisionCost')

    def is_busy(self):
        return _call(self._name, 'isBusy')

    def collide(self):
        return _pair(_call(self._name, 'collide'))

    def get_last_collision(self):
        return _collision(_call_table(self._name, 'getLastCollision'))

class FieldGenerator(_Powered):
    TYPES = ('field_generator',)

    def set_mode(self, mode):
        _call(self._name, 'setMode', mode)

    def get_mode(self):
        return _call(self._name, 'getMode')

    def set_radius(self, blocks):
        _call(self._name, 'setRadius', blocks)

    def get_radius(self):
        return _call(self._name, 'getRadius')

    def set_strength(self, value):
        _call(self._name, 'setStrength', value)

    def get_strength(self):
        return _float(_call(self._name, 'getStrength'))

    def set_targets(self, items=False, mobs=False, players=False):
        _call(self._name, 'setTargets', bool(items), bool(mobs), bool(players))

    def get_targets(self):
        t = _call_table(self._name, 'getTargets') or {}
        return Targets(t.get('items', False), t.get('mobs', False), t.get('players', False))

    def is_active(self):
        return _call(self._name, 'isActive')

    def get_cost(self):
        return _call(self._name, 'getCost')

    def get_entities(self):
        return _records(_call(self._name, 'getEntities'))

class ArController(Device):
    TYPES = ('ar_controller',)

    def clear(self):
        _call(self._name, 'clear')

    def add_text(self, x, y, text, colour=None, scale=None, color=None):
        return _call(self._name, 'addText', x, y, _text(text), color if colour is None else colour, scale)

    def add_rect(self, x, y, width, height, colour=None, alpha=None, color=None):
        return _call(self._name, 'addRect', x, y, width, height, color if colour is None else colour, alpha)

    def add_line(self, x1, y1, x2, y2, colour=None, color=None):
        return _call(self._name, 'addLine', x1, y1, x2, y2, color if colour is None else colour)

    def add_bar(self, x, y, width, height, value, colour=None, background=None, color=None):
        return _call(self._name, 'addBar', x, y, width, height, value, color if colour is None else colour, background)

    def set_text(self, id, text):
        _call(self._name, 'setText', id, _text(text))

    def set_value(self, id, value):
        _call(self._name, 'setValue', id, value)

    def set_colour(self, id, colour):
        _call(self._name, 'setColour', id, colour)

    def move(self, id, x, y):
        _call(self._name, 'move', id, x, y)

    def remove(self, id):
        return _call(self._name, 'remove', id)

    def set_visible(self, on):
        _call(self._name, 'setVisible', on)

    def is_visible(self):
        return _call(self._name, 'isVisible')

    def get_players(self):
        r = _call(self._name, 'getPlayers')
        return r if isinstance(r, list) else []

    def get_size(self):
        return _call(self._name, 'getSize')

    def get_element_count(self):
        return _call(self._name, 'getElementCount')

    set_color = set_colour

ARController = ArController

class Boiler(Device):
    TYPES = ('boiler',)

    def get_temperature(self):
        return _float(_call(self._name, 'getTemperature'))

    def get_steam_rate(self):
        return _call(self._name, 'getSteamRate')

    def get_burn_rate(self):
        return _float(_call(self._name, 'getBurnRate'))

    def set_burn_rate(self, rate):
        _call(self._name, 'setBurnRate', rate)

    def get_water_sources(self):
        return _call(self._name, 'getWaterSources')

    def get_lava_sources(self):
        return _call(self._name, 'getLavaSources')

    def get_fuel(self):
        return _record(_call_table(self._name, 'getFuel'), Item)

    def get_burn_time(self):
        return _call(self._name, 'getBurnTime')

class SteamTurbine(_Powered):
    TYPES = ('steam_turbine',)

    def get_rotor_speed(self):
        return _float(_call(self._name, 'getRotorSpeed'))

    def get_steam_rate(self):
        return _call(self._name, 'getSteamRate')

    def get_valve(self):
        return _float(_call(self._name, 'getValve'))

    def set_valve(self, value):
        _call(self._name, 'setValve', value)

    def get_load(self):
        return _float(_call(self._name, 'getLoad'))

    def set_load(self, value):
        _call(self._name, 'setLoad', value)

    def get_efficiency(self):
        return _float(_call(self._name, 'getEfficiency'))

    def get_output(self):
        return _call(self._name, 'getOutput')

    def is_tripped(self):
        return _call(self._name, 'isTripped')

    def reset(self):
        return _call(self._name, 'reset')

class WindTurbine(_Powered):
    TYPES = ('wind_turbine',)

    def get_wind_speed(self):
        return _float(_call(self._name, 'getWindSpeed'))

    def get_rotor_speed(self):
        return _float(_call(self._name, 'getRotorSpeed'))

    def get_pitch(self):
        return _float(_call(self._name, 'getPitch'))

    def set_pitch(self, degrees):
        _call(self._name, 'setPitch', degrees)

    def get_brake(self):
        return _call(self._name, 'getBrake')

    def set_brake(self, on):
        _call(self._name, 'setBrake', on)

    def get_output(self):
        return _call(self._name, 'getOutput')

    def get_damage(self):
        return _float(_call(self._name, 'getDamage'))

    def is_broken(self):
        return _call(self._name, 'isBroken')

    def get_obstruction(self):
        return _float(_call(self._name, 'getObstruction'))

    def get_blade_length(self):
        return _float(_call(self._name, 'getBladeLength'))

    def get_rated_speed(self):
        return _float(_call(self._name, 'getRatedSpeed'))

    def get_rated_power(self):
        return _call(self._name, 'getRatedPower')

    blade_length = get_blade_length
    rated_speed = get_rated_speed
    rated_power = get_rated_power

class HydroTurbine(_Powered):
    TYPES = ('hydro_turbine',)

    def get_flow(self):
        return _call(self._name, 'getFlow')

    def get_gate(self):
        return _float(_call(self._name, 'getGate'))

    def set_gate(self, value):
        _call(self._name, 'setGate', value)

    def get_output(self):
        return _call(self._name, 'getOutput')

class FissionReactor(Device):
    TYPES = ('fission_reactor',)

    def get_control_rods(self):
        return _float(_call(self._name, 'getControlRods'))

    def set_control_rods(self, value):
        _call(self._name, 'setControlRods', value)

    def scram(self):
        _call(self._name, 'scram')

    def get_power(self):
        return _float(_call(self._name, 'getPower'))

    def get_reactivity(self):
        return _float(_call(self._name, 'getReactivity'))

    def get_temperature(self):
        return _float(_call(self._name, 'getTemperature'))

    def get_max_temperature(self):
        return _float(_call(self._name, 'getMaxTemperature'))

    def get_steam_rate(self):
        return _call(self._name, 'getSteamRate')

    def get_xenon(self):
        return _float(_call(self._name, 'getXenon'))

    def get_fuel_rods(self):
        return _call(self._name, 'getFuelRods')

    def get_fuel(self):
        return _records(_call(self._name, 'getFuel'), FuelRod)

    def get_coolant(self):
        return _call(self._name, 'getCoolant')

    def get_moderators(self):
        return _call(self._name, 'getModerators')

    def get_shielding(self):
        return _float(_call(self._name, 'getShielding'))

    def get_radiation(self):
        return _float(_call(self._name, 'getRadiation'))

class Rtg(_Powered):
    TYPES = ('rtg',)

    def get_output(self):
        return _call(self._name, 'getOutput')

    def get_fuel_rods(self):
        return _call(self._name, 'getFuelRods')

    def get_fuel_left(self):
        return _float(_call(self._name, 'getFuelLeft'))

RTG = Rtg

class BatteryBank(_Powered):
    TYPES = ('battery_bank',)

    def get_fill(self):
        return _float(_call(self._name, 'getFill'))

    def get_input_rate(self):
        return _call(self._name, 'getInputRate')

    def get_output_rate(self):
        return _call(self._name, 'getOutputRate')

    def get_mode(self):
        return _call(self._name, 'getMode')

    def set_mode(self, mode):
        _call(self._name, 'setMode', mode)

class GridInterface(Device):
    TYPES = ('grid_interface',)

    def get_devices(self):
        return _records(_call(self._name, 'getDevices'))

    def get_supply(self):
        return _call(self._name, 'getSupply')

    def get_demand(self):
        return _call(self._name, 'getDemand')

    def get_transfer(self):
        return _call(self._name, 'getTransfer')

    def get_stored(self):
        return _call(self._name, 'getStored')

    def get_storage_capacity(self):
        return _call(self._name, 'getStorageCapacity')

    def get_limit(self):
        return _call(self._name, 'getLimit')

    def is_powered(self):
        return _call(self._name, 'isPowered')

    def get_cable_count(self):
        return _call(self._name, 'getCableCount')

class Lamp(Device):
    TYPES = ('lamp',)

    def set_on(self, on):
        _call(self._name, 'setOn', on)

    def is_on(self):
        return _call(self._name, 'isOn')

    def set_brightness(self, level):
        _call(self._name, 'setBrightness', level)

    def get_brightness(self):
        return _call(self._name, 'getBrightness')

    def set_colour(self, rgb):
        _call(self._name, 'setColour', rgb)

    def get_colour(self):
        return _call(self._name, 'getColour')

    def is_powered(self):
        return _call(self._name, 'isPowered')

    def is_lit(self):
        return _call(self._name, 'isLit')

    def get_kind(self):
        return _call(self._name, 'getKind')

    def get_power_use(self):
        return _call(self._name, 'getPowerUse')

    set_color = set_colour
    get_color = get_colour

class Machine(_Powered):
    TYPES = ('machine', 'electric_furnace', 'crusher', 'arc_furnace')

    def start(self, count=None):
        return _pair(_call(self._name, 'start', count))

    def stop(self):
        _call(self._name, 'stop')

    def is_running(self):
        return _call(self._name, 'isRunning')

    def get_remaining(self):
        return _call(self._name, 'getRemaining')

    def get_progress(self):
        return _float(_call(self._name, 'getProgress'))

    def get_recipe(self):
        return _recipe(_call_table(self._name, 'getRecipe'))

    def get_items(self):
        return _records(_call(self._name, 'getItems'), Item)

    def get_made(self):
        return _call(self._name, 'getMade')

    def get_energy_use(self):
        return _call(self._name, 'getEnergyUse')

class Centrifuge(Machine):
    TYPES = ('centrifuge',)

    def set_speed(self, rpm):
        _call(self._name, 'setSpeed', rpm)

    def get_speed(self):
        return _float(_call(self._name, 'getSpeed'))

    def get_target_speed(self):
        return _float(_call(self._name, 'getTargetSpeed'))

    def get_vibration(self):
        return _float(_call(self._name, 'getVibration'))

    def is_crashed(self):
        return _call(self._name, 'isCrashed')

    def repair(self):
        return _pair(_call(self._name, 'repair'))

_FIELDS = {
    'char': ('ch',),
    'key': ('key', 'held'),
    'key_up': ('key',),
    'paste': ('text',),
    'mouse_click': ('button', 'x', 'y'),
    'mouse_up': ('button', 'x', 'y'),
    'mouse_drag': ('button', 'x', 'y'),
    'mouse_scroll': ('direction', 'x', 'y'),
    'monitor_touch': ('side', 'x', 'y'),
    'monitor_resize': ('side',),
    'peripheral': ('side',),
    'peripheral_detach': ('side',),
    'disk': ('side',),
    'disk_eject': ('side',),
    'speaker_audio_empty': ('side',),
    'term_resize': (),
    'redstone': (),
    'turtle_inventory': (),
    'terminate': (),
    'timer': ('id',),
    'alarm': ('id',),
    'rednet_message': ('sender', 'message', 'protocol'),
    'modem_message': ('side', 'channel', 'reply_channel', 'message', 'distance'),
    'task_complete': ('id', 'success'),
    'fusion_ignited': ('side',),
    'fusion_quench': ('side', 'reason'),
    'fusion_low_fuel': ('side', 'fuel'),
    'quantum_message': ('side', 'message'),
    'collision': ('side', 'result'),
    'field_failed': ('side', 'reason'),
    'ar_viewer': ('side', 'player', 'wearing'),
    'turbine_trip': ('side', 'reason'),
    'turbine_damaged': ('side', 'damage'),
    'reactor_alarm': ('side', 'reason'),
    'reactor_scram': ('side', 'reason'),
    'machine_done': ('side', 'made', 'reason'),
    'centrifuge_crash': ('side',),
}

class Event:
    ch = key = held = text = button = direction = side = x = y = id = None
    sender = message = protocol = channel = reply_channel = distance = success = None
    reason = fuel = result = player = wearing = damage = made = None

    def __init__(self, name, *values):
        self.name = name
        self.values = values
        fields = _FIELDS.get(name, ())
        for i, field in enumerate(fields):
            setattr(self, field, values[i] if i < len(values) else None)
        if name == 'key':
            self.held = bool(self.held)
        elif name == 'paste' and len(values) > 1 and isinstance(values[1], str):
            self.text = values[1]
        elif name == 'task_complete':
            self.success = bool(self.success)
            self.values = values[2:]
        elif name == 'ar_viewer':
            self.wearing = bool(self.wearing)
        elif name == 'collision' and isinstance(self.result, dict):
            self.result = _collision(self.result)
        elif name == 'turbine_damaged':
            self.damage = _float(self.damage)
        self._raw = (name,) + values

    def __iter__(self):
        return iter(self._raw)

    def __getitem__(self, index):
        return self._raw[index]

    def __len__(self):
        return len(self._raw)

    def __eq__(self, other):
        if isinstance(other, Event):
            return self._raw == other._raw
        if isinstance(other, tuple):
            return self._raw == other
        return NotImplemented

    def __hash__(self):
        return hash(self._raw)

    def __repr__(self):
        fields = _FIELDS.get(self.name)
        if fields is None:
            return f"Event({self.name!r}, values={self.values!r})"
        parts = [repr(self.name)] + [f"{f}={getattr(self, f)!r}" for f in fields]
        if self.name == 'task_complete' and self.values:
            parts.append(f"values={self.values!r}")
        return f"Event({', '.join(parts)})"

def pull_event(filter=None):
    return Event(*_pull(filter, False))

def pull_event_raw(filter=None):
    return Event(*_pull(filter, True))
]==])
end
