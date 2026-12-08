// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import org.jspecify.annotations.Nullable;

final class StdCC {
    private StdCC() {
    }

    static @Nullable String source(String path) {
        return switch (path) {
            case "cc/lua" -> LUA;
            case "cc/term" -> TERM;
            case "cc/colors" -> COLORS;
            case "cc/colours" -> COLOURS;
            case "cc/turtle" -> TURTLE;
            case "cc/peripheral" -> PERIPHERAL;
            case "cc/event" -> EVENT;
            case "cc/redstone" -> REDSTONE;
            case "cc/rednet" -> REDNET;
            case "cc/fs" -> FS;
            case "cc/textutils" -> TEXTUTILS;
            case "cc/gps" -> GPS;
            case "cc/http" -> HTTP;
            case "cc/settings" -> SETTINGS;
            case "cc/keys" -> KEYS;
            case "cc/parallel" -> PARALLEL;
            case "cc/computer" -> COMPUTER + StdDevices.computerDevice();
            case "cc/shell" -> SHELL;
            default -> StdDevices.source(path);
        };
    }

    private static final String LUA = """
        package lua

        // Object is a Lua value with methods or fields, such as a peripheral, a window or a table.
        type Object struct {
            v any
        }

        var objectType = registerObjectType(&Object{})

        func registerObjectType(sample any) bool
        func call(name string, args []any) []any
        func global(name string) any
        func objCall(o *Object, method string, self bool, args []any) []any
        func objGet(o *Object, key any) any
        func objSet(o *Object, key any, value any)
        func objLen(o *Object) int
        func objKeys(o *Object) []any
        func objString(o *Object) string
        func objType(o *Object) string

        // Call calls a Lua function by name, such as "term.write" or "peripheral.find", and returns all of its results.
        func Call(name string, args ...any) []any {
            _ = objectType
            return call(name, args)
        }

        // Global is the value of a Lua global, such as "os" or "colors.red".
        func Global(name string) any {
            _ = objectType
            return global(name)
        }

        // Call calls a method the way the computer's objects expect: o.method(args).
        func (o *Object) Call(method string, args ...any) []any { return objCall(o, method, false, args) }

        // Send calls a method with the object as its first argument: o:method(args).
        func (o *Object) Send(method string, args ...any) []any { return objCall(o, method, true, args) }

        // Invoke calls the object itself, when it is a Lua function.
        func (o *Object) Invoke(args ...any) []any { return objCall(o, "", false, args) }

        func (o *Object) Get(key any) any         { return objGet(o, key) }
        func (o *Object) Set(key any, value any)  { objSet(o, key, value) }
        func (o *Object) Len() int                { return objLen(o) }
        func (o *Object) Keys() []any             { return objKeys(o) }
        func (o *Object) Type() string            { return objType(o) }
        func (o *Object) String() string          { return objString(o) }

        """;

    private static final String TERM = """
        package term

        func Write(text string)
        func Blit(text, textColors, backgroundColors string)
        func Clear()
        func ClearLine()
        func GetCursorPos() (x, y int)
        func SetCursorPos(x, y int)
        func GetCursorBlink() bool
        func SetCursorBlink(blink bool)
        func GetSize() (width, height int)
        func Scroll(n int)
        func IsColor() bool
        func IsColour() bool { return IsColor() }
        func GetTextColor() int
        func SetTextColor(color int)
        func GetBackgroundColor() int
        func SetBackgroundColor(color int)
        func GetTextColour() int              { return GetTextColor() }
        func SetTextColour(color int)         { SetTextColor(color) }
        func GetBackgroundColour() int        { return GetBackgroundColor() }
        func SetBackgroundColour(color int)   { SetBackgroundColor(color) }
        func GetPaletteColor(color int) (r, g, b float64)
        func SetPaletteColor(color int, r, g, b float64)
        func NativePaletteColor(color int) (r, g, b float64)
        func GetPaletteColour(color int) (r, g, b float64)    { return GetPaletteColor(color) }
        func SetPaletteColour(color int, r, g, b float64)     { SetPaletteColor(color, r, g, b) }

        """;

