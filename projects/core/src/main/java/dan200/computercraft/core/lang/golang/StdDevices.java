// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import org.jspecify.annotations.Nullable;

final class StdDevices {
    private StdDevices() {
    }

    static @Nullable String source(String path) {
        return switch (path) {
            case "cc/device" -> DEVICE + StdUnleashed.COLLISION;
            case "cc/monitor" -> device("monitor", "Monitor", "a monitor", "monitor", "") + term("Monitor") + MONITOR;
            case "cc/holoprojector" -> device("holoprojector", "Holoprojector", "a holoprojector", "holoprojector", "")
                + term("Holoprojector") + HOLOPROJECTOR;
            case "cc/printer" -> device("printer", "Printer", "a printer", "printer", "") + PRINTER;
            case "cc/speaker" -> device("speaker", "Speaker", "a speaker", "speaker", "") + SPEAKER;
            case "cc/disk" -> device("disk", "DiskDrive", "a disk drive", "drive", "", "\"cc/lua\"") + DRIVE + DISK;
            case "cc/drive" -> DRIVE_PKG;
            case "cc/modem" -> device("modem", "Modem", "a modem", "modem", "") + MODEM;
            case "cc/redstonerelay" -> device("redstonerelay", "RedstoneRelay", "a redstone relay", "redstone_relay", "")
                + RELAY;
            case "cc/commandblock" -> device("commandblock", "CommandBlock", "a command block", "command", "")
                + COMMAND_BLOCK;
            case "cc/quantumrelay" -> device("quantumrelay", "QuantumRelay", "a quantum relay", "quantum_relay", "")
                + QUANTUM;
            case "cc/workbench" -> device("workbench", "Workbench", "a crafting table on a turtle", "workbench", "")
                + WORKBENCH;
            case "cc/inventory" -> device("inventory", "Inventory", "a block with slots (a chest, a barrel, a turtle)",
                "inventory", "") + INVENTORY;
            case "cc/fluidstorage" -> device("fluidstorage", "FluidStorage", "a block that holds fluids",
                "fluid_storage", "") + FLUID;
            case "cc/energystorage" -> device("energystorage", "EnergyStorage", "a block that holds energy",
                "energy_storage", "") + ENERGY;
            case "cc/commands" -> COMMANDS;
            case "cc/pocket" -> POCKET;
            case "cc/clipboard" -> CLIPBOARD;
            default -> StdUnleashed.source(path);
        };
    }

    static String computerDevice() {
        return device(null, "Computer", "another computer (or a turtle) next to this one", "computer", "turtle")
            + COMPUTER;
    }

    static String device(@Nullable String pkg, String type, String what, String kind, String kind2, String... imports) {
        var sb = new StringBuilder();
        if (pkg != null) {
            sb.append("package ").append(pkg).append("\n\nimport (\n    \"cc/device\"\n");
            for (var i : imports) sb.append("    ").append(i).append('\n');
            sb.append(")\n\n");
        }
        sb.append("""
            // %T is WHAT, found by its peripheral name ("right", "KIND_0").
            type %T struct {
                name string
            }

            // Find is the first KIND the computer can see (next to it or through a wired modem), or nil when there is none.
            func Find() *%T {
                names := device.Names("KIND", "KIND2")
                if len(names) == 0 {
                    return nil
                }
                return &%T{names[0]}
            }

            // FindAll is every KIND the computer can see, in peripheral.getNames order.
            func FindAll() []*%T {
                var out []*%T
                for _, n := range device.Names("KIND", "KIND2") {
                    out = append(out, &%T{n})
                }
                return out
            }

            // Wrap is the KIND with this name or side, or nil when there is no KIND there.
            func Wrap(name string) *%T {
                if !HASCHECK {
                    return nil
                }
                return &%T{name}
            }

            // Name is the peripheral name: what events such as monitor_touch give as the side.
            func (d *%T) Name() string { return d.name }

            // Call calls any method of the peripheral by its Lua name and returns every result.
            func (d *%T) Call(method string, args ...any) []any { return device.Call(d.name, method, args...) }

            """.replace("HASCHECK", kind2.isEmpty() ? "device.Has(name, \"KIND\")"
                : "device.Has(name, \"KIND\") && !device.Has(name, \"KIND2\")")
            .replace("WHAT", what).replace("KIND2", kind2).replace("KIND", kind).replace("%T", type));
        return sb.toString();
    }

    private static String term(String type) {
        return """
            // Write writes text at the cursor and moves the cursor to its end.
            func (d *T) Write(text string) { d.Call("write", device.Display(text)) }

            // Blit writes text with a text and a background colour for each character, as blit characters ("0" to "f").
            func (d *T) Blit(text, textColors, backgroundColors string) {
                d.Call("blit", device.Display(text), textColors, backgroundColors)
            }

            func (d *T) Clear()                  { d.Call("clear") }
            func (d *T) ClearLine()              { d.Call("clearLine") }
            func (d *T) Scroll(lines int)        { d.Call("scroll", lines) }
            func (d *T) SetCursorPos(x, y int)   { d.Call("setCursorPos", x, y) }
            func (d *T) SetCursorBlink(on bool)  { d.Call("setCursorBlink", on) }
            func (d *T) GetCursorBlink() bool    { return device.Bool(d.Call("getCursorBlink"), 0) }
            func (d *T) SetTextColor(color int)  { d.Call("setTextColour", color) }
            func (d *T) SetTextColour(color int) { d.SetTextColor(color) }
            func (d *T) GetTextColor() int       { return device.Int(d.Call("getTextColour"), 0) }
            func (d *T) GetTextColour() int      { return d.GetTextColor() }
            func (d *T) IsColor() bool           { return device.Bool(d.Call("isColour"), 0) }
            func (d *T) IsColour() bool          { return d.IsColor() }

            func (d *T) SetBackgroundColor(color int)  { d.Call("setBackgroundColour", color) }
            func (d *T) SetBackgroundColour(color int) { d.SetBackgroundColor(color) }
            func (d *T) GetBackgroundColor() int       { return device.Int(d.Call("getBackgroundColour"), 0) }
            func (d *T) GetBackgroundColour() int      { return d.GetBackgroundColor() }

            // GetCursorPos is where the next character goes, from 1, 1 at the top left.
            func (d *T) GetCursorPos() (x, y int) {
                r := d.Call("getCursorPos")
                return device.Int(r, 0), device.Int(r, 1)
            }

            // GetSize is the width and height in characters.
            func (d *T) GetSize() (width, height int) {
                r := d.Call("getSize")
                return device.Int(r, 0), device.Int(r, 1)
            }

            // SetPaletteColor changes what a colour looks like, as 0xRRGGBB.
            func (d *T) SetPaletteColor(color, rgb int)  { d.Call("setPaletteColour", color, rgb) }
            func (d *T) SetPaletteColour(color, rgb int) { d.SetPaletteColor(color, rgb) }

            // GetPaletteColor is what a colour looks like, as 0xRRGGBB.
            func (d *T) GetPaletteColor(color int) int  { return device.RGB(d.Call("getPaletteColour", color)) }
            func (d *T) GetPaletteColour(color int) int { return d.GetPaletteColor(color) }

            // WriteAt moves the cursor to x, y and writes text, in a text colour and a background colour when given.
            func (d *T) WriteAt(x, y int, text string, colors ...int) {
                d.SetCursorPos(x, y)
                if len(colors) > 0 {
                    d.SetTextColor(colors[0])
                }
                if len(colors) > 1 {
                    d.SetBackgroundColor(colors[1])
                }
                d.Write(text)
            }

            """.replace("*T)", "*" + type + ")");
    }