    private static final String COLORS = """
        package colors

        const (
            White     = 0x1
            Orange    = 0x2
            Magenta   = 0x4
            LightBlue = 0x8
            Yellow    = 0x10
            Lime      = 0x20
            Pink      = 0x40
            Gray      = 0x80
            Grey      = 0x80
            LightGray = 0x100
            LightGrey = 0x100
            Cyan      = 0x200
            Purple    = 0x400
            Blue      = 0x800
            Brown     = 0x1000
            Green     = 0x2000
            Red       = 0x4000
            Black     = 0x8000
        )

        // Combine joins colors into one set, as for bundled cables.
        func Combine(cs ...int) int {
            r := 0
            for _, c := range cs {
                r |= c
            }
            return r
        }

        // Subtract removes colors from a set.
        func Subtract(set int, cs ...int) int {
            for _, c := range cs {
                set &^= c
            }
            return set
        }

        // Test reports whether every color of c is in set.
        func Test(set, c int) bool { return set&c == c }

        // PackRGB turns red, green and blue between 0 and 1 into one 24-bit number.
        func PackRGB(r, g, b float64) int {
            return int(r*255)&0xFF<<16 | int(g*255)&0xFF<<8 | int(b*255)&0xFF
        }

        // UnpackRGB splits a 24-bit color into red, green and blue between 0 and 1.
        func UnpackRGB(rgb int) (r, g, b float64) {
            return float64(rgb>>16&0xFF) / 255, float64(rgb>>8&0xFF) / 255, float64(rgb&0xFF) / 255
        }

        // ToBlit is the character blit uses for a color.
        func ToBlit(c int) string {
            for i := 0; i < 16; i++ {
                if c == 1<<i {
                    return string("0123456789abcdef"[i])
                }
            }
            panic("invalid color")
        }

        // FromBlit is the color of a blit character.
        func FromBlit(s string) int {
            if len(s) != 1 {
                return 0
            }
            c := s[0]
            switch {
            case c >= '0' && c <= '9':
                return 1 << (c - '0')
            case c >= 'a' && c <= 'f':
                return 1 << (c - 'a' + 10)
            }
            return 0
        }

        """;

    private static final String COLOURS = """
        package colours

        const (
            White     = 0x1
            Orange    = 0x2
            Magenta   = 0x4
            LightBlue = 0x8
            Yellow    = 0x10
            Lime      = 0x20
            Pink      = 0x40
            Gray      = 0x80
            Grey      = 0x80
            LightGray = 0x100
            LightGrey = 0x100
            Cyan      = 0x200
            Purple    = 0x400
            Blue      = 0x800
            Brown     = 0x1000
            Green     = 0x2000
            Red       = 0x4000
            Black     = 0x8000
        )

        // Combine joins colors into one set, as for bundled cables.
        func Combine(cs ...int) int {
            r := 0
            for _, c := range cs {
                r |= c
            }
            return r
        }

        // Subtract removes colors from a set.
        func Subtract(set int, cs ...int) int {
            for _, c := range cs {
                set &^= c
            }
            return set
        }

        // Test reports whether every color of c is in set.
        func Test(set, c int) bool { return set&c == c }

        // PackRGB turns red, green and blue between 0 and 1 into one 24-bit number.
        func PackRGB(r, g, b float64) int {
            return int(r*255)&0xFF<<16 | int(g*255)&0xFF<<8 | int(b*255)&0xFF
        }

        // UnpackRGB splits a 24-bit color into red, green and blue between 0 and 1.
        func UnpackRGB(rgb int) (r, g, b float64) {
            return float64(rgb>>16&0xFF) / 255, float64(rgb>>8&0xFF) / 255, float64(rgb&0xFF) / 255
        }

        // ToBlit is the character blit uses for a color.
        func ToBlit(c int) string {
            for i := 0; i < 16; i++ {
                if c == 1<<i {
                    return string("0123456789abcdef"[i])
                }
            }
            panic("invalid color")
        }

        // FromBlit is the color of a blit character.
        func FromBlit(s string) int {
            if len(s) != 1 {
                return 0
            }
            c := s[0]
            switch {
            case c >= '0' && c <= '9':
                return 1 << (c - '0')
            case c >= 'a' && c <= 'f':
                return 1 << (c - 'a' + 10)
            }
            return 0
        }

        """;