    private static final String DEVICE = """
        package device

        import "cc/lua"

        // Names is the name of every peripheral of a type (or of the second type, when it is not ""), in
        // peripheral.getNames order.
        func Names(kind, kind2 string) []string

        // Has reports whether the peripheral with this name has this type.
        func Has(name, kind string) bool

        // NamesOf is the name of every peripheral with any of these types, in peripheral.getNames order.
        func NamesOf(kinds ...string) []string {
            var out []string
            r := lua.Call("peripheral.getNames")
            if len(r) == 0 {
                return out
            }
            for _, name := range Strings(r[0]) {
                for _, kind := range kinds {
                    if Has(name, kind) {
                        out = append(out, name)
                        break
                    }
                }
            }
            return out
        }

        // List is the result of an inventory's list method: the slots that are not empty, in order, and their items.
        func List(name string) ([]int, []any)

        // Display is text for the computer's screens: UTF-8 shown as the computer's own characters where it can be.
        func Display(text string) string

        // Call calls a method of the peripheral with this name and returns every result.
        func Call(name, method string, args ...any) []any {
            return lua.Call("peripheral.call", append([]any{name, method}, args...)...)
        }

        // Float is result i as a number, or 0.
        func Float(r []any, i int) float64 {
            if i < len(r) {
                switch v := r[i].(type) {
                case int:
                    return float64(v)
                case float64:
                    return v
                }
            }
            return 0
        }

        // Int is result i as a whole number, or 0.
        func Int(r []any, i int) int {
            if i < len(r) {
                switch v := r[i].(type) {
                case int:
                    return v
                case float64:
                    return int(v)
                }
            }
            return 0
        }

        // IntOr is result i as a whole number, or def when it is not a number.
        func IntOr(r []any, i int, def int) int {
            if i < len(r) {
                switch r[i].(type) {
                case int, float64:
                    return Int(r, i)
                }
            }
            return def
        }

        // Bool is result i as a bool: false unless it is true.
        func Bool(r []any, i int) bool {
            if i < len(r) {
                b, _ := r[i].(bool)
                return b
            }
            return false
        }

        // String is result i as a string, or "" when it is not a string.
        func String(r []any, i int) string {
            if i < len(r) {
                s, _ := r[i].(string)
                return s
            }
            return ""
        }

        // Strings is a Lua list as strings (nil when it is not a list).
        func Strings(v any) []string {
            l, ok := v.([]any)
            if !ok {
                return nil
            }
            out := []string{}
            for _, x := range l {
                if s, ok := x.(string); ok {
                    out = append(out, s)
                }
            }
            return out
        }

        // Map is a Lua table with string keys (nil when it is not a table).
        func Map(v any) map[string]any {
            switch t := v.(type) {
            case map[string]any:
                return t
            case []any:
                if len(t) == 0 {
                    return map[string]any{}
                }
            }
            return nil
        }

        // RGB joins the red, green and blue results (from 0 to 1) into 0xRRGGBB.
        func RGB(r []any) int {
            c := 0
            for i := 0; i < 3; i++ {
                c = c<<8 | int(Float(r, i)*255+0.5)&0xFF
            }
            return c
        }

        // Floats is the arguments as a list, for the optional ones of a call.
        func Floats(xs []float64) []any {
            out := make([]any, len(xs))
            for i, x := range xs {
                out[i] = x
            }
            return out
        }

        // Ints is the arguments as a list, for the optional ones of a call.
        func Ints(xs []int) []any {
            out := make([]any, len(xs))
            for i, x := range xs {
                out[i] = x
            }
            return out
        }

        """;

    private static final String MONITOR = """
        // SetTextScale sets the size of the text, from 0.5 to 5 in steps of 0.5. Smaller text fits more characters.
        func (d *Monitor) SetTextScale(scale float64) { d.Call("setTextScale", scale) }

        // GetTextScale is the size of the text.
        func (d *Monitor) GetTextScale() float64 { return device.Float(d.Call("getTextScale"), 0) }

        """;