    private static final String TURTLE = """
        package turtle

        // Item is what a slot of the turtle holds.
        type Item struct {
            Name  string
            Count int
        }

        // Block is a block in front of, above or below the turtle.
        type Block struct {
            Name  string
            State map[string]any
            Tags  map[string]bool
        }

        func Forward() (bool, string)
        func Back() (bool, string)
        func Up() (bool, string)
        func Down() (bool, string)
        func TurnLeft() (bool, string)
        func TurnRight() (bool, string)
        func Dig() (bool, string)
        func DigUp() (bool, string)
        func DigDown() (bool, string)
        func Place() (bool, string)
        func PlaceUp() (bool, string)
        func PlaceDown() (bool, string)
        func Attack() (bool, string)
        func AttackUp() (bool, string)
        func AttackDown() (bool, string)
        func Detect() bool
        func DetectUp() bool
        func DetectDown() bool
        func Compare() bool
        func CompareUp() bool
        func CompareDown() bool
        func CompareTo(slot int) bool
        func Drop(count int) (bool, string)
        func DropUp(count int) (bool, string)
        func DropDown(count int) (bool, string)
        func Suck(count int) (bool, string)
        func SuckUp(count int) (bool, string)
        func SuckDown(count int) (bool, string)
        func Select(slot int) bool
        func GetSelectedSlot() int
        func GetItemCount(slot int) int
        func GetItemSpace(slot int) int
        func GetItemDetail(slot int) (Item, bool)
        func TransferTo(slot, count int) bool
        func GetFuelLevel() int
        func GetFuelLimit() int
        func Refuel(count int) (bool, string)
        func Inspect() (Block, bool)
        func InspectUp() (Block, bool)
        func InspectDown() (Block, bool)
        func EquipLeft() (bool, string)
        func EquipRight() (bool, string)
        func Craft(limit int) (bool, string)

        """;

    private static final String PERIPHERAL = """
        package peripheral

        import "cc/lua"

        func GetNames() []string
        func IsPresent(name string) bool
        func GetType(name string) string
        func HasType(name, kind string) bool
        func GetMethods(name string) []string

        // Call calls a method of the peripheral with that name.
        func Call(name, method string, args ...any) []any {
            return lua.Call("peripheral.call", append([]any{name, method}, args...)...)
        }

        // Wrap is the peripheral with that name, or nil when there is none.
        func Wrap(name string) *lua.Object {
            r := lua.Call("peripheral.wrap", name)
            if len(r) == 0 {
                return nil
            }
            o, _ := r[0].(*lua.Object)
            return o
        }

        // Find is every attached peripheral of a type, such as "monitor".
        func Find(kind string) []*lua.Object {
            var out []*lua.Object
            for _, v := range lua.Call("peripheral.find", kind) {
                if o, ok := v.(*lua.Object); ok {
                    out = append(out, o)
                }
            }
            return out
        }

        """;