    private static final String HOLOPROJECTOR = """
        // SetSize sets the width and height of the picture in characters.
        func (d *Holoprojector) SetSize(width, height int) { d.Call("setSize", width, height) }

        // SetScale sets how big the picture is in the world.
        func (d *Holoprojector) SetScale(scale float64) { d.Call("setScale", scale) }

        // GetScale is how big the picture is in the world.
        func (d *Holoprojector) GetScale() float64 { return device.Float(d.Call("getScale"), 0) }

        // SetOpacity sets how solid the picture is, from 0 (clear) to 1.
        func (d *Holoprojector) SetOpacity(opacity float64) { d.Call("setOpacity", opacity) }

        // GetOpacity is how solid the picture is, from 0 to 1.
        func (d *Holoprojector) GetOpacity() float64 { return device.Float(d.Call("getOpacity"), 0) }

        """;

    private static final String PRINTER = """
        // NewPage starts a page. It is false when there is no paper or ink.
        func (d *Printer) NewPage() bool { return device.Bool(d.Call("newPage"), 0) }

        // EndPage finishes the page and puts it in the tray. It is false when the tray is full.
        func (d *Printer) EndPage() bool { return device.Bool(d.Call("endPage"), 0) }

        // Write writes text on the page at the cursor.
        func (d *Printer) Write(text string) { d.Call("write", device.Display(text)) }

        func (d *Printer) SetCursorPos(x, y int) { d.Call("setCursorPos", x, y) }

        func (d *Printer) GetCursorPos() (x, y int) {
            r := d.Call("getCursorPos")
            return device.Int(r, 0), device.Int(r, 1)
        }

        // GetPageSize is the width and height of a page in characters.
        func (d *Printer) GetPageSize() (width, height int) {
            r := d.Call("getPageSize")
            return device.Int(r, 0), device.Int(r, 1)
        }

        // SetPageTitle names the page; without a title the name is cleared.
        func (d *Printer) SetPageTitle(title ...string) {
            if len(title) > 0 {
                d.Call("setPageTitle", title[0])
            } else {
                d.Call("setPageTitle")
            }
        }

        func (d *Printer) GetInkLevel() int   { return device.Int(d.Call("getInkLevel"), 0) }
        func (d *Printer) GetPaperLevel() int { return device.Int(d.Call("getPaperLevel"), 0) }

        """;

    private static final String SPEAKER = """
        // PlayNote plays a note block note ("harp", "bass", "bell" ...), with a volume (0 to 3) and a pitch (0 to 24)
        // when given. It is false when too many notes were played this tick.
        func (d *Speaker) PlayNote(instrument string, volumeAndPitch ...float64) bool {
            return device.Bool(d.Call("playNote", append([]any{instrument}, device.Floats(volumeAndPitch)...)...), 0)
        }

        // PlaySound plays a Minecraft sound ("minecraft:entity.cat.ambient"), with a volume and a pitch when given.
        func (d *Speaker) PlaySound(name string, volumeAndPitch ...float64) bool {
            return device.Bool(d.Call("playSound", append([]any{name}, device.Floats(volumeAndPitch)...)...), 0)
        }

        // PlayAudio plays samples from -128 to 127 at 48 kHz. It is false when the speaker's buffer is full: wait for
        // a speaker_audio_empty event and try again.
        func (d *Speaker) PlayAudio(samples []int, volume ...float64) bool {
            return device.Bool(d.Call("playAudio", append([]any{samples}, device.Floats(volume)...)...), 0)
        }

        // Stop stops every sound the speaker is playing.
        func (d *Speaker) Stop() { d.Call("stop") }

        """;

    private static final String DRIVE = """
        func (d *DiskDrive) IsDiskPresent() bool { return device.Bool(d.Call("isDiskPresent"), 0) }

        // GetDiskLabel is the label of the disk, or "" when it has none.
        func (d *DiskDrive) GetDiskLabel() string { return device.String(d.Call("getDiskLabel"), 0) }

        // SetDiskLabel labels the disk; without a label the label is cleared.
        func (d *DiskDrive) SetDiskLabel(label ...string) {
            if len(label) > 0 {
                d.Call("setDiskLabel", label[0])
            } else {
                d.Call("setDiskLabel")
            }
        }

        func (d *DiskDrive) HasData() bool { return device.Bool(d.Call("hasData"), 0) }

        // GetMountPath is where the disk's files are, such as "disk", or "" when there is no floppy disk.
        func (d *DiskDrive) GetMountPath() string { return device.String(d.Call("getMountPath"), 0) }

        func (d *DiskDrive) HasAudio() bool { return device.Bool(d.Call("hasAudio"), 0) }

        // GetAudioTitle is the title of the music disc, or "" when there is none.
        func (d *DiskDrive) GetAudioTitle() string { return device.String(d.Call("getAudioTitle"), 0) }

        func (d *DiskDrive) PlayAudio() { d.Call("playAudio") }
        func (d *DiskDrive) StopAudio() { d.Call("stopAudio") }
        func (d *DiskDrive) EjectDisk() { d.Call("ejectDisk") }

        // GetDiskID is the floppy disk's id, or -1 when there is none.
        func (d *DiskDrive) GetDiskID() int { return device.IntOr(d.Call("getDiskID"), 0, -1) }

        """;

    private static final String DISK = """
        // The disk API: the disk in the drive with this side or name.

        func diskCall(fn, name string) []any { return lua.Call("disk."+fn, name) }

        func IsPresent(name string) bool { return device.Bool(diskCall("isPresent", name), 0) }

        // GetLabel is the disk's label, or "" when it has none.
        func GetLabel(name string) string { return device.String(diskCall("getLabel", name), 0) }

        // SetLabel labels the disk ("" clears the label).
        func SetLabel(name, label string) {
            if label == "" {
                lua.Call("disk.setLabel", name)
            } else {
                lua.Call("disk.setLabel", name, label)
            }
        }

        func HasData(name string) bool { return device.Bool(diskCall("hasData", name), 0) }

        // GetMountPath is where the disk's files are, or "".
        func GetMountPath(name string) string { return device.String(diskCall("getMountPath", name), 0) }

        func HasAudio(name string) bool { return device.Bool(diskCall("hasAudio", name), 0) }

        // GetAudioTitle is the music disc's title, or "".
        func GetAudioTitle(name string) string { return device.String(diskCall("getAudioTitle", name), 0) }

        func PlayAudio(name string) { diskCall("playAudio", name) }
        func StopAudio(name string) { diskCall("stopAudio", name) }
        func Eject(name string)     { diskCall("eject", name) }

        // GetID is the floppy disk's id, or -1 when there is none.
        func GetID(name string) int { return device.IntOr(diskCall("getID", name), 0, -1) }

        """;

    private static final String DRIVE_PKG = """
        package drive

        import "cc/disk"

        // Find is the first disk drive the computer can see, or nil. The type and its methods are in cc/disk.
        func Find() *disk.DiskDrive { return disk.Find() }

        // FindAll is every disk drive the computer can see.
        func FindAll() []*disk.DiskDrive { return disk.FindAll() }

        // Wrap is the disk drive with this name or side, or nil.
        func Wrap(name string) *disk.DiskDrive { return disk.Wrap(name) }

        """;