    private static final String EVENT = """
        package event

        import "cc/device"

        // Pull waits for an event and returns its name and parameters. With a filter it waits for that kind of event.
        // Pressing Ctrl+T ends the program.
        func Pull(filter ...string) (string, []any) {
            f := ""
            if len(filter) > 0 {
                f = filter[0]
            }
            return pull(f, false)
        }

        // PullRaw is like Pull, but returns "terminate" events instead of ending the program.
        func PullRaw(filter ...string) (string, []any) {
            f := ""
            if len(filter) > 0 {
                f = filter[0]
            }
            return pull(f, true)
        }

        func pull(filter string, raw bool) (string, []any)

        // Queue adds an event to the computer's event queue.
        func Queue(name string, args ...any)

        // StartTimer starts a timer; a "timer" event with the returned id comes after that many seconds.
        func StartTimer(seconds float64) int

        // CancelTimer stops a timer.
        func CancelTimer(id int)

        // Event is an event with its values in named fields. Only the fields of its kind are set:
        //   char: Ch                      key: Key, Held          key_up: Key        paste: Text
        //   mouse_click, mouse_up, mouse_drag: Button, X, Y       mouse_scroll: Direction, X, Y
        //   monitor_touch: Side, X, Y     monitor_resize, peripheral, peripheral_detach, disk, disk_eject,
        //   speaker_audio_empty: Side     timer, alarm: ID
        //   rednet_message: Sender, Message, Protocol
        //   modem_message: Side, Channel, ReplyChannel, Message, Distance (HasDistance is false when it is not known)
        //   task_complete: ID, Success, and the rest in Values
        // The Unleashed machines:
        //   fusion_ignited: Side          fusion_quench, field_failed: Side, Reason
        //   fusion_low_fuel: Side, Fuel   quantum_message: Side, Message
        //   collision: Side, Result       ar_viewer: Side, Player, Wearing
        //   turbine_trip, reactor_alarm, reactor_scram: Side, Reason
        //   turbine_damaged: Side, Damage machine_done: Side, Made, Reason
        //   centrifuge_crash: Side
        // Values is every value of the event (after its name), as Pull gives them.
        type Event struct {
            Name         string
            Values       []any
            Side         string
            X, Y         int
            Button       int
            Direction    int
            Key          int
            Held         bool
            Ch           string
            Text         string
            ID           int
            Sender       int
            Message      any
            Protocol     string
            Channel      int
            ReplyChannel int
            Distance     float64
            HasDistance  bool
            Success      bool
            Reason       string
            Fuel         int
            Result       *device.Collision
            Player       string
            Wearing      bool
            Damage       float64
            Made         int
        }

        // PullEvent waits for an event and returns it with its fields filled in. With a filter it waits for that kind
        // of event. Pressing Ctrl+T ends the program.
        func PullEvent(filter ...string) Event { return Parse(Pull(filter...)) }

        // PullEventRaw is like PullEvent, but returns "terminate" events instead of ending the program.
        func PullEventRaw(filter ...string) Event { return Parse(PullRaw(filter...)) }

        func evInt(v []any, i int) int {
            if i < len(v) {
                switch x := v[i].(type) {
                case int:
                    return x
                case float64:
                    return int(x)
                }
            }
            return 0
        }

        func evFloat(v []any, i int) float64 {
            if i < len(v) {
                switch x := v[i].(type) {
                case int:
                    return float64(x)
                case float64:
                    return x
                }
            }
            return 0
        }

        func evString(v []any, i int) string {
            if i < len(v) {
                s, _ := v[i].(string)
                return s
            }
            return ""
        }

        func evBool(v []any, i int) bool {
            if i < len(v) {
                b, _ := v[i].(bool)
                return b
            }
            return false
        }

        func evAny(v []any, i int) any {
            if i < len(v) {
                return v[i]
            }
            return nil
        }

        // Parse fills in an Event from a name and values, such as those Pull returns: event.Parse(event.Pull()).
        func Parse(name string, values []any) Event {
            ev := Event{Name: name, Values: values}
            switch name {
            case "char":
                ev.Ch = evString(values, 0)
            case "key":
                ev.Key = evInt(values, 0)
                ev.Held = evBool(values, 1)
            case "key_up":
                ev.Key = evInt(values, 0)
            case "paste":
                ev.Text = evString(values, 0)
            case "mouse_click", "mouse_up", "mouse_drag":
                ev.Button, ev.X, ev.Y = evInt(values, 0), evInt(values, 1), evInt(values, 2)
            case "mouse_scroll":
                ev.Direction, ev.X, ev.Y = evInt(values, 0), evInt(values, 1), evInt(values, 2)
            case "monitor_touch":
                ev.Side, ev.X, ev.Y = evString(values, 0), evInt(values, 1), evInt(values, 2)
            case "monitor_resize", "peripheral", "peripheral_detach", "disk", "disk_eject", "speaker_audio_empty",
                "fusion_ignited", "centrifuge_crash":
                ev.Side = evString(values, 0)
            case "fusion_quench", "field_failed", "turbine_trip", "reactor_alarm", "reactor_scram":
                ev.Side, ev.Reason = evString(values, 0), evString(values, 1)
            case "turbine_damaged":
                ev.Side, ev.Damage = evString(values, 0), evFloat(values, 1)
            case "machine_done":
                ev.Side, ev.Made, ev.Reason = evString(values, 0), evInt(values, 1), evString(values, 2)
            case "fusion_low_fuel":
                ev.Side, ev.Fuel = evString(values, 0), evInt(values, 1)
            case "quantum_message":
                ev.Side, ev.Message = evString(values, 0), evAny(values, 1)
            case "collision":
                ev.Side, ev.Result = evString(values, 0), device.ParseCollision(evAny(values, 1))
            case "ar_viewer":
                ev.Side, ev.Player, ev.Wearing = evString(values, 0), evString(values, 1), evBool(values, 2)
            case "timer", "alarm":
                ev.ID = evInt(values, 0)
            case "rednet_message":
                ev.Sender, ev.Message, ev.Protocol = evInt(values, 0), evAny(values, 1), evString(values, 2)
            case "modem_message":
                ev.Side, ev.Channel, ev.ReplyChannel = evString(values, 0), evInt(values, 1), evInt(values, 2)
                ev.Message = evAny(values, 3)
                switch d := evAny(values, 4).(type) {
                case int:
                    ev.Distance, ev.HasDistance = float64(d), true
                case float64:
                    ev.Distance, ev.HasDistance = d, true
                }
            case "task_complete":
                ev.ID, ev.Success = evInt(values, 0), evBool(values, 1)
                if len(values) > 2 {
                    ev.Values = values[2:]
                } else {
                    ev.Values = nil
                }
            }
            return ev
        }

        """;

    private static final String REDSTONE = """
        package redstone

        func GetSides() []string
        func GetInput(side string) bool
        func SetOutput(side string, on bool)
        func GetOutput(side string) bool
        func GetAnalogInput(side string) int
        func SetAnalogOutput(side string, strength int)
        func GetAnalogOutput(side string) int
        func GetBundledInput(side string) int
        func GetBundledOutput(side string) int
        func SetBundledOutput(side string, colors int)
        func TestBundledInput(side string, color int) bool

        """;

    private static final String REDNET = """
        package rednet

        func Open(modem string)
        func Close(modem string)
        func IsOpen(modem string) bool
        func Send(id int, message any, protocol string) bool
        func Broadcast(message any, protocol string)

        // Receive waits for a message (for at most timeout seconds when timeout is above 0). ok is false on timeout.
        func Receive(protocol string, timeout float64) (id int, message any, sentProtocol string, ok bool)
        func Host(protocol, hostname string)
        func Unhost(protocol string)
        func Lookup(protocol, hostname string) []int

        """;

    private static final String FS = """
        package fs

        import "errors"

        func list(path string) ([]string, string)
        func getSize(path string) (int, string)
        func run(op string, a, b string) string
        func readFile(path string) (string, string)
        func writeFile(path, data string, appendMode bool) string

        func fail(msg string) error {
            if msg == "" {
                return nil
            }
            return errors.New(msg)
        }

        func List(path string) ([]string, error) {
            l, msg := list(path)
            return l, fail(msg)
        }

        func GetSize(path string) (int, error) {
            n, msg := getSize(path)
            return n, fail(msg)
        }

        func MakeDir(path string) error      { return fail(run("makeDir", path, "")) }
        func Move(from, to string) error     { return fail(run("move", from, to)) }
        func Copy(from, to string) error     { return fail(run("copy", from, to)) }
        func Delete(path string) error       { return fail(run("delete", path, "")) }

        func ReadFile(path string) (string, error) {
            s, msg := readFile(path)
            return s, fail(msg)
        }

        func WriteFile(path, data string) error  { return fail(writeFile(path, data, false)) }
        func AppendFile(path, data string) error { return fail(writeFile(path, data, true)) }

        func Exists(path string) bool
        func IsDir(path string) bool
        func IsReadOnly(path string) bool
        func IsDriveRoot(path string) bool
        func GetFreeSpace(path string) int
        func GetCapacity(path string) int
        func Combine(parts ...string) string
        func GetName(path string) string
        func GetDir(path string) string
        func GetDrive(path string) string
        func Find(pattern string) []string

        """;