    private static final String MODEM = """
        func (d *Modem) Open(channel int)        { d.Call("open", channel) }
        func (d *Modem) IsOpen(channel int) bool { return device.Bool(d.Call("isOpen", channel), 0) }
        func (d *Modem) Close(channel int)       { d.Call("close", channel) }
        func (d *Modem) CloseAll()               { d.Call("closeAll") }

        // Transmit sends a message on a channel; replies are asked for on replyChannel. Every computer listening on
        // the channel gets a modem_message event.
        func (d *Modem) Transmit(channel, replyChannel int, message any) {
            d.Call("transmit", channel, replyChannel, message)
        }

        func (d *Modem) IsWireless() bool { return device.Bool(d.Call("isWireless"), 0) }

        // GetNamesRemote is every peripheral on the wired network (wired modems only).
        func (d *Modem) GetNamesRemote() []string { return device.Strings(d.Call("getNamesRemote")[0]) }

        func (d *Modem) IsPresentRemote(name string) bool {
            return device.Bool(d.Call("isPresentRemote", name), 0)
        }

        // GetTypeRemote is the type of a peripheral on the network, or "".
        func (d *Modem) GetTypeRemote(name string) string { return device.String(d.Call("getTypeRemote", name), 0) }

        func (d *Modem) HasTypeRemote(name, kind string) bool {
            return device.Bool(d.Call("hasTypeRemote", name, kind), 0)
        }

        // GetMethodsRemote is the methods of a peripheral on the network, or nil when there is none.
        func (d *Modem) GetMethodsRemote(name string) []string {
            r := d.Call("getMethodsRemote", name)
            if len(r) == 0 {
                return nil
            }
            return device.Strings(r[0])
        }

        // CallRemote calls a method of a peripheral on the network and returns every result.
        func (d *Modem) CallRemote(name, method string, args ...any) []any {
            return d.Call("callRemote", append([]any{name, method}, args...)...)
        }

        // GetNameLocal is this computer's name on the wired network, or "".
        func (d *Modem) GetNameLocal() string { return device.String(d.Call("getNameLocal"), 0) }

        """;

    private static final String RELAY = """
        // Each method takes a side: "top", "bottom", "left", "right", "front" or "back".

        func (d *RedstoneRelay) SetOutput(side string, on bool) { d.Call("setOutput", side, on) }
        func (d *RedstoneRelay) GetOutput(side string) bool    { return device.Bool(d.Call("getOutput", side), 0) }
        func (d *RedstoneRelay) GetInput(side string) bool     { return device.Bool(d.Call("getInput", side), 0) }

        // SetAnalogOutput sets the signal strength on a side, from 0 to 15.
        func (d *RedstoneRelay) SetAnalogOutput(side string, strength int) {
            d.Call("setAnalogOutput", side, strength)
        }

        func (d *RedstoneRelay) GetAnalogOutput(side string) int {
            return device.Int(d.Call("getAnalogOutput", side), 0)
        }

        func (d *RedstoneRelay) GetAnalogInput(side string) int {
            return device.Int(d.Call("getAnalogInput", side), 0)
        }

        // SetBundledOutput sets the colours that are on in a bundled cable.
        func (d *RedstoneRelay) SetBundledOutput(side string, mask int) { d.Call("setBundledOutput", side, mask) }

        func (d *RedstoneRelay) GetBundledOutput(side string) int {
            return device.Int(d.Call("getBundledOutput", side), 0)
        }

        func (d *RedstoneRelay) GetBundledInput(side string) int {
            return device.Int(d.Call("getBundledInput", side), 0)
        }

        func (d *RedstoneRelay) TestBundledInput(side string, mask int) bool {
            return device.Bool(d.Call("testBundledInput", side, mask), 0)
        }

        """;

    private static final String COMPUTER = """
        func (d *Computer) TurnOn()   { d.Call("turnOn") }
        func (d *Computer) Shutdown() { d.Call("shutdown") }
        func (d *Computer) Reboot()   { d.Call("reboot") }
        func (d *Computer) GetID() int { return device.Int(d.Call("getID"), 0) }
        func (d *Computer) IsOn() bool { return device.Bool(d.Call("isOn"), 0) }

        // GetLabel is the other computer's label, or "" when it has none.
        func (d *Computer) GetLabel() string { return device.String(d.Call("getLabel"), 0) }

        """;