    private static final String TEXTUTILS = """
        package textutils

        import "errors"

        func Serialize(v any) string
        func SerializeCompact(v any) string
        func Unserialize(s string) any
        func SerializeJSON(v any) string
        func unserializeJSON(s string) (any, string)

        // UnserializeJSON reads JSON into maps (map[string]any), lists ([]any), strings, numbers and booleans.
        func UnserializeJSON(s string) (any, error) {
            v, msg := unserializeJSON(s)
            if msg != "" {
                return nil, errors.New(msg)
            }
            return v, nil
        }

        func SlowWrite(text string, rate float64)
        func SlowPrint(text string, rate float64)
        func FormatTime(t float64, twentyFourHour bool) string
        func PagedPrint(text string) int
        func URLEncode(s string) string

        // Tabulate prints rows in columns, like textutils.tabulate.
        func Tabulate(rows ...[]string)

        """;

    private static final String GPS = """
        package gps

        // Locate asks GPS hosts where this computer is, waiting at most timeout seconds. ok is false when it cannot tell.
        func Locate(timeout float64) (x, y, z float64, ok bool)

        """;

    private static final String HTTP = """
        package http

        import "errors"

        // Response is the answer to a request.
        type Response struct {
            Code    int
            Body    string
            Headers map[string]string
        }

        func request(method, url, body string, headers map[string]string) (int, string, map[string]string, string)

        func do(method, url, body string, headers map[string]string) (*Response, error) {
            code, text, h, msg := request(method, url, body, headers)
            if msg != "" {
                if code != 0 {
                    return &Response{code, text, h}, errors.New(msg)
                }
                return nil, errors.New(msg)
            }
            return &Response{code, text, h}, nil
        }

        // Get fetches a URL. Headers may be nil.
        func Get(url string, headers map[string]string) (*Response, error) { return do("GET", url, "", headers) }

        // Post sends a body to a URL. Headers may be nil.
        func Post(url, body string, headers map[string]string) (*Response, error) {
            return do("POST", url, body, headers)
        }

        func checkURL(url string) string

        // CheckURL reports why a URL may not be fetched, or nil if it may.
        func CheckURL(url string) error {
            if msg := checkURL(url); msg != "" {
                return errors.New(msg)
            }
            return nil
        }

        """;

    private static final String SETTINGS = """
        package settings

        func Get(name string) any
        func Set(name string, value any)
        func Unset(name string)
        func Clear()
        func GetNames() []string
        func Load(path string) bool
        func Save(path string) bool

        """;

    private static final String KEYS = """
        package keys

        const (
            Space = 32
            Apostrophe = 39
            Comma = 44
            Minus = 45
            Period = 46
            Slash = 47
            Zero = 48
            One = 49
            Two = 50
            Three = 51
            Four = 52
            Five = 53
            Six = 54
            Seven = 55
            Eight = 56
            Nine = 57
            Semicolon = 59
            Equals = 61
            A = 65
            B = 66
            C = 67
            D = 68
            E = 69
            F = 70
            G = 71
            H = 72
            I = 73
            J = 74
            K = 75
            L = 76
            M = 77
            N = 78
            O = 79
            P = 80
            Q = 81
            R = 82
            S = 83
            T = 84
            U = 85
            V = 86
            W = 87
            X = 88
            Y = 89
            Z = 90
            LeftBracket = 91
            Backslash = 92
            RightBracket = 93
            Grave = 96
            Enter = 257
            Tab = 258
            Backspace = 259
            Insert = 260
            Delete = 261
            Right = 262
            Left = 263
            Down = 264
            Up = 265
            PageUp = 266
            PageDown = 267
            Home = 268
            End = 269
            CapsLock = 280
            ScrollLock = 281
            NumLock = 282
            PrintScreen = 283
            Pause = 284
            F1 = 290
            F2 = 291
            F3 = 292
            F4 = 293
            F5 = 294
            F6 = 295
            F7 = 296
            F8 = 297
            F9 = 298
            F10 = 299
            F11 = 300
            F12 = 301
            F13 = 302
            F14 = 303
            F15 = 304
            F16 = 305
            F17 = 306
            F18 = 307
            F19 = 308
            F20 = 309
            F21 = 310
            F22 = 311
            F23 = 312
            F24 = 313
            F25 = 314
            NumPad0 = 320
            NumPad1 = 321
            NumPad2 = 322
            NumPad3 = 323
            NumPad4 = 324
            NumPad5 = 325
            NumPad6 = 326
            NumPad7 = 327
            NumPad8 = 328
            NumPad9 = 329
            NumPadDecimal = 330
            NumPadDivide = 331
            NumPadMultiply = 332
            NumPadSubtract = 333
            NumPadAdd = 334
            NumPadEnter = 335
            NumPadEqual = 336
            LeftShift = 340
            LeftCtrl = 341
            LeftAlt = 342
            LeftSuper = 343
            RightShift = 344
            RightCtrl = 345
            RightAlt = 346
            Menu = 348
            Return = 257
        )

        // GetName is the name of a key code, such as "enter", or "" when it has none.
        func GetName(code int) string

        """;

    private static final String PARALLEL = """
        package parallel

        // WaitForAny runs the functions at the same time and returns the index of the first to finish.
        // The others keep running in the background until the program ends.
        func WaitForAny(fns ...func()) int {
            done := make(chan int, len(fns))
            for i, f := range fns {
                go func() {
                    f()
                    done <- i
                }()
            }
            return <-done
        }

        // WaitForAll runs the functions at the same time and returns when all of them have finished.
        func WaitForAll(fns ...func()) {
            done := make(chan int, len(fns))
            for i, f := range fns {
                go func() {
                    f()
                    done <- i
                }()
            }
            for range fns {
                <-done
            }
        }

        """;

    private static final String COMPUTER = """
        package computer

        import "cc/device"

        func ID() int
        func Label() string
        func SetLabel(label string)
        func Clock() float64
        func Time() float64
        func Day() int
        func Epoch(kind string) int
        func Version() string
        func Shutdown()
        func Reboot()

        """;

    private static final String SHELL = """
        package shell

        // Run runs a program the way the shell does and reports whether it finished without error.
        func Run(command string, args ...string) bool
        func Dir() string
        func SetDir(dir string)
        func Resolve(path string) string
        func ResolveProgram(name string) string
        func Path() string

        """;
}