    private static final String COMMAND_BLOCK = """
        func (d *CommandBlock) GetCommand() string        { return device.String(d.Call("getCommand"), 0) }
        func (d *CommandBlock) SetCommand(command string) { d.Call("setCommand", command) }

        // RunCommand runs the block's command; the string is why it failed.
        func (d *CommandBlock) RunCommand() (bool, string) {
            r := d.Call("runCommand")
            return device.Bool(r, 0), device.String(r, 1)
        }

        """;

    private static final String QUANTUM = """
        func (d *QuantumRelay) IsEnabled() bool    { return device.Bool(d.Call("isEnabled"), 0) }
        func (d *QuantumRelay) SetEnabled(on bool) { d.Call("setEnabled", on) }

        // GetStats is the relay's counters, by name.
        func (d *QuantumRelay) GetStats() map[string]any {
            r := d.Call("getStats")
            if len(r) == 0 {
                return nil
            }
            return device.Map(r[0])
        }

        """;

    private static final String WORKBENCH = """
        // Craft crafts from the turtle's inventory, at most count items when given; the string is why it failed.
        func (d *Workbench) Craft(count ...int) (bool, string) {
            r := d.Call("craft", device.Ints(count)...)
            return device.Bool(r, 0), device.String(r, 1)
        }

        """;

    private static final String INVENTORY = """
        // Item is what a slot holds: its name ("minecraft:stone"), how many, and everything the game said about it.
        type Item struct {
            Name   string
            Count  int
            Detail map[string]any
        }

        func item(v any) (Item, bool) {
            m := device.Map(v)
            if m == nil {
                return Item{}, false
            }
            name, _ := m["name"].(string)
            return Item{name, device.Int([]any{m["count"]}, 0), m}, true
        }

        // Size is how many slots there are.
        func (d *Inventory) Size() int { return device.Int(d.Call("size"), 0) }

        // List is the item in every slot that is not empty, by slot number (from 1).
        func (d *Inventory) List() map[int]Item {
            out := map[int]Item{}
            slots, items := device.List(d.name)
            for i, slot := range slots {
                if it, ok := item(items[i]); ok {
                    out[slot] = it
                }
            }
            return out
        }

        // GetItemDetail is everything about the item in a slot, or nil when the slot is empty.
        func (d *Inventory) GetItemDetail(slot int) *Item {
            r := d.Call("getItemDetail", slot)
            if len(r) == 0 {
                return nil
            }
            if it, ok := item(r[0]); ok {
                return &it
            }
            return nil
        }

        // GetItemLimit is how many items fit in a slot.
        func (d *Inventory) GetItemLimit(slot int) int { return device.Int(d.Call("getItemLimit", slot), 0) }

        // PushItems moves items from a slot into another inventory on the network (a limit and a slot there are
        // optional) and returns how many moved.
        func (d *Inventory) PushItems(toName string, fromSlot int, limitAndSlot ...int) int {
            return device.Int(d.Call("pushItems", append([]any{toName, fromSlot}, device.Ints(limitAndSlot)...)...), 0)
        }

        // PullItems moves items from a slot of another inventory into this one and returns how many moved.
        func (d *Inventory) PullItems(fromName string, fromSlot int, limitAndSlot ...int) int {
            return device.Int(d.Call("pullItems", append([]any{fromName, fromSlot}, device.Ints(limitAndSlot)...)...), 0)
        }

        """;

    private static final String FLUID = """
        // Fluid is what a tank holds: its name ("minecraft:water") and how much, in millibuckets.
        type Fluid struct {
            Name   string
            Amount int
        }

        // Tanks is every tank that is not empty.
        func (d *FluidStorage) Tanks() []Fluid {
            var out []Fluid
            r := d.Call("tanks")
            if len(r) == 0 {
                return out
            }
            l, _ := r[0].([]any)
            for _, v := range l {
                if m := device.Map(v); m != nil {
                    name, _ := m["name"].(string)
                    out = append(out, Fluid{name, device.Int([]any{m["amount"]}, 0)})
                }
            }
            return out
        }

        // PushFluid moves fluid into another tank on the network (a limit and a fluid name are optional) and returns
        // how much moved.
        func (d *FluidStorage) PushFluid(toName string, limitAndFluid ...any) int {
            return device.Int(d.Call("pushFluid", append([]any{toName}, limitAndFluid...)...), 0)
        }

        // PullFluid moves fluid from another tank on the network into this one and returns how much moved.
        func (d *FluidStorage) PullFluid(fromName string, limitAndFluid ...any) int {
            return device.Int(d.Call("pullFluid", append([]any{fromName}, limitAndFluid...)...), 0)
        }

        """;

    private static final String ENERGY = """
        func (d *EnergyStorage) GetEnergy() int         { return device.Int(d.Call("getEnergy"), 0) }
        func (d *EnergyStorage) GetEnergyCapacity() int { return device.Int(d.Call("getEnergyCapacity"), 0) }

        """;

    private static final String COMMANDS = """
        package commands

        import (
            "cc/device"
            "cc/lua"
        )

        func api(fn string, args ...any) []any {
            if lua.Global("commands") == nil {
                panic("cc/commands: this is not a command computer")
            }
            return lua.Call("commands."+fn, args...)
        }

        // Exec runs a command and waits for it, returning whether it worked and what it printed.
        func Exec(command string) (bool, []string) {
            r := api("exec", command)
            var lines []string
            if len(r) > 1 {
                lines = device.Strings(r[1])
            }
            return device.Bool(r, 0), lines
        }

        // ExecAsync starts a command and returns its task id; a task_complete event with that id comes when it ends.
        func ExecAsync(command string) int { return device.Int(api("execAsync", command), 0) }

        // List is every command there is.
        func List() []string {
            r := api("list")
            if len(r) == 0 {
                return nil
            }
            return device.Strings(r[0])
        }

        // GetBlockPosition is where this computer is in the world.
        func GetBlockPosition() (x, y, z int) {
            r := api("getBlockPosition")
            return device.Int(r, 0), device.Int(r, 1), device.Int(r, 2)
        }

        // GetBlockInfo is everything about a block: its name, state and so on.
        func GetBlockInfo(x, y, z int) map[string]any {
            r := api("getBlockInfo", x, y, z)
            if len(r) == 0 {
                return nil
            }
            return device.Map(r[0])
        }

        // GetBlockInfos is GetBlockInfo for every block in a box, x first, then z, then y.
        func GetBlockInfos(x1, y1, z1, x2, y2, z2 int) []map[string]any {
            r := api("getBlockInfos", x1, y1, z1, x2, y2, z2)
            var out []map[string]any
            if len(r) == 0 {
                return out
            }
            l, _ := r[0].([]any)
            for _, v := range l {
                out = append(out, device.Map(v))
            }
            return out
        }

        """;

    private static final String POCKET = """
        package pocket

        import (
            "cc/device"
            "cc/lua"
        )

        func api(fn string) (bool, string) {
            if lua.Global("pocket") == nil {
                panic("cc/pocket: this is not a pocket computer")
            }
            r := lua.Call("pocket." + fn)
            return device.Bool(r, 0), device.String(r, 1)
        }

        // EquipBack takes an upgrade from the player's inventory and puts it on the back; the string is why it failed.
        func EquipBack() (bool, string) { return api("equipBack") }

        // UnequipBack takes the upgrade off the back; the string is why it failed.
        func UnequipBack() (bool, string) { return api("unequipBack") }

        """;

    private static final String CLIPBOARD = """
        package clipboard

        import (
            "cc/device"
            "cc/lua"
        )

        // Set puts text on the clipboard of the player who typed on this computer in the last 5 seconds. It is false
        // when there is no such player.
        func Set(text string) bool {
            if lua.Global("clipboard") == nil {
                return false
            }
            return device.Bool(lua.Call("clipboard.set", text), 0)
        }

        """;
}
