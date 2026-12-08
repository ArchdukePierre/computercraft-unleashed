
pub mod cc_crate {
    use crate::string::String;
    use crate::vec::Vec;
    use crate::option::Option;

    #[derive(Debug, Clone, PartialEq)]
    pub enum Value { Nil, Bool(bool), Number(f64), Str(String), List(Vec<Value>) }

    impl Value {
        pub fn as_str(&self) -> Option<&str> { match self { Value::Str(s) => Option::Some(s.as_str()), _ => Option::None } }
        pub fn as_number(&self) -> Option<f64> { match self { Value::Number(n) => Option::Some(*n), _ => Option::None } }
        pub fn as_bool(&self) -> Option<bool> { match self { Value::Bool(b) => Option::Some(*b), _ => Option::None } }
        pub fn is_nil(&self) -> bool { match self { Value::Nil => true, _ => false } }
    }

    impl crate::fmt::Display for Value {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result {
            match self {
                Value::Nil => f.write_str("nil"),
                Value::Bool(b) => write!(f, "{}", b),
                Value::Number(n) => write!(f, "{}", n),
                Value::Str(s) => f.write_str(s),
                Value::List(v) => write!(f, "{:?}", v),
            }
        }
    }

    impl From<&str> for Value { fn from(s: &str) -> Value { Value::Str(String::from(s)) } }
    impl From<String> for Value { fn from(s: String) -> Value { Value::Str(s) } }
    impl From<f64> for Value { fn from(n: f64) -> Value { Value::Number(n) } }
    impl From<i32> for Value { fn from(n: i32) -> Value { Value::Number(n as f64) } }
    impl From<bool> for Value { fn from(b: bool) -> Value { Value::Bool(b) } }
    impl From<u32> for Value { fn from(n: u32) -> Value { Value::Number(n as f64) } }
    impl From<i64> for Value { fn from(n: i64) -> Value { Value::Number(n as f64) } }
    impl From<usize> for Value { fn from(n: usize) -> Value { Value::Number(n as f64) } }
    impl From<Vec<Value>> for Value { fn from(v: Vec<Value>) -> Value { Value::List(v) } }

    #[lua = "rt.call_global"]
    pub fn call(name: &str, args: Vec<Value>) -> Vec<Value>;

    pub mod term {
        #[lua = "term.write"]
        pub fn write(text: &str);
        #[lua = "term.clear"]
        pub fn clear();
        #[lua = "term.clearLine"]
        pub fn clear_line();
        #[lua = "term.setCursorPos"]
        pub fn set_cursor_pos(x: i32, y: i32);
        #[lua = "term.getCursorPos"]
        pub fn cursor_pos() -> (i32, i32);
        #[lua = "term.getSize"]
        pub fn size() -> (i32, i32);
        #[lua = "term.scroll"]
        pub fn scroll(lines: i32);
        #[lua = "term.setTextColour"]
        pub fn set_text_colour(colour: u32);
        #[lua = "term.setBackgroundColour"]
        pub fn set_background_colour(colour: u32);
        #[lua = "term.getTextColour"]
        pub fn text_colour() -> u32;
        #[lua = "term.getBackgroundColour"]
        pub fn background_colour() -> u32;
        #[lua = "term.isColour"]
        pub fn is_colour() -> bool;
        #[lua = "term.setCursorBlink"]
        pub fn set_cursor_blink(blink: bool);
        #[lua = "term.blit"]
        pub fn blit(text: &str, text_colours: &str, background_colours: &str);
    }

    pub mod colours {
        pub const WHITE: u32 = 1;
        pub const ORANGE: u32 = 2;
        pub const MAGENTA: u32 = 4;
        pub const LIGHT_BLUE: u32 = 8;
        pub const YELLOW: u32 = 16;
        pub const LIME: u32 = 32;
        pub const PINK: u32 = 64;
        pub const GRAY: u32 = 128;
        pub const GREY: u32 = 128;
        pub const LIGHT_GRAY: u32 = 256;
        pub const LIGHT_GREY: u32 = 256;
        pub const CYAN: u32 = 512;
        pub const PURPLE: u32 = 1024;
        pub const BLUE: u32 = 2048;
        pub const BROWN: u32 = 4096;
        pub const GREEN: u32 = 8192;
        pub const RED: u32 = 16384;
        pub const BLACK: u32 = 32768;
    }

    pub mod colors {
        pub const WHITE: u32 = 1;
        pub const ORANGE: u32 = 2;
        pub const MAGENTA: u32 = 4;
        pub const LIGHT_BLUE: u32 = 8;
        pub const YELLOW: u32 = 16;
        pub const LIME: u32 = 32;
        pub const PINK: u32 = 64;
        pub const GRAY: u32 = 128;
        pub const LIGHT_GRAY: u32 = 256;
        pub const CYAN: u32 = 512;
        pub const PURPLE: u32 = 1024;
        pub const BLUE: u32 = 2048;
        pub const BROWN: u32 = 4096;
        pub const GREEN: u32 = 8192;
        pub const RED: u32 = 16384;
        pub const BLACK: u32 = 32768;
    }

    pub mod os {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;

        #[lua = "os.getComputerID"]
        pub fn computer_id() -> i32;
        #[lua = "os.getComputerLabel"]
        pub fn computer_label() -> Option<String>;
        #[lua = "os.setComputerLabel"]
        pub fn set_computer_label(label: &str);
        #[lua = "os.clock"]
        pub fn clock() -> f64;
        #[lua = "os.time"]
        pub fn time() -> f64;
        #[lua = "os.day"]
        pub fn day() -> i32;
        #[lua = "os.epoch"]
        pub fn epoch(kind: &str) -> u64;
        #[lua = "sleep"]
        pub fn sleep(seconds: f64);
        #[lua = "os.startTimer"]
        pub fn start_timer(seconds: f64) -> i32;
        #[lua = "os.queueEvent"]
        pub fn queue_event(name: &str);
        #[lua = "rt.pull_event"]
        pub fn pull_event() -> (String, Vec<Value>);
        #[lua = "rt.pull_event"]
        pub fn pull_event_named(name: &str) -> (String, Vec<Value>);
        #[lua = "os.shutdown"]
        pub fn shutdown();
        #[lua = "os.reboot"]
        pub fn reboot();
    }

    pub mod redstone {
        use crate::string::String;
        use crate::vec::Vec;

        #[lua = "redstone.setOutput"]
        pub fn set_output(side: &str, on: bool);
        #[lua = "redstone.getOutput"]
        pub fn output(side: &str) -> bool;
        #[lua = "redstone.getInput"]
        pub fn input(side: &str) -> bool;
        #[lua = "redstone.setAnalogOutput"]
        pub fn set_analog_output(side: &str, strength: i32);
        #[lua = "redstone.getAnalogOutput"]
        pub fn analog_output(side: &str) -> i32;
        #[lua = "redstone.getAnalogInput"]
        pub fn analog_input(side: &str) -> i32;
        #[lua = "redstone.getSides"]
        pub fn sides() -> Vec<String>;
    }

    pub mod peripheral {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;

        #[lua = "peripheral.isPresent"]
        pub fn is_present(name: &str) -> bool;
        #[lua = "peripheral.getType"]
        pub fn get_type(name: &str) -> Option<String>;
        #[lua = "peripheral.getNames"]
        pub fn names() -> Vec<String>;
        #[lua = "peripheral.getMethods"]
        pub fn methods(name: &str) -> Option<Vec<String>>;
        #[lua = "rt.peripheral_call"]
        pub fn call(name: &str, method: &str, args: Vec<Value>) -> Vec<Value>;
    }

    pub mod turtle {
        use crate::string::String;
        use crate::option::Option;

        #[derive(Debug, Clone, PartialEq)]
        pub struct Block { pub name: String }

        #[derive(Debug, Clone, PartialEq)]
        pub struct Item { pub name: String, pub count: u32 }

        #[lua = "turtle.forward"]
        pub fn forward() -> bool;
        #[lua = "turtle.back"]
        pub fn back() -> bool;
        #[lua = "turtle.up"]
        pub fn up() -> bool;
        #[lua = "turtle.down"]
        pub fn down() -> bool;
        #[lua = "turtle.turnLeft"]
        pub fn turn_left() -> bool;
        #[lua = "turtle.turnRight"]
        pub fn turn_right() -> bool;
        #[lua = "turtle.dig"]
        pub fn dig() -> bool;
        #[lua = "turtle.digUp"]
        pub fn dig_up() -> bool;
        #[lua = "turtle.digDown"]
        pub fn dig_down() -> bool;
        #[lua = "turtle.place"]
        pub fn place() -> bool;
        #[lua = "turtle.placeUp"]
        pub fn place_up() -> bool;
        #[lua = "turtle.placeDown"]
        pub fn place_down() -> bool;
        #[lua = "turtle.detect"]
        pub fn detect() -> bool;
        #[lua = "turtle.detectUp"]
        pub fn detect_up() -> bool;
        #[lua = "turtle.detectDown"]
        pub fn detect_down() -> bool;
        #[lua = "turtle.compare"]
        pub fn compare() -> bool;
        #[lua = "turtle.compareUp"]
        pub fn compare_up() -> bool;
        #[lua = "turtle.compareDown"]
        pub fn compare_down() -> bool;
        #[lua = "turtle.compareTo"]
        pub fn compare_to(slot: u32) -> bool;
        #[lua = "turtle.attack"]
        pub fn attack() -> bool;
        #[lua = "turtle.attackUp"]
        pub fn attack_up() -> bool;
        #[lua = "turtle.attackDown"]
        pub fn attack_down() -> bool;
        #[lua = "turtle.suck"]
        pub fn suck() -> bool;
        #[lua = "turtle.suckUp"]
        pub fn suck_up() -> bool;
        #[lua = "turtle.suckDown"]
        pub fn suck_down() -> bool;
        #[lua = "turtle.drop"]
        pub fn drop() -> bool;
        #[lua = "turtle.dropUp"]
        pub fn drop_up() -> bool;
        #[lua = "turtle.dropDown"]
        pub fn drop_down() -> bool;
        #[lua = "turtle.drop"]
        pub fn drop_count(count: u32) -> bool;
        #[lua = "turtle.select"]
        pub fn select(slot: u32) -> bool;
        #[lua = "turtle.getSelectedSlot"]
        pub fn selected_slot() -> u32;
        #[lua = "turtle.getItemCount"]
        pub fn item_count(slot: u32) -> u32;
        #[lua = "turtle.getItemSpace"]
        pub fn item_space(slot: u32) -> u32;
        #[lua = "turtle.getItemDetail"]
        pub fn item_detail(slot: u32) -> Option<Item>;
        #[lua = "turtle.transferTo"]
        pub fn transfer_to(slot: u32, count: u32) -> bool;
        #[lua = "rt.turtle_fuel"]
        pub fn fuel_level() -> u32;
        #[lua = "rt.turtle_fuel_limit"]
        pub fn fuel_limit() -> u32;
        #[lua = "turtle.refuel"]
        pub fn refuel() -> bool;
        #[lua = "turtle.refuel"]
        pub fn refuel_count(count: u32) -> bool;
        #[lua = "rt.turtle_inspect"]
        pub fn inspect() -> Option<Block>;
        #[lua = "rt.turtle_inspect_up"]
        pub fn inspect_up() -> Option<Block>;
        #[lua = "rt.turtle_inspect_down"]
        pub fn inspect_down() -> Option<Block>;
        #[lua = "turtle.equipLeft"]
        pub fn equip_left() -> bool;
        #[lua = "turtle.equipRight"]
        pub fn equip_right() -> bool;
        #[lua = "turtle.craft"]
        pub fn craft() -> bool;
    }

    pub mod rednet {
        use crate::string::String;
        use crate::option::Option;

        #[lua = "rednet.open"]
        pub fn open(side: &str);
        #[lua = "rednet.close"]
        pub fn close(side: &str);
        #[lua = "rednet.isOpen"]
        pub fn is_open(side: &str) -> bool;
        #[lua = "rednet.send"]
        pub fn send(id: i32, message: &str) -> bool;
        #[lua = "rednet.broadcast"]
        pub fn broadcast(message: &str);
        #[lua = "rt.rednet_receive"]
        pub fn receive() -> (i32, String);
        #[lua = "rt.rednet_receive_timeout"]
        pub fn receive_timeout(seconds: f64) -> Option<(i32, String)>;
        #[lua = "rednet.host"]
        pub fn host(protocol: &str, hostname: &str);
        #[lua = "rednet.lookup"]
        pub fn lookup(protocol: &str, hostname: &str) -> Option<i32>;
    }

    pub mod gps {
        use crate::option::Option;

        #[lua = "rt.gps_locate"]
        pub fn locate(timeout: f64) -> Option<(f64, f64, f64)>;
    }

    pub mod keys {
        pub const SPACE: u32 = 32;
        pub const ENTER: u32 = 257;
        pub const TAB: u32 = 258;
        pub const BACKSPACE: u32 = 259;
        pub const RIGHT: u32 = 262;
        pub const LEFT: u32 = 263;
        pub const DOWN: u32 = 264;
        pub const UP: u32 = 265;
        pub const A: u32 = 65;
        pub const D: u32 = 68;
        pub const E: u32 = 69;
        pub const Q: u32 = 81;
        pub const S: u32 = 83;
        pub const W: u32 = 87;
        pub const LEFT_SHIFT: u32 = 340;
        pub const LEFT_CTRL: u32 = 341;
    }

    pub mod dev {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;

        #[lua = "peripheral.hasType"]
        pub fn has_type(name: &str, kind: &str) -> Option<bool>;

        pub fn has_any_type(name: &str, kinds: &[&str]) -> bool {
            for k in kinds.iter() {
                if has_type(name, k) == Option::Some(true) {
                    return true;
                }
            }
            false
        }

        pub fn num_at(values: &Vec<Value>, i: usize) -> f64 {
            if i < values.len() {
                match values[i].as_number() { Option::Some(n) => n, Option::None => 0.0 }
            } else {
                0.0
            }
        }

        pub fn bool_at(values: &Vec<Value>, i: usize) -> bool {
            if i < values.len() { values[i].as_bool() == Option::Some(true) } else { false }
        }

        pub fn str_at(values: &Vec<Value>, i: usize) -> String {
            if i < values.len() {
                match &values[i] { Value::Str(s) => s.clone(), _ => String::new() }
            } else {
                String::new()
            }
        }

        pub fn opt_str_at(values: &Vec<Value>, i: usize) -> Option<String> {
            if i < values.len() {
                match &values[i] { Value::Str(s) => Option::Some(s.clone()), _ => Option::None }
            } else {
                Option::None
            }
        }

        pub fn opt_int_at(values: &Vec<Value>, i: usize) -> Option<i32> {
            if i < values.len() {
                match values[i].as_number() { Option::Some(n) => Option::Some(n as i32), Option::None => Option::None }
            } else {
                Option::None
            }
        }

        pub fn strings_at(values: &Vec<Value>, i: usize) -> Vec<String> {
            let mut out = Vec::new();
            if i < values.len() {
                if let Value::List(items) = &values[i] {
                    for v in items.iter() {
                        if let Value::Str(s) = v { out.push(s.clone()); }
                    }
                }
            }
            out
        }

        pub fn rgb(values: &Vec<Value>) -> u32 {
            let r = (num_at(values, 0) * 255.0 + 0.5) as u32;
            let g = (num_at(values, 1) * 255.0 + 0.5) as u32;
            let b = (num_at(values, 2) * 255.0 + 0.5) as u32;
            (r << 16) | (g << 8) | b
        }

        pub fn opt<T: Into<Value>>(v: Option<T>) -> Value {
            match v { Option::Some(x) => x.into(), Option::None => Value::Nil }
        }

        pub fn int_list(v: Vec<i32>) -> Value {
            let mut out = Vec::new();
            for n in v { out.push(Value::from(n)); }
            Value::List(out)
        }

        #[derive(Debug, Clone, PartialEq)]
        pub struct Item { pub name: String, pub count: u32 }

        #[derive(Debug, Clone, PartialEq)]
        pub struct SlotItem { pub slot: u32, pub name: String, pub count: u32 }

        #[derive(Debug, Clone, PartialEq)]
        pub struct Fluid { pub name: String, pub amount: u32 }

        #[derive(Debug, Clone, PartialEq)]
        pub struct RelayStats { pub to_wireless: u32, pub to_wired: u32, pub dropped: u32, pub enabled: bool }

        #[derive(Debug, Clone, PartialEq)]
        pub struct BlockInfo { pub name: String }

        #[lua = "peripheral.call"]
        pub fn item_detail(name: &str, method: &str, slot: i32) -> Option<Item>;
        #[lua = "rt.inventory_list"]
        pub fn inventory_list(name: &str) -> Vec<SlotItem>;
        #[lua = "rt.fluid_tanks"]
        pub fn tanks(name: &str, method: &str) -> Vec<Fluid>;
        #[lua = "rt.relay_stats"]
        pub fn relay_stats(name: &str) -> RelayStats;

        pub fn nums_at(values: &Vec<Value>, i: usize) -> Vec<f64> {
            let mut out = Vec::new();
            if i < values.len() {
                if let Value::List(items) = &values[i] {
                    for v in items.iter() {
                        if let Option::Some(n) = v.as_number() { out.push(n); }
                    }
                }
            }
            out
        }

        #[derive(Debug, Clone, PartialEq)]
        pub struct SideOutput { pub side: String, pub on: bool }

        #[derive(Debug, Clone, PartialEq)]
        pub struct Amplitude { pub re: f64, pub im: f64 }

        #[derive(Debug, Clone, PartialEq)]
        pub struct CircuitResult { pub measurements: Vec<String>, pub gates: i32 }

        #[derive(Debug, Clone, PartialEq)]
        pub struct LinkPartner { pub x: i32, pub y: i32, pub z: i32, pub dimension: String }

        #[derive(Debug, Clone, PartialEq)]
        pub struct FieldTargets { pub items: bool, pub mobs: bool, pub players: bool }

        #[derive(Debug, Clone, PartialEq)]
        pub struct FieldEntity { pub name: String, pub kind: String, pub x: f64, pub y: f64, pub z: f64, pub distance: f64 }

        #[derive(Debug, Clone, PartialEq)]
        pub struct Particle { pub name: String, pub px: f64, pub py: f64, pub pz: f64, pub energy: f64 }

        #[derive(Debug, Clone, PartialEq)]
        pub struct CollisionResult { pub energy: f64, pub kind: String, pub product: Option<String>, pub consumed: bool, pub particles: Vec<Particle> }

        #[lua = "rt.side_outputs"]
        pub fn side_outputs(name: &str) -> Vec<SideOutput>;
        #[lua = "rt.peripheral_list"]
        pub fn number_list(name: &str, method: &str) -> Vec<f64>;
        #[lua = "rt.peripheral_list"]
        pub fn amplitude_list(name: &str, method: &str) -> Vec<Amplitude>;
        #[lua = "rt.peripheral_list"]
        pub fn slot_list(name: &str, method: &str) -> Vec<SlotItem>;
        #[lua = "rt.circuit_run"]
        pub fn circuit_run(name: &str, circuit: &str) -> CircuitResult;
        #[lua = "peripheral.call"]
        pub fn link_partner(name: &str, method: &str) -> Option<LinkPartner>;
        #[lua = "peripheral.call"]
        pub fn field_targets(name: &str, method: &str) -> FieldTargets;
        #[lua = "rt.field_entities"]
        pub fn field_entities(name: &str) -> Vec<FieldEntity>;
        #[lua = "rt.collision"]
        pub fn collision_of(name: &str) -> Option<CollisionResult>;

        #[derive(Debug, Clone, PartialEq)]
        pub struct FuelRod { pub slot: i32, pub burnup: f64 }

        #[derive(Debug, Clone, PartialEq)]
        pub struct GridDevice { pub name: String, pub kind: String }

        #[derive(Debug, Clone, PartialEq)]
        pub struct Recipe { pub inputs: Vec<Item>, pub output: Item, pub energy: i64, pub time: i32 }

        #[lua = "peripheral.call"]
        pub fn item_of(name: &str, method: &str) -> Option<Item>;
        #[lua = "rt.peripheral_list"]
        pub fn fuel_rod_list(name: &str, method: &str) -> Vec<FuelRod>;
        #[lua = "rt.grid_devices"]
        pub fn grid_devices(name: &str) -> Vec<GridDevice>;
        #[lua = "rt.machine_recipe"]
        pub fn machine_recipe(name: &str) -> Option<Recipe>;
    }

    pub mod monitor {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct Monitor { name: String }

        const KINDS: [&str; 1] = ["monitor"];

        pub fn wrap(name: &str) -> Option<Monitor> {
            if dev::has_any_type(name, &KINDS) { Option::Some(Monitor { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<Monitor> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<Monitor> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl Monitor {
            pub fn find() -> Option<Monitor> { find() }
            pub fn find_all() -> Vec<Monitor> { find_all() }
            pub fn wrap(name: &str) -> Option<Monitor> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn write(&self, text: &str) { self.call("write", vec![Value::from(text)]); }
            pub fn clear(&self) { self.call("clear", Vec::new()); }
            pub fn clear_line(&self) { self.call("clearLine", Vec::new()); }
            pub fn scroll(&self, lines: i32) { self.call("scroll", vec![Value::from(lines)]); }
            pub fn set_cursor_pos(&self, x: i32, y: i32) { self.call("setCursorPos", vec![Value::from(x), Value::from(y)]); }
            pub fn cursor_pos(&self) -> (i32, i32) {
                let r = self.call("getCursorPos", Vec::new());
                (dev::num_at(&r, 0) as i32, dev::num_at(&r, 1) as i32)
            }
            pub fn set_cursor_blink(&self, blink: bool) { self.call("setCursorBlink", vec![Value::from(blink)]); }
            pub fn cursor_blink(&self) -> bool {
                let r = self.call("getCursorBlink", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn size(&self) -> (i32, i32) {
                let r = self.call("getSize", Vec::new());
                (dev::num_at(&r, 0) as i32, dev::num_at(&r, 1) as i32)
            }
            pub fn set_text_colour(&self, colour: u32) { self.call("setTextColour", vec![Value::from(colour)]); }
            pub fn set_text_color(&self, color: u32) { self.call("setTextColour", vec![Value::from(color)]); }
            pub fn text_colour(&self) -> u32 {
                let r = self.call("getTextColour", Vec::new());
                dev::num_at(&r, 0) as u32
            }
            pub fn text_color(&self) -> u32 {
                let r = self.call("getTextColour", Vec::new());
                dev::num_at(&r, 0) as u32
            }
            pub fn set_background_colour(&self, colour: u32) { self.call("setBackgroundColour", vec![Value::from(colour)]); }
            pub fn set_background_color(&self, color: u32) { self.call("setBackgroundColour", vec![Value::from(color)]); }
            pub fn background_colour(&self) -> u32 {
                let r = self.call("getBackgroundColour", Vec::new());
                dev::num_at(&r, 0) as u32
            }
            pub fn background_color(&self) -> u32 {
                let r = self.call("getBackgroundColour", Vec::new());
                dev::num_at(&r, 0) as u32
            }
            pub fn is_colour(&self) -> bool {
                let r = self.call("isColour", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn is_color(&self) -> bool {
                let r = self.call("isColour", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn blit(&self, text: &str, text_colours: &str, background_colours: &str) { self.call("blit", vec![Value::from(text), Value::from(text_colours), Value::from(background_colours)]); }
            pub fn set_palette_colour(&self, colour: u32, rgb: u32) { self.call("setPaletteColour", vec![Value::from(colour), Value::from(rgb)]); }
            pub fn set_palette_color(&self, color: u32, rgb: u32) { self.call("setPaletteColour", vec![Value::from(color), Value::from(rgb)]); }
            pub fn set_text_scale(&self, scale: f64) { self.call("setTextScale", vec![Value::from(scale)]); }
            pub fn text_scale(&self) -> f64 {
                let r = self.call("getTextScale", Vec::new());
                dev::num_at(&r, 0)
            }

            pub fn palette_colour(&self, colour: u32) -> u32 {
                let r = self.call("getPaletteColour", vec![Value::from(colour)]);
                dev::rgb(&r)
            }
            pub fn palette_color(&self, color: u32) -> u32 { self.palette_colour(color) }

            pub fn write_at(&self, x: i32, y: i32, text: &str, text_colour: u32, background_colour: u32) {
                self.set_cursor_pos(x, y);
                self.set_text_colour(text_colour);
                self.set_background_colour(background_colour);
                self.write(text);
            }
        }
    }

    pub mod holoprojector {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct Holoprojector { name: String }

        const KINDS: [&str; 1] = ["holoprojector"];

        pub fn wrap(name: &str) -> Option<Holoprojector> {
            if dev::has_any_type(name, &KINDS) { Option::Some(Holoprojector { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<Holoprojector> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<Holoprojector> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl Holoprojector {
            pub fn find() -> Option<Holoprojector> { find() }
            pub fn find_all() -> Vec<Holoprojector> { find_all() }
            pub fn wrap(name: &str) -> Option<Holoprojector> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn write(&self, text: &str) { self.call("write", vec![Value::from(text)]); }
            pub fn clear(&self) { self.call("clear", Vec::new()); }
            pub fn clear_line(&self) { self.call("clearLine", Vec::new()); }
            pub fn scroll(&self, lines: i32) { self.call("scroll", vec![Value::from(lines)]); }
            pub fn set_cursor_pos(&self, x: i32, y: i32) { self.call("setCursorPos", vec![Value::from(x), Value::from(y)]); }
            pub fn cursor_pos(&self) -> (i32, i32) {
                let r = self.call("getCursorPos", Vec::new());
                (dev::num_at(&r, 0) as i32, dev::num_at(&r, 1) as i32)
            }
            pub fn set_cursor_blink(&self, blink: bool) { self.call("setCursorBlink", vec![Value::from(blink)]); }
            pub fn cursor_blink(&self) -> bool {
                let r = self.call("getCursorBlink", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn size(&self) -> (i32, i32) {
                let r = self.call("getSize", Vec::new());
                (dev::num_at(&r, 0) as i32, dev::num_at(&r, 1) as i32)
            }
            pub fn set_text_colour(&self, colour: u32) { self.call("setTextColour", vec![Value::from(colour)]); }
            pub fn set_text_color(&self, color: u32) { self.call("setTextColour", vec![Value::from(color)]); }
            pub fn text_colour(&self) -> u32 {
                let r = self.call("getTextColour", Vec::new());
                dev::num_at(&r, 0) as u32
            }
            pub fn text_color(&self) -> u32 {
                let r = self.call("getTextColour", Vec::new());
                dev::num_at(&r, 0) as u32
            }
            pub fn set_background_colour(&self, colour: u32) { self.call("setBackgroundColour", vec![Value::from(colour)]); }
            pub fn set_background_color(&self, color: u32) { self.call("setBackgroundColour", vec![Value::from(color)]); }
            pub fn background_colour(&self) -> u32 {
                let r = self.call("getBackgroundColour", Vec::new());
                dev::num_at(&r, 0) as u32
            }
            pub fn background_color(&self) -> u32 {
                let r = self.call("getBackgroundColour", Vec::new());
                dev::num_at(&r, 0) as u32
            }
            pub fn is_colour(&self) -> bool {
                let r = self.call("isColour", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn is_color(&self) -> bool {
                let r = self.call("isColour", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn blit(&self, text: &str, text_colours: &str, background_colours: &str) { self.call("blit", vec![Value::from(text), Value::from(text_colours), Value::from(background_colours)]); }
            pub fn set_palette_colour(&self, colour: u32, rgb: u32) { self.call("setPaletteColour", vec![Value::from(colour), Value::from(rgb)]); }
            pub fn set_palette_color(&self, color: u32, rgb: u32) { self.call("setPaletteColour", vec![Value::from(color), Value::from(rgb)]); }
            pub fn set_size(&self, width: i32, height: i32) { self.call("setSize", vec![Value::from(width), Value::from(height)]); }
            pub fn set_scale(&self, scale: f64) { self.call("setScale", vec![Value::from(scale)]); }
            pub fn scale(&self) -> f64 {
                let r = self.call("getScale", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn set_opacity(&self, opacity: f64) { self.call("setOpacity", vec![Value::from(opacity)]); }
            pub fn opacity(&self) -> f64 {
                let r = self.call("getOpacity", Vec::new());
                dev::num_at(&r, 0)
            }

            pub fn palette_colour(&self, colour: u32) -> u32 {
                let r = self.call("getPaletteColour", vec![Value::from(colour)]);
                dev::rgb(&r)
            }
            pub fn palette_color(&self, color: u32) -> u32 { self.palette_colour(color) }

            pub fn write_at(&self, x: i32, y: i32, text: &str, text_colour: u32, background_colour: u32) {
                self.set_cursor_pos(x, y);
                self.set_text_colour(text_colour);
                self.set_background_colour(background_colour);
                self.write(text);
            }
        }
    }

    pub mod printer {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct Printer { name: String }

        const KINDS: [&str; 1] = ["printer"];

        pub fn wrap(name: &str) -> Option<Printer> {
            if dev::has_any_type(name, &KINDS) { Option::Some(Printer { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<Printer> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<Printer> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl Printer {
            pub fn find() -> Option<Printer> { find() }
            pub fn find_all() -> Vec<Printer> { find_all() }
            pub fn wrap(name: &str) -> Option<Printer> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn new_page(&self) -> bool {
                let r = self.call("newPage", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn end_page(&self) -> bool {
                let r = self.call("endPage", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn write(&self, text: &str) { self.call("write", vec![Value::from(text)]); }
            pub fn set_cursor_pos(&self, x: i32, y: i32) { self.call("setCursorPos", vec![Value::from(x), Value::from(y)]); }
            pub fn cursor_pos(&self) -> (i32, i32) {
                let r = self.call("getCursorPos", Vec::new());
                (dev::num_at(&r, 0) as i32, dev::num_at(&r, 1) as i32)
            }
            pub fn page_size(&self) -> (i32, i32) {
                let r = self.call("getPageSize", Vec::new());
                (dev::num_at(&r, 0) as i32, dev::num_at(&r, 1) as i32)
            }
            pub fn set_page_title(&self, title: Option<&str>) { self.call("setPageTitle", vec![dev::opt(title)]); }
            pub fn ink_level(&self) -> i32 {
                let r = self.call("getInkLevel", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn paper_level(&self) -> i32 {
                let r = self.call("getPaperLevel", Vec::new());
                dev::num_at(&r, 0) as i32
            }
        }
    }

    pub mod speaker {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct Speaker { name: String }

        const KINDS: [&str; 1] = ["speaker"];

        pub fn wrap(name: &str) -> Option<Speaker> {
            if dev::has_any_type(name, &KINDS) { Option::Some(Speaker { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<Speaker> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<Speaker> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl Speaker {
            pub fn find() -> Option<Speaker> { find() }
            pub fn find_all() -> Vec<Speaker> { find_all() }
            pub fn wrap(name: &str) -> Option<Speaker> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn play_note(&self, instrument: &str, volume: Option<f64>, pitch: Option<f64>) -> bool {
                let r = self.call("playNote", vec![Value::from(instrument), dev::opt(volume), dev::opt(pitch)]);
                dev::bool_at(&r, 0)
            }
            pub fn play_sound(&self, sound: &str, volume: Option<f64>, pitch: Option<f64>) -> bool {
                let r = self.call("playSound", vec![Value::from(sound), dev::opt(volume), dev::opt(pitch)]);
                dev::bool_at(&r, 0)
            }
            pub fn play_audio(&self, samples: Vec<i32>, volume: Option<f64>) -> bool {
                let r = self.call("playAudio", vec![dev::int_list(samples), dev::opt(volume)]);
                dev::bool_at(&r, 0)
            }
            pub fn stop(&self) { self.call("stop", Vec::new()); }
        }
    }

    pub mod disk_drive {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct DiskDrive { name: String }

        const KINDS: [&str; 1] = ["drive"];

        pub fn wrap(name: &str) -> Option<DiskDrive> {
            if dev::has_any_type(name, &KINDS) { Option::Some(DiskDrive { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<DiskDrive> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<DiskDrive> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl DiskDrive {
            pub fn find() -> Option<DiskDrive> { find() }
            pub fn find_all() -> Vec<DiskDrive> { find_all() }
            pub fn wrap(name: &str) -> Option<DiskDrive> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn is_disk_present(&self) -> bool {
                let r = self.call("isDiskPresent", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn disk_label(&self) -> Option<String> {
                let r = self.call("getDiskLabel", Vec::new());
                dev::opt_str_at(&r, 0)
            }
            pub fn set_disk_label(&self, label: Option<&str>) { self.call("setDiskLabel", vec![dev::opt(label)]); }
            pub fn has_data(&self) -> bool {
                let r = self.call("hasData", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn mount_path(&self) -> Option<String> {
                let r = self.call("getMountPath", Vec::new());
                dev::opt_str_at(&r, 0)
            }
            pub fn has_audio(&self) -> bool {
                let r = self.call("hasAudio", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn audio_title(&self) -> Option<String> {
                let r = self.call("getAudioTitle", Vec::new());
                dev::opt_str_at(&r, 0)
            }
            pub fn play_audio(&self) { self.call("playAudio", Vec::new()); }
            pub fn stop_audio(&self) { self.call("stopAudio", Vec::new()); }
            pub fn eject_disk(&self) { self.call("ejectDisk", Vec::new()); }
            pub fn disk_id(&self) -> Option<i32> {
                let r = self.call("getDiskID", Vec::new());
                dev::opt_int_at(&r, 0)
            }
        }
    }

    pub mod modem {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct Modem { name: String }

        const KINDS: [&str; 1] = ["modem"];

        pub fn wrap(name: &str) -> Option<Modem> {
            if dev::has_any_type(name, &KINDS) { Option::Some(Modem { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<Modem> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<Modem> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl Modem {
            pub fn find() -> Option<Modem> { find() }
            pub fn find_all() -> Vec<Modem> { find_all() }
            pub fn wrap(name: &str) -> Option<Modem> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn open(&self, channel: i32) { self.call("open", vec![Value::from(channel)]); }
            pub fn is_open(&self, channel: i32) -> bool {
                let r = self.call("isOpen", vec![Value::from(channel)]);
                dev::bool_at(&r, 0)
            }
            pub fn close(&self, channel: i32) { self.call("close", vec![Value::from(channel)]); }
            pub fn close_all(&self) { self.call("closeAll", Vec::new()); }
            pub fn transmit(&self, channel: i32, reply_channel: i32, message: Value) { self.call("transmit", vec![Value::from(channel), Value::from(reply_channel), message]); }
            pub fn is_wireless(&self) -> bool {
                let r = self.call("isWireless", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn names_remote(&self) -> Vec<String> {
                let r = self.call("getNamesRemote", Vec::new());
                dev::strings_at(&r, 0)
            }
            pub fn is_present_remote(&self, name: &str) -> bool {
                let r = self.call("isPresentRemote", vec![Value::from(name)]);
                dev::bool_at(&r, 0)
            }
            pub fn type_remote(&self, name: &str) -> Option<String> {
                let r = self.call("getTypeRemote", vec![Value::from(name)]);
                dev::opt_str_at(&r, 0)
            }
            pub fn has_type_remote(&self, name: &str, kind: &str) -> bool {
                let r = self.call("hasTypeRemote", vec![Value::from(name), Value::from(kind)]);
                dev::bool_at(&r, 0)
            }
            pub fn methods_remote(&self, name: &str) -> Vec<String> {
                let r = self.call("getMethodsRemote", vec![Value::from(name)]);
                dev::strings_at(&r, 0)
            }
            pub fn name_local(&self) -> Option<String> {
                let r = self.call("getNameLocal", Vec::new());
                dev::opt_str_at(&r, 0)
            }

            pub fn call_remote(&self, name: &str, method: &str, args: Vec<Value>) -> Vec<Value> {
                let mut all = vec![Value::from(name), Value::from(method)];
                for a in args { all.push(a); }
                self.call("callRemote", all)
            }
        }
    }

    pub mod redstone_relay {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct RedstoneRelay { name: String }

        const KINDS: [&str; 1] = ["redstone_relay"];

        pub fn wrap(name: &str) -> Option<RedstoneRelay> {
            if dev::has_any_type(name, &KINDS) { Option::Some(RedstoneRelay { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<RedstoneRelay> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<RedstoneRelay> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl RedstoneRelay {
            pub fn find() -> Option<RedstoneRelay> { find() }
            pub fn find_all() -> Vec<RedstoneRelay> { find_all() }
            pub fn wrap(name: &str) -> Option<RedstoneRelay> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn set_output(&self, side: &str, on: bool) { self.call("setOutput", vec![Value::from(side), Value::from(on)]); }
            pub fn output(&self, side: &str) -> bool {
                let r = self.call("getOutput", vec![Value::from(side)]);
                dev::bool_at(&r, 0)
            }
            pub fn input(&self, side: &str) -> bool {
                let r = self.call("getInput", vec![Value::from(side)]);
                dev::bool_at(&r, 0)
            }
            pub fn set_analog_output(&self, side: &str, strength: i32) { self.call("setAnalogOutput", vec![Value::from(side), Value::from(strength)]); }
            pub fn analog_output(&self, side: &str) -> i32 {
                let r = self.call("getAnalogOutput", vec![Value::from(side)]);
                dev::num_at(&r, 0) as i32
            }
            pub fn analog_input(&self, side: &str) -> i32 {
                let r = self.call("getAnalogInput", vec![Value::from(side)]);
                dev::num_at(&r, 0) as i32
            }
            pub fn set_bundled_output(&self, side: &str, mask: i32) { self.call("setBundledOutput", vec![Value::from(side), Value::from(mask)]); }
            pub fn bundled_output(&self, side: &str) -> i32 {
                let r = self.call("getBundledOutput", vec![Value::from(side)]);
                dev::num_at(&r, 0) as i32
            }
            pub fn bundled_input(&self, side: &str) -> i32 {
                let r = self.call("getBundledInput", vec![Value::from(side)]);
                dev::num_at(&r, 0) as i32
            }
            pub fn test_bundled_input(&self, side: &str, mask: i32) -> bool {
                let r = self.call("testBundledInput", vec![Value::from(side), Value::from(mask)]);
                dev::bool_at(&r, 0)
            }
        }
    }

    pub mod computer {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct Computer { name: String }

        const KINDS: [&str; 2] = ["computer", "turtle"];

        pub fn wrap(name: &str) -> Option<Computer> {
            if dev::has_any_type(name, &KINDS) { Option::Some(Computer { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<Computer> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<Computer> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl Computer {
            pub fn find() -> Option<Computer> { find() }
            pub fn find_all() -> Vec<Computer> { find_all() }
            pub fn wrap(name: &str) -> Option<Computer> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn turn_on(&self) { self.call("turnOn", Vec::new()); }
            pub fn shutdown(&self) { self.call("shutdown", Vec::new()); }
            pub fn reboot(&self) { self.call("reboot", Vec::new()); }
            pub fn id(&self) -> i32 {
                let r = self.call("getID", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn is_on(&self) -> bool {
                let r = self.call("isOn", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn label(&self) -> Option<String> {
                let r = self.call("getLabel", Vec::new());
                dev::opt_str_at(&r, 0)
            }
        }
    }

    pub mod command_block {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct CommandBlock { name: String }

        const KINDS: [&str; 1] = ["command"];

        pub fn wrap(name: &str) -> Option<CommandBlock> {
            if dev::has_any_type(name, &KINDS) { Option::Some(CommandBlock { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<CommandBlock> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<CommandBlock> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl CommandBlock {
            pub fn find() -> Option<CommandBlock> { find() }
            pub fn find_all() -> Vec<CommandBlock> { find_all() }
            pub fn wrap(name: &str) -> Option<CommandBlock> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn command(&self) -> String {
                let r = self.call("getCommand", Vec::new());
                dev::str_at(&r, 0)
            }
            pub fn set_command(&self, command: &str) { self.call("setCommand", vec![Value::from(command)]); }
            pub fn run_command(&self) -> (bool, Option<String>) {
                let r = self.call("runCommand", Vec::new());
                (dev::bool_at(&r, 0), dev::opt_str_at(&r, 1))
            }
        }
    }

    pub mod quantum_relay {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;
        use super::dev::{RelayStats, relay_stats};

        #[derive(Debug, Clone, PartialEq)]
        pub struct QuantumRelay { name: String }

        const KINDS: [&str; 1] = ["quantum_relay"];

        pub fn wrap(name: &str) -> Option<QuantumRelay> {
            if dev::has_any_type(name, &KINDS) { Option::Some(QuantumRelay { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<QuantumRelay> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<QuantumRelay> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl QuantumRelay {
            pub fn find() -> Option<QuantumRelay> { find() }
            pub fn find_all() -> Vec<QuantumRelay> { find_all() }
            pub fn wrap(name: &str) -> Option<QuantumRelay> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn is_enabled(&self) -> bool {
                let r = self.call("isEnabled", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn set_enabled(&self, on: bool) { self.call("setEnabled", vec![Value::from(on)]); }

            pub fn stats(&self) -> RelayStats { relay_stats(self.name.as_str()) }
        }
    }

    pub mod workbench {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct Workbench { name: String }

        const KINDS: [&str; 1] = ["workbench"];

        pub fn wrap(name: &str) -> Option<Workbench> {
            if dev::has_any_type(name, &KINDS) { Option::Some(Workbench { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<Workbench> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<Workbench> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl Workbench {
            pub fn find() -> Option<Workbench> { find() }
            pub fn find_all() -> Vec<Workbench> { find_all() }
            pub fn wrap(name: &str) -> Option<Workbench> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn craft(&self, count: Option<i32>) -> (bool, Option<String>) {
                let r = self.call("craft", vec![dev::opt(count)]);
                (dev::bool_at(&r, 0), dev::opt_str_at(&r, 1))
            }
        }
    }

    pub mod inventory {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;
        use super::dev::{Item, SlotItem, item_detail, inventory_list};

        #[derive(Debug, Clone, PartialEq)]
        pub struct Inventory { name: String }

        const KINDS: [&str; 1] = ["inventory"];

        pub fn wrap(name: &str) -> Option<Inventory> {
            if dev::has_any_type(name, &KINDS) { Option::Some(Inventory { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<Inventory> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<Inventory> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl Inventory {
            pub fn find() -> Option<Inventory> { find() }
            pub fn find_all() -> Vec<Inventory> { find_all() }
            pub fn wrap(name: &str) -> Option<Inventory> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn size(&self) -> i32 {
                let r = self.call("size", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn item_limit(&self, slot: i32) -> i32 {
                let r = self.call("getItemLimit", vec![Value::from(slot)]);
                dev::num_at(&r, 0) as i32
            }
            pub fn push_items(&self, to_name: &str, from_slot: i32, limit: Option<i32>, to_slot: Option<i32>) -> i32 {
                let r = self.call("pushItems", vec![Value::from(to_name), Value::from(from_slot), dev::opt(limit), dev::opt(to_slot)]);
                dev::num_at(&r, 0) as i32
            }
            pub fn pull_items(&self, from_name: &str, from_slot: i32, limit: Option<i32>, to_slot: Option<i32>) -> i32 {
                let r = self.call("pullItems", vec![Value::from(from_name), Value::from(from_slot), dev::opt(limit), dev::opt(to_slot)]);
                dev::num_at(&r, 0) as i32
            }

            pub fn item_detail(&self, slot: i32) -> Option<Item> { item_detail(self.name.as_str(), "getItemDetail", slot) }
            pub fn list(&self) -> Vec<SlotItem> { inventory_list(self.name.as_str()) }
        }
    }

    pub mod fluid_storage {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;
        use super::dev::{Fluid, tanks};

        #[derive(Debug, Clone, PartialEq)]
        pub struct FluidStorage { name: String }

        const KINDS: [&str; 1] = ["fluid_storage"];

        pub fn wrap(name: &str) -> Option<FluidStorage> {
            if dev::has_any_type(name, &KINDS) { Option::Some(FluidStorage { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<FluidStorage> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<FluidStorage> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl FluidStorage {
            pub fn find() -> Option<FluidStorage> { find() }
            pub fn find_all() -> Vec<FluidStorage> { find_all() }
            pub fn wrap(name: &str) -> Option<FluidStorage> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn push_fluid(&self, to_name: &str, limit: Option<i32>, fluid: Option<&str>) -> i32 {
                let r = self.call("pushFluid", vec![Value::from(to_name), dev::opt(limit), dev::opt(fluid)]);
                dev::num_at(&r, 0) as i32
            }
            pub fn pull_fluid(&self, from_name: &str, limit: Option<i32>, fluid: Option<&str>) -> i32 {
                let r = self.call("pullFluid", vec![Value::from(from_name), dev::opt(limit), dev::opt(fluid)]);
                dev::num_at(&r, 0) as i32
            }

            pub fn tanks(&self) -> Vec<Fluid> { tanks(self.name.as_str(), "tanks") }
        }
    }

    pub mod energy_storage {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct EnergyStorage { name: String }

        const KINDS: [&str; 1] = ["energy_storage"];

        pub fn wrap(name: &str) -> Option<EnergyStorage> {
            if dev::has_any_type(name, &KINDS) { Option::Some(EnergyStorage { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<EnergyStorage> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<EnergyStorage> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl EnergyStorage {
            pub fn find() -> Option<EnergyStorage> { find() }
            pub fn find_all() -> Vec<EnergyStorage> { find_all() }
            pub fn wrap(name: &str) -> Option<EnergyStorage> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn energy(&self) -> i32 {
                let r = self.call("getEnergy", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn energy_capacity(&self) -> i32 {
                let r = self.call("getEnergyCapacity", Vec::new());
                dev::num_at(&r, 0) as i32
            }
        }
    }

    pub mod solar_panel {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct SolarPanel { name: String }

        const KINDS: [&str; 1] = ["solar_panel"];

        pub fn wrap(name: &str) -> Option<SolarPanel> {
            if dev::has_any_type(name, &KINDS) { Option::Some(SolarPanel { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<SolarPanel> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<SolarPanel> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl SolarPanel {
            pub fn find() -> Option<SolarPanel> { find() }
            pub fn find_all() -> Vec<SolarPanel> { find_all() }
            pub fn wrap(name: &str) -> Option<SolarPanel> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn output(&self) -> i32 {
                let r = self.call("getOutput", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn light(&self) -> i32 {
                let r = self.call("getLight", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn can_see_sky(&self) -> bool {
                let r = self.call("canSeeSky", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn energy(&self) -> i64 {
                let r = self.call("getEnergy", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn energy_capacity(&self) -> i64 {
                let r = self.call("getEnergyCapacity", Vec::new());
                dev::num_at(&r, 0) as i64
            }
        }
    }

    pub mod capacitor {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;
        use super::dev::{SideOutput, side_outputs};

        #[derive(Debug, Clone, PartialEq)]
        pub struct Capacitor { name: String }

        const KINDS: [&str; 1] = ["capacitor"];

        pub fn wrap(name: &str) -> Option<Capacitor> {
            if dev::has_any_type(name, &KINDS) { Option::Some(Capacitor { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<Capacitor> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<Capacitor> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl Capacitor {
            pub fn find() -> Option<Capacitor> { find() }
            pub fn find_all() -> Vec<Capacitor> { find_all() }
            pub fn wrap(name: &str) -> Option<Capacitor> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn energy(&self) -> i64 {
                let r = self.call("getEnergy", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn energy_capacity(&self) -> i64 {
                let r = self.call("getEnergyCapacity", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn fill(&self) -> f64 {
                let r = self.call("getFill", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn input_rate(&self) -> i64 {
                let r = self.call("getInputRate", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn output_rate(&self) -> i64 {
                let r = self.call("getOutputRate", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn set_output(&self, side: &str, on: bool) { self.call("setOutput", vec![Value::from(side), Value::from(on)]); }
            pub fn output(&self, side: &str) -> bool {
                let r = self.call("getOutput", vec![Value::from(side)]);
                dev::bool_at(&r, 0)
            }

            pub fn outputs(&self) -> Vec<SideOutput> { side_outputs(self.name.as_str()) }
        }
    }

    pub mod fusion_reactor {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct FusionReactor { name: String }

        const KINDS: [&str; 1] = ["fusion_reactor"];

        pub fn wrap(name: &str) -> Option<FusionReactor> {
            if dev::has_any_type(name, &KINDS) { Option::Some(FusionReactor { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<FusionReactor> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<FusionReactor> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl FusionReactor {
            pub fn find() -> Option<FusionReactor> { find() }
            pub fn find_all() -> Vec<FusionReactor> { find_all() }
            pub fn wrap(name: &str) -> Option<FusionReactor> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn ignite(&self) -> (bool, Option<String>) {
                let r = self.call("ignite", Vec::new());
                (dev::bool_at(&r, 0), dev::opt_str_at(&r, 1))
            }
            pub fn scram(&self) { self.call("scram", Vec::new()); }
            pub fn is_ignited(&self) -> bool {
                let r = self.call("isIgnited", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn temperature(&self) -> f64 {
                let r = self.call("getTemperature", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn density(&self) -> f64 {
                let r = self.call("getDensity", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn field_strength(&self) -> f64 {
                let r = self.call("getFieldStrength", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn field_target(&self) -> f64 {
                let r = self.call("getFieldTarget", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn set_field_strength(&self, value: f64) { self.call("setFieldStrength", vec![Value::from(value)]); }
            pub fn required_field(&self) -> f64 {
                let r = self.call("getRequiredField", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn stability(&self) -> f64 {
                let r = self.call("getStability", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn heating(&self) -> f64 {
                let r = self.call("getHeating", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn set_heating(&self, value: f64) { self.call("setHeating", vec![Value::from(value)]); }
            pub fn injection_rate(&self) -> f64 {
                let r = self.call("getInjectionRate", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn set_injection_rate(&self, value: f64) { self.call("setInjectionRate", vec![Value::from(value)]); }
            pub fn reaction_rate(&self) -> f64 {
                let r = self.call("getReactionRate", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn power_output(&self) -> f64 {
                let r = self.call("getPowerOutput", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn net_output(&self) -> f64 {
                let r = self.call("getNetOutput", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn energy(&self) -> i64 {
                let r = self.call("getEnergy", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn energy_capacity(&self) -> i64 {
                let r = self.call("getEnergyCapacity", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn fuel(&self) -> i64 {
                let r = self.call("getFuel", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn coils(&self) -> i32 {
                let r = self.call("getCoils", Vec::new());
                dev::num_at(&r, 0) as i32
            }
        }
    }

    pub mod quantum_processor {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;
        use super::dev::{Amplitude, CircuitResult, number_list, amplitude_list, circuit_run};

        #[derive(Debug, Clone, PartialEq)]
        pub struct QuantumProcessor { name: String }

        const KINDS: [&str; 1] = ["quantum_processor"];

        pub fn wrap(name: &str) -> Option<QuantumProcessor> {
            if dev::has_any_type(name, &KINDS) { Option::Some(QuantumProcessor { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<QuantumProcessor> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<QuantumProcessor> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl QuantumProcessor {
            pub fn find() -> Option<QuantumProcessor> { find() }
            pub fn find_all() -> Vec<QuantumProcessor> { find_all() }
            pub fn wrap(name: &str) -> Option<QuantumProcessor> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn reset(&self, qubits: i32) { self.call("reset", vec![Value::from(qubits)]); }
            pub fn qubits(&self) -> i32 {
                let r = self.call("getQubits", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn h(&self, qubit: i32) { self.call("h", vec![Value::from(qubit)]); }
            pub fn x(&self, qubit: i32) { self.call("x", vec![Value::from(qubit)]); }
            pub fn y(&self, qubit: i32) { self.call("y", vec![Value::from(qubit)]); }
            pub fn z(&self, qubit: i32) { self.call("z", vec![Value::from(qubit)]); }
            pub fn s(&self, qubit: i32) { self.call("s", vec![Value::from(qubit)]); }
            pub fn t(&self, qubit: i32) { self.call("t", vec![Value::from(qubit)]); }
            pub fn rx(&self, qubit: i32, angle: f64) { self.call("rx", vec![Value::from(qubit), Value::from(angle)]); }
            pub fn ry(&self, qubit: i32, angle: f64) { self.call("ry", vec![Value::from(qubit), Value::from(angle)]); }
            pub fn rz(&self, qubit: i32, angle: f64) { self.call("rz", vec![Value::from(qubit), Value::from(angle)]); }
            pub fn cnot(&self, control: i32, target: i32) { self.call("cnot", vec![Value::from(control), Value::from(target)]); }
            pub fn cz(&self, a: i32, b: i32) { self.call("cz", vec![Value::from(a), Value::from(b)]); }
            pub fn swap(&self, a: i32, b: i32) { self.call("swap", vec![Value::from(a), Value::from(b)]); }
            pub fn toffoli(&self, a: i32, b: i32, target: i32) { self.call("toffoli", vec![Value::from(a), Value::from(b), Value::from(target)]); }
            pub fn measure(&self, qubit: i32) -> i32 {
                let r = self.call("measure", vec![Value::from(qubit)]);
                dev::num_at(&r, 0) as i32
            }
            pub fn measure_all(&self) -> String {
                let r = self.call("measureAll", Vec::new());
                dev::str_at(&r, 0)
            }
            pub fn probability(&self, qubit: i32) -> f64 {
                let r = self.call("getProbability", vec![Value::from(qubit)]);
                dev::num_at(&r, 0)
            }
            pub fn random(&self, bits: i32) -> i64 {
                let r = self.call("random", vec![Value::from(bits)]);
                dev::num_at(&r, 0) as i64
            }
            pub fn energy(&self) -> i64 {
                let r = self.call("getEnergy", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn energy_capacity(&self) -> i64 {
                let r = self.call("getEnergyCapacity", Vec::new());
                dev::num_at(&r, 0) as i64
            }

            pub fn probabilities(&self) -> Vec<f64> { number_list(self.name.as_str(), "getProbabilities") }
            pub fn amplitudes(&self) -> Vec<Amplitude> { amplitude_list(self.name.as_str(), "getAmplitudes") }
            pub fn run(&self, circuit: &str) -> CircuitResult { circuit_run(self.name.as_str(), circuit) }
        }
    }

    pub mod quantum_link {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;
        use super::dev::{LinkPartner, SlotItem, link_partner, slot_list};

        #[derive(Debug, Clone, PartialEq)]
        pub struct QuantumLink { name: String }

        const KINDS: [&str; 1] = ["quantum_link"];

        pub fn wrap(name: &str) -> Option<QuantumLink> {
            if dev::has_any_type(name, &KINDS) { Option::Some(QuantumLink { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<QuantumLink> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<QuantumLink> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl QuantumLink {
            pub fn find() -> Option<QuantumLink> { find() }
            pub fn find_all() -> Vec<QuantumLink> { find_all() }
            pub fn wrap(name: &str) -> Option<QuantumLink> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn is_linked(&self) -> bool {
                let r = self.call("isLinked", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn send(&self, message: Value) -> bool {
                let r = self.call("send", vec![message]);
                dev::bool_at(&r, 0)
            }
            pub fn transfer_items(&self, limit: Option<i32>) -> (i32, Option<String>) {
                let r = self.call("transferItems", vec![dev::opt(limit)]);
                (dev::num_at(&r, 0) as i32, dev::opt_str_at(&r, 1))
            }
            pub fn transfer_energy(&self, amount: i64) -> i64 {
                let r = self.call("transferEnergy", vec![Value::from(amount)]);
                dev::num_at(&r, 0) as i64
            }
            pub fn energy(&self) -> i64 {
                let r = self.call("getEnergy", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn energy_capacity(&self) -> i64 {
                let r = self.call("getEnergyCapacity", Vec::new());
                dev::num_at(&r, 0) as i64
            }

            pub fn partner(&self) -> Option<LinkPartner> { link_partner(self.name.as_str(), "getPartner") }
            pub fn items(&self) -> Vec<SlotItem> { slot_list(self.name.as_str(), "getItems") }
        }
    }

    pub mod particle_collider {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;
        use super::dev::{CollisionResult, collision_of};

        #[derive(Debug, Clone, PartialEq)]
        pub struct ParticleCollider { name: String }

        const KINDS: [&str; 1] = ["particle_collider"];

        pub fn wrap(name: &str) -> Option<ParticleCollider> {
            if dev::has_any_type(name, &KINDS) { Option::Some(ParticleCollider { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<ParticleCollider> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<ParticleCollider> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl ParticleCollider {
            pub fn find() -> Option<ParticleCollider> { find() }
            pub fn find_all() -> Vec<ParticleCollider> { find_all() }
            pub fn wrap(name: &str) -> Option<ParticleCollider> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn is_ring_complete(&self) -> (bool, Option<String>) {
                let r = self.call("isRingComplete", Vec::new());
                (dev::bool_at(&r, 0), dev::opt_str_at(&r, 1))
            }
            pub fn ring_length(&self) -> i32 {
                let r = self.call("getRingLength", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn max_energy(&self) -> f64 {
                let r = self.call("getMaxEnergy", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn beam_energy(&self) -> f64 {
                let r = self.call("getBeamEnergy", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn set_beam_energy(&self, tev: f64) { self.call("setBeamEnergy", vec![Value::from(tev)]); }
            pub fn collision_cost(&self) -> i64 {
                let r = self.call("getCollisionCost", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn is_busy(&self) -> bool {
                let r = self.call("isBusy", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn collide(&self) -> (bool, Option<String>) {
                let r = self.call("collide", Vec::new());
                (dev::bool_at(&r, 0), dev::opt_str_at(&r, 1))
            }
            pub fn energy(&self) -> i64 {
                let r = self.call("getEnergy", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn energy_capacity(&self) -> i64 {
                let r = self.call("getEnergyCapacity", Vec::new());
                dev::num_at(&r, 0) as i64
            }

            pub fn last_collision(&self) -> Option<CollisionResult> { collision_of(self.name.as_str()) }
        }
    }

    pub mod field_generator {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;
        use super::dev::{FieldTargets, FieldEntity, field_targets, field_entities};

        #[derive(Debug, Clone, PartialEq)]
        pub struct FieldGenerator { name: String }

        const KINDS: [&str; 1] = ["field_generator"];

        pub fn wrap(name: &str) -> Option<FieldGenerator> {
            if dev::has_any_type(name, &KINDS) { Option::Some(FieldGenerator { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<FieldGenerator> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<FieldGenerator> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl FieldGenerator {
            pub fn find() -> Option<FieldGenerator> { find() }
            pub fn find_all() -> Vec<FieldGenerator> { find_all() }
            pub fn wrap(name: &str) -> Option<FieldGenerator> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn set_mode(&self, mode: &str) { self.call("setMode", vec![Value::from(mode)]); }
            pub fn mode(&self) -> String {
                let r = self.call("getMode", Vec::new());
                dev::str_at(&r, 0)
            }
            pub fn set_radius(&self, blocks: i32) { self.call("setRadius", vec![Value::from(blocks)]); }
            pub fn radius(&self) -> i32 {
                let r = self.call("getRadius", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn set_strength(&self, value: f64) { self.call("setStrength", vec![Value::from(value)]); }
            pub fn strength(&self) -> f64 {
                let r = self.call("getStrength", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn set_targets(&self, items: bool, mobs: bool, players: bool) { self.call("setTargets", vec![Value::from(items), Value::from(mobs), Value::from(players)]); }
            pub fn is_active(&self) -> bool {
                let r = self.call("isActive", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn cost(&self) -> i64 {
                let r = self.call("getCost", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn energy(&self) -> i64 {
                let r = self.call("getEnergy", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn energy_capacity(&self) -> i64 {
                let r = self.call("getEnergyCapacity", Vec::new());
                dev::num_at(&r, 0) as i64
            }

            pub fn targets(&self) -> FieldTargets { field_targets(self.name.as_str(), "getTargets") }
            pub fn entities(&self) -> Vec<FieldEntity> { field_entities(self.name.as_str()) }
        }
    }

    pub mod ar_controller {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct ArController { name: String }

        const KINDS: [&str; 1] = ["ar_controller"];

        pub fn wrap(name: &str) -> Option<ArController> {
            if dev::has_any_type(name, &KINDS) { Option::Some(ArController { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<ArController> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<ArController> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl ArController {
            pub fn find() -> Option<ArController> { find() }
            pub fn find_all() -> Vec<ArController> { find_all() }
            pub fn wrap(name: &str) -> Option<ArController> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn clear(&self) { self.call("clear", Vec::new()); }
            pub fn add_text(&self, x: f64, y: f64, text: &str, colour: Option<u32>, scale: Option<f64>) -> i32 {
                let r = self.call("addText", vec![Value::from(x), Value::from(y), Value::from(text), dev::opt(colour), dev::opt(scale)]);
                dev::num_at(&r, 0) as i32
            }
            pub fn add_rect(&self, x: f64, y: f64, width: f64, height: f64, colour: Option<u32>, alpha: Option<f64>) -> i32 {
                let r = self.call("addRect", vec![Value::from(x), Value::from(y), Value::from(width), Value::from(height), dev::opt(colour), dev::opt(alpha)]);
                dev::num_at(&r, 0) as i32
            }
            pub fn add_line(&self, x1: f64, y1: f64, x2: f64, y2: f64, colour: Option<u32>) -> i32 {
                let r = self.call("addLine", vec![Value::from(x1), Value::from(y1), Value::from(x2), Value::from(y2), dev::opt(colour)]);
                dev::num_at(&r, 0) as i32
            }
            pub fn add_bar(&self, x: f64, y: f64, width: f64, height: f64, value: f64, colour: Option<u32>, background: Option<u32>) -> i32 {
                let r = self.call("addBar", vec![Value::from(x), Value::from(y), Value::from(width), Value::from(height), Value::from(value), dev::opt(colour), dev::opt(background)]);
                dev::num_at(&r, 0) as i32
            }
            pub fn set_text(&self, id: i32, text: &str) { self.call("setText", vec![Value::from(id), Value::from(text)]); }
            pub fn set_value(&self, id: i32, value: f64) { self.call("setValue", vec![Value::from(id), Value::from(value)]); }
            pub fn set_colour(&self, id: i32, colour: u32) { self.call("setColour", vec![Value::from(id), Value::from(colour)]); }
            pub fn set_color(&self, id: i32, color: u32) { self.call("setColour", vec![Value::from(id), Value::from(color)]); }
            pub fn move_to(&self, id: i32, x: f64, y: f64) { self.call("move", vec![Value::from(id), Value::from(x), Value::from(y)]); }
            pub fn remove(&self, id: i32) -> bool {
                let r = self.call("remove", vec![Value::from(id)]);
                dev::bool_at(&r, 0)
            }
            pub fn set_visible(&self, on: bool) { self.call("setVisible", vec![Value::from(on)]); }
            pub fn is_visible(&self) -> bool {
                let r = self.call("isVisible", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn players(&self) -> Vec<String> {
                let r = self.call("getPlayers", Vec::new());
                dev::strings_at(&r, 0)
            }
            pub fn size(&self) -> (i32, i32) {
                let r = self.call("getSize", Vec::new());
                (dev::num_at(&r, 0) as i32, dev::num_at(&r, 1) as i32)
            }
            pub fn element_count(&self) -> i32 {
                let r = self.call("getElementCount", Vec::new());
                dev::num_at(&r, 0) as i32
            }
        }
    }

    pub mod boiler {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;
        use super::dev::{Item, item_of};

        #[derive(Debug, Clone, PartialEq)]
        pub struct Boiler { name: String }

        const KINDS: [&str; 1] = ["boiler"];

        pub fn wrap(name: &str) -> Option<Boiler> {
            if dev::has_any_type(name, &KINDS) { Option::Some(Boiler { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<Boiler> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<Boiler> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl Boiler {
            pub fn find() -> Option<Boiler> { find() }
            pub fn find_all() -> Vec<Boiler> { find_all() }
            pub fn wrap(name: &str) -> Option<Boiler> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn temperature(&self) -> f64 {
                let r = self.call("getTemperature", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn steam_rate(&self) -> i32 {
                let r = self.call("getSteamRate", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn burn_rate(&self) -> f64 {
                let r = self.call("getBurnRate", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn set_burn_rate(&self, rate: f64) { self.call("setBurnRate", vec![Value::from(rate)]); }
            pub fn water_sources(&self) -> i32 {
                let r = self.call("getWaterSources", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn lava_sources(&self) -> i32 {
                let r = self.call("getLavaSources", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn burn_time(&self) -> i32 {
                let r = self.call("getBurnTime", Vec::new());
                dev::num_at(&r, 0) as i32
            }

            pub fn fuel(&self) -> Option<Item> { item_of(self.name.as_str(), "getFuel") }
        }
    }

    pub mod steam_turbine {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct SteamTurbine { name: String }

        const KINDS: [&str; 1] = ["steam_turbine"];

        pub fn wrap(name: &str) -> Option<SteamTurbine> {
            if dev::has_any_type(name, &KINDS) { Option::Some(SteamTurbine { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<SteamTurbine> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<SteamTurbine> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl SteamTurbine {
            pub fn find() -> Option<SteamTurbine> { find() }
            pub fn find_all() -> Vec<SteamTurbine> { find_all() }
            pub fn wrap(name: &str) -> Option<SteamTurbine> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn rotor_speed(&self) -> f64 {
                let r = self.call("getRotorSpeed", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn steam_rate(&self) -> i32 {
                let r = self.call("getSteamRate", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn valve(&self) -> f64 {
                let r = self.call("getValve", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn set_valve(&self, value: f64) { self.call("setValve", vec![Value::from(value)]); }
            pub fn load(&self) -> f64 {
                let r = self.call("getLoad", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn set_load(&self, value: f64) { self.call("setLoad", vec![Value::from(value)]); }
            pub fn efficiency(&self) -> f64 {
                let r = self.call("getEfficiency", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn output(&self) -> i64 {
                let r = self.call("getOutput", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn is_tripped(&self) -> bool {
                let r = self.call("isTripped", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn reset(&self) -> bool {
                let r = self.call("reset", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn energy(&self) -> i64 {
                let r = self.call("getEnergy", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn energy_capacity(&self) -> i64 {
                let r = self.call("getEnergyCapacity", Vec::new());
                dev::num_at(&r, 0) as i64
            }
        }
    }

    pub mod wind_turbine {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct WindTurbine { name: String }

        const KINDS: [&str; 1] = ["wind_turbine"];

        pub fn wrap(name: &str) -> Option<WindTurbine> {
            if dev::has_any_type(name, &KINDS) { Option::Some(WindTurbine { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<WindTurbine> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<WindTurbine> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl WindTurbine {
            pub fn find() -> Option<WindTurbine> { find() }
            pub fn find_all() -> Vec<WindTurbine> { find_all() }
            pub fn wrap(name: &str) -> Option<WindTurbine> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn wind_speed(&self) -> f64 {
                let r = self.call("getWindSpeed", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn rotor_speed(&self) -> f64 {
                let r = self.call("getRotorSpeed", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn pitch(&self) -> f64 {
                let r = self.call("getPitch", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn set_pitch(&self, degrees: f64) { self.call("setPitch", vec![Value::from(degrees)]); }
            pub fn brake(&self) -> bool {
                let r = self.call("getBrake", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn set_brake(&self, on: bool) { self.call("setBrake", vec![Value::from(on)]); }
            pub fn output(&self) -> i64 {
                let r = self.call("getOutput", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn damage(&self) -> f64 {
                let r = self.call("getDamage", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn is_broken(&self) -> bool {
                let r = self.call("isBroken", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn obstruction(&self) -> f64 {
                let r = self.call("getObstruction", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn blade_length(&self) -> f64 {
                let r = self.call("getBladeLength", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn rated_speed(&self) -> f64 {
                let r = self.call("getRatedSpeed", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn rated_power(&self) -> i64 {
                let r = self.call("getRatedPower", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn energy(&self) -> i64 {
                let r = self.call("getEnergy", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn energy_capacity(&self) -> i64 {
                let r = self.call("getEnergyCapacity", Vec::new());
                dev::num_at(&r, 0) as i64
            }
        }
    }

    pub mod hydro_turbine {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct HydroTurbine { name: String }

        const KINDS: [&str; 1] = ["hydro_turbine"];

        pub fn wrap(name: &str) -> Option<HydroTurbine> {
            if dev::has_any_type(name, &KINDS) { Option::Some(HydroTurbine { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<HydroTurbine> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<HydroTurbine> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl HydroTurbine {
            pub fn find() -> Option<HydroTurbine> { find() }
            pub fn find_all() -> Vec<HydroTurbine> { find_all() }
            pub fn wrap(name: &str) -> Option<HydroTurbine> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn flow(&self) -> i32 {
                let r = self.call("getFlow", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn gate(&self) -> f64 {
                let r = self.call("getGate", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn set_gate(&self, value: f64) { self.call("setGate", vec![Value::from(value)]); }
            pub fn output(&self) -> i64 {
                let r = self.call("getOutput", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn energy(&self) -> i64 {
                let r = self.call("getEnergy", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn energy_capacity(&self) -> i64 {
                let r = self.call("getEnergyCapacity", Vec::new());
                dev::num_at(&r, 0) as i64
            }
        }
    }

    pub mod fission_reactor {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;
        use super::dev::{FuelRod, fuel_rod_list};

        #[derive(Debug, Clone, PartialEq)]
        pub struct FissionReactor { name: String }

        const KINDS: [&str; 1] = ["fission_reactor"];

        pub fn wrap(name: &str) -> Option<FissionReactor> {
            if dev::has_any_type(name, &KINDS) { Option::Some(FissionReactor { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<FissionReactor> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<FissionReactor> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl FissionReactor {
            pub fn find() -> Option<FissionReactor> { find() }
            pub fn find_all() -> Vec<FissionReactor> { find_all() }
            pub fn wrap(name: &str) -> Option<FissionReactor> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn control_rods(&self) -> f64 {
                let r = self.call("getControlRods", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn set_control_rods(&self, value: f64) { self.call("setControlRods", vec![Value::from(value)]); }
            pub fn scram(&self) { self.call("scram", Vec::new()); }
            pub fn power(&self) -> f64 {
                let r = self.call("getPower", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn reactivity(&self) -> f64 {
                let r = self.call("getReactivity", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn temperature(&self) -> f64 {
                let r = self.call("getTemperature", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn max_temperature(&self) -> f64 {
                let r = self.call("getMaxTemperature", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn steam_rate(&self) -> i32 {
                let r = self.call("getSteamRate", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn xenon(&self) -> f64 {
                let r = self.call("getXenon", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn fuel_rods(&self) -> i32 {
                let r = self.call("getFuelRods", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn coolant(&self) -> i32 {
                let r = self.call("getCoolant", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn moderators(&self) -> i32 {
                let r = self.call("getModerators", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn shielding(&self) -> f64 {
                let r = self.call("getShielding", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn radiation(&self) -> f64 {
                let r = self.call("getRadiation", Vec::new());
                dev::num_at(&r, 0)
            }

            pub fn fuel(&self) -> Vec<FuelRod> { fuel_rod_list(self.name.as_str(), "getFuel") }
        }
    }

    pub mod rtg {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct Rtg { name: String }

        const KINDS: [&str; 1] = ["rtg"];

        pub fn wrap(name: &str) -> Option<Rtg> {
            if dev::has_any_type(name, &KINDS) { Option::Some(Rtg { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<Rtg> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<Rtg> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl Rtg {
            pub fn find() -> Option<Rtg> { find() }
            pub fn find_all() -> Vec<Rtg> { find_all() }
            pub fn wrap(name: &str) -> Option<Rtg> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn output(&self) -> i64 {
                let r = self.call("getOutput", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn fuel_rods(&self) -> i32 {
                let r = self.call("getFuelRods", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn fuel_left(&self) -> f64 {
                let r = self.call("getFuelLeft", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn energy(&self) -> i64 {
                let r = self.call("getEnergy", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn energy_capacity(&self) -> i64 {
                let r = self.call("getEnergyCapacity", Vec::new());
                dev::num_at(&r, 0) as i64
            }
        }
    }

    pub mod battery_bank {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct BatteryBank { name: String }

        const KINDS: [&str; 1] = ["battery_bank"];

        pub fn wrap(name: &str) -> Option<BatteryBank> {
            if dev::has_any_type(name, &KINDS) { Option::Some(BatteryBank { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<BatteryBank> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<BatteryBank> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl BatteryBank {
            pub fn find() -> Option<BatteryBank> { find() }
            pub fn find_all() -> Vec<BatteryBank> { find_all() }
            pub fn wrap(name: &str) -> Option<BatteryBank> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn energy(&self) -> i64 {
                let r = self.call("getEnergy", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn energy_capacity(&self) -> i64 {
                let r = self.call("getEnergyCapacity", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn fill(&self) -> f64 {
                let r = self.call("getFill", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn input_rate(&self) -> i64 {
                let r = self.call("getInputRate", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn output_rate(&self) -> i64 {
                let r = self.call("getOutputRate", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn mode(&self) -> String {
                let r = self.call("getMode", Vec::new());
                dev::str_at(&r, 0)
            }
            pub fn set_mode(&self, mode: &str) { self.call("setMode", vec![Value::from(mode)]); }
        }
    }

    pub mod grid_interface {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;
        use super::dev::{GridDevice, grid_devices};

        #[derive(Debug, Clone, PartialEq)]
        pub struct GridInterface { name: String }

        const KINDS: [&str; 1] = ["grid_interface"];

        pub fn wrap(name: &str) -> Option<GridInterface> {
            if dev::has_any_type(name, &KINDS) { Option::Some(GridInterface { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<GridInterface> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<GridInterface> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl GridInterface {
            pub fn find() -> Option<GridInterface> { find() }
            pub fn find_all() -> Vec<GridInterface> { find_all() }
            pub fn wrap(name: &str) -> Option<GridInterface> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn supply(&self) -> i64 {
                let r = self.call("getSupply", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn demand(&self) -> i64 {
                let r = self.call("getDemand", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn transfer(&self) -> i64 {
                let r = self.call("getTransfer", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn stored(&self) -> i64 {
                let r = self.call("getStored", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn storage_capacity(&self) -> i64 {
                let r = self.call("getStorageCapacity", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn limit(&self) -> i64 {
                let r = self.call("getLimit", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn is_powered(&self) -> bool {
                let r = self.call("isPowered", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn cable_count(&self) -> i32 {
                let r = self.call("getCableCount", Vec::new());
                dev::num_at(&r, 0) as i32
            }

            pub fn devices(&self) -> Vec<GridDevice> { grid_devices(self.name.as_str()) }
        }
    }

    pub mod lamp {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;

        #[derive(Debug, Clone, PartialEq)]
        pub struct Lamp { name: String }

        const KINDS: [&str; 1] = ["lamp"];

        pub fn wrap(name: &str) -> Option<Lamp> {
            if dev::has_any_type(name, &KINDS) { Option::Some(Lamp { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<Lamp> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<Lamp> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl Lamp {
            pub fn find() -> Option<Lamp> { find() }
            pub fn find_all() -> Vec<Lamp> { find_all() }
            pub fn wrap(name: &str) -> Option<Lamp> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn set_on(&self, on: bool) { self.call("setOn", vec![Value::from(on)]); }
            pub fn is_on(&self) -> bool {
                let r = self.call("isOn", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn set_brightness(&self, level: i32) { self.call("setBrightness", vec![Value::from(level)]); }
            pub fn brightness(&self) -> i32 {
                let r = self.call("getBrightness", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn set_colour(&self, rgb: u32) { self.call("setColour", vec![Value::from(rgb)]); }
            pub fn set_color(&self, rgb: u32) { self.call("setColour", vec![Value::from(rgb)]); }
            pub fn colour(&self) -> u32 {
                let r = self.call("getColour", Vec::new());
                dev::num_at(&r, 0) as u32
            }
            pub fn color(&self) -> u32 {
                let r = self.call("getColour", Vec::new());
                dev::num_at(&r, 0) as u32
            }
            pub fn is_powered(&self) -> bool {
                let r = self.call("isPowered", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn is_lit(&self) -> bool {
                let r = self.call("isLit", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn kind(&self) -> String {
                let r = self.call("getKind", Vec::new());
                dev::str_at(&r, 0)
            }
            pub fn power_use(&self) -> i32 {
                let r = self.call("getPowerUse", Vec::new());
                dev::num_at(&r, 0) as i32
            }
        }
    }

    pub mod machine {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;
        use super::dev::{Recipe, SlotItem, machine_recipe, slot_list};

        #[derive(Debug, Clone, PartialEq)]
        pub struct Machine { name: String }

        const KINDS: [&str; 4] = ["machine", "electric_furnace", "crusher", "arc_furnace"];

        pub fn wrap(name: &str) -> Option<Machine> {
            if dev::has_any_type(name, &KINDS) { Option::Some(Machine { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<Machine> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<Machine> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl Machine {
            pub fn find() -> Option<Machine> { find() }
            pub fn find_all() -> Vec<Machine> { find_all() }
            pub fn wrap(name: &str) -> Option<Machine> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn start(&self, count: Option<i32>) -> (bool, Option<String>) {
                let r = self.call("start", vec![dev::opt(count)]);
                (dev::bool_at(&r, 0), dev::opt_str_at(&r, 1))
            }
            pub fn stop(&self) { self.call("stop", Vec::new()); }
            pub fn is_running(&self) -> bool {
                let r = self.call("isRunning", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn remaining(&self) -> Option<i32> {
                let r = self.call("getRemaining", Vec::new());
                dev::opt_int_at(&r, 0)
            }
            pub fn progress(&self) -> f64 {
                let r = self.call("getProgress", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn made(&self) -> i32 {
                let r = self.call("getMade", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn energy_use(&self) -> i32 {
                let r = self.call("getEnergyUse", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn energy(&self) -> i64 {
                let r = self.call("getEnergy", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn energy_capacity(&self) -> i64 {
                let r = self.call("getEnergyCapacity", Vec::new());
                dev::num_at(&r, 0) as i64
            }

            pub fn recipe(&self) -> Option<Recipe> { machine_recipe(self.name.as_str()) }
            pub fn items(&self) -> Vec<SlotItem> { slot_list(self.name.as_str(), "getItems") }
        }
    }

    pub mod centrifuge {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::peripheral;
        use super::dev;
        use super::dev::{Recipe, SlotItem, machine_recipe, slot_list};

        #[derive(Debug, Clone, PartialEq)]
        pub struct Centrifuge { name: String }

        const KINDS: [&str; 1] = ["centrifuge"];

        pub fn wrap(name: &str) -> Option<Centrifuge> {
            if dev::has_any_type(name, &KINDS) { Option::Some(Centrifuge { name: String::from(name) }) } else { Option::None }
        }

        pub fn find_all() -> Vec<Centrifuge> {
            let mut out = Vec::new();
            for name in peripheral::names() {
                if let Option::Some(d) = wrap(name.as_str()) {
                    out.push(d);
                }
            }
            out
        }

        pub fn find() -> Option<Centrifuge> {
            let mut all = find_all();
            if all.is_empty() { Option::None } else { Option::Some(all.remove(0)) }
        }

        impl Centrifuge {
            pub fn find() -> Option<Centrifuge> { find() }
            pub fn find_all() -> Vec<Centrifuge> { find_all() }
            pub fn wrap(name: &str) -> Option<Centrifuge> { wrap(name) }

            pub fn name(&self) -> &str { self.name.as_str() }

            pub fn call(&self, method: &str, args: Vec<Value>) -> Vec<Value> {
                peripheral::call(self.name.as_str(), method, args)
            }

            pub fn start(&self, count: Option<i32>) -> (bool, Option<String>) {
                let r = self.call("start", vec![dev::opt(count)]);
                (dev::bool_at(&r, 0), dev::opt_str_at(&r, 1))
            }
            pub fn stop(&self) { self.call("stop", Vec::new()); }
            pub fn is_running(&self) -> bool {
                let r = self.call("isRunning", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn remaining(&self) -> Option<i32> {
                let r = self.call("getRemaining", Vec::new());
                dev::opt_int_at(&r, 0)
            }
            pub fn progress(&self) -> f64 {
                let r = self.call("getProgress", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn made(&self) -> i32 {
                let r = self.call("getMade", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn energy_use(&self) -> i32 {
                let r = self.call("getEnergyUse", Vec::new());
                dev::num_at(&r, 0) as i32
            }
            pub fn energy(&self) -> i64 {
                let r = self.call("getEnergy", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn energy_capacity(&self) -> i64 {
                let r = self.call("getEnergyCapacity", Vec::new());
                dev::num_at(&r, 0) as i64
            }
            pub fn set_speed(&self, rpm: f64) { self.call("setSpeed", vec![Value::from(rpm)]); }
            pub fn speed(&self) -> f64 {
                let r = self.call("getSpeed", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn target_speed(&self) -> f64 {
                let r = self.call("getTargetSpeed", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn vibration(&self) -> f64 {
                let r = self.call("getVibration", Vec::new());
                dev::num_at(&r, 0)
            }
            pub fn is_crashed(&self) -> bool {
                let r = self.call("isCrashed", Vec::new());
                dev::bool_at(&r, 0)
            }
            pub fn repair(&self) -> (bool, Option<String>) {
                let r = self.call("repair", Vec::new());
                (dev::bool_at(&r, 0), dev::opt_str_at(&r, 1))
            }

            pub fn recipe(&self) -> Option<Recipe> { machine_recipe(self.name.as_str()) }
            pub fn items(&self) -> Vec<SlotItem> { slot_list(self.name.as_str(), "getItems") }
        }
    }

    pub use dev::{Item, SlotItem, Fluid, RelayStats, BlockInfo};
    pub use dev::{SideOutput, Amplitude, CircuitResult, LinkPartner, FieldTargets, FieldEntity, Particle, CollisionResult};
    pub use dev::{FuelRod, GridDevice, Recipe};
    pub use monitor::Monitor;
    pub use holoprojector::Holoprojector;
    pub use printer::Printer;
    pub use speaker::Speaker;
    pub use disk_drive::DiskDrive;
    pub use modem::Modem;
    pub use redstone_relay::RedstoneRelay;
    pub use computer::Computer;
    pub use command_block::CommandBlock;
    pub use quantum_relay::QuantumRelay;
    pub use workbench::Workbench;
    pub use inventory::Inventory;
    pub use fluid_storage::FluidStorage;
    pub use energy_storage::EnergyStorage;
    pub use solar_panel::SolarPanel;
    pub use capacitor::Capacitor;
    pub use fusion_reactor::FusionReactor;
    pub use quantum_processor::QuantumProcessor;
    pub use quantum_link::QuantumLink;
    pub use particle_collider::ParticleCollider;
    pub use field_generator::FieldGenerator;
    pub use ar_controller::ArController;
    pub use boiler::Boiler;
    pub use steam_turbine::SteamTurbine;
    pub use wind_turbine::WindTurbine;
    pub use hydro_turbine::HydroTurbine;
    pub use fission_reactor::FissionReactor;
    pub use rtg::Rtg;
    pub use battery_bank::BatteryBank;
    pub use grid_interface::GridInterface;
    pub use lamp::Lamp;
    pub use machine::Machine;
    pub use centrifuge::Centrifuge;

    pub mod commands {
        use crate::string::String;
        use crate::vec::Vec;
        use super::Value;
        use super::dev;
        use super::dev::BlockInfo;

        pub fn exec(command: &str) -> (bool, Vec<String>) {
            let r = super::call("commands.exec", vec![Value::from(command)]);
            (dev::bool_at(&r, 0), dev::strings_at(&r, 1))
        }
        pub fn exec_async(command: &str) -> i32 {
            let r = super::call("commands.execAsync", vec![Value::from(command)]);
            dev::num_at(&r, 0) as i32
        }
        pub fn list() -> Vec<String> { dev::strings_at(&super::call("commands.list", Vec::new()), 0) }
        pub fn block_position() -> (i32, i32, i32) {
            let r = super::call("commands.getBlockPosition", Vec::new());
            (dev::num_at(&r, 0) as i32, dev::num_at(&r, 1) as i32, dev::num_at(&r, 2) as i32)
        }
        #[lua = "commands.getBlockInfo"]
        pub fn block_info(x: i32, y: i32, z: i32) -> BlockInfo;
        #[lua = "commands.getBlockInfos"]
        pub fn block_infos(x1: i32, y1: i32, z1: i32, x2: i32, y2: i32, z2: i32) -> Vec<BlockInfo>;
    }

    pub mod pocket {
        use crate::string::String;
        use crate::option::Option;

        #[lua = "pocket.equipBack"]
        pub fn equip_back() -> (bool, Option<String>);
        #[lua = "pocket.unequipBack"]
        pub fn unequip_back() -> (bool, Option<String>);
    }

    pub mod clipboard {
        #[lua = "clipboard.set"]
        pub fn set(text: &str) -> bool;
    }

    pub mod disk {
        use crate::string::String;
        use crate::vec::Vec;
        use crate::option::Option;
        use super::Value;
        use super::dev;

        pub fn is_present(drive: &str) -> bool { dev::bool_at(&super::call("disk.isPresent", vec![Value::from(drive)]), 0) }
        pub fn label(drive: &str) -> Option<String> { dev::opt_str_at(&super::call("disk.getLabel", vec![Value::from(drive)]), 0) }
        pub fn set_label(drive: &str, label: Option<&str>) { super::call("disk.setLabel", vec![Value::from(drive), dev::opt(label)]); }
        pub fn has_data(drive: &str) -> bool { dev::bool_at(&super::call("disk.hasData", vec![Value::from(drive)]), 0) }
        pub fn mount_path(drive: &str) -> Option<String> { dev::opt_str_at(&super::call("disk.getMountPath", vec![Value::from(drive)]), 0) }
        pub fn has_audio(drive: &str) -> bool { dev::bool_at(&super::call("disk.hasAudio", vec![Value::from(drive)]), 0) }
        pub fn audio_title(drive: &str) -> Option<String> { dev::opt_str_at(&super::call("disk.getAudioTitle", vec![Value::from(drive)]), 0) }
        pub fn play_audio(drive: &str) { super::call("disk.playAudio", vec![Value::from(drive)]); }
        pub fn stop_audio(drive: &str) { super::call("disk.stopAudio", vec![Value::from(drive)]); }
        pub fn eject(drive: &str) { super::call("disk.eject", vec![Value::from(drive)]); }
        pub fn id(drive: &str) -> Option<i32> { dev::opt_int_at(&super::call("disk.getID", vec![Value::from(drive)]), 0) }
    }

    #[derive(Debug, Clone, PartialEq)]
    pub enum Event {
        Char { ch: char },
        Key { key: u32, held: bool },
        KeyUp { key: u32 },
        Paste { text: String },
        MouseClick { button: i32, x: i32, y: i32 },
        MouseUp { button: i32, x: i32, y: i32 },
        MouseDrag { button: i32, x: i32, y: i32 },
        MouseScroll { direction: i32, x: i32, y: i32 },
        MonitorTouch { side: String, x: i32, y: i32 },
        MonitorResize { side: String },
        TermResize,
        Peripheral { side: String },
        PeripheralDetach { side: String },
        Disk { side: String },
        DiskEject { side: String },
        SpeakerAudioEmpty { side: String },
        Timer { id: i32 },
        Alarm { id: i32 },
        Redstone,
        TurtleInventory,
        RednetMessage { sender: i32, message: Value, protocol: Option<String> },
        ModemMessage { side: String, channel: i32, reply_channel: i32, message: Value, distance: Option<f64> },
        TaskComplete { id: i32, success: bool, values: Vec<Value> },
        FusionIgnited { side: String },
        FusionQuench { side: String, reason: String },
        FusionLowFuel { side: String, fuel: i64 },
        QuantumMessage { side: String, message: Value },
        Collision { side: String },
        FieldFailed { side: String, reason: String },
        ArViewer { side: String, player: String, wearing: bool },
        TurbineTrip { side: String, reason: String },
        TurbineDamaged { side: String, damage: f64 },
        ReactorAlarm { side: String, reason: String },
        ReactorScram { side: String, reason: String },
        MachineDone { side: String, made: i32, reason: String },
        CentrifugeCrash { side: String },
        Terminate,
        Other { name: String, values: Vec<Value> },
    }

    impl Event {
        pub fn from_raw(name: &str, values: Vec<Value>) -> Event {
            let v = &values;
            match name {
                "char" => Event::Char { ch: dev::str_at(v, 0).chars().next().unwrap_or(' ') },
                "key" => Event::Key { key: dev::num_at(v, 0) as u32, held: dev::bool_at(v, 1) },
                "key_up" => Event::KeyUp { key: dev::num_at(v, 0) as u32 },
                "paste" => Event::Paste { text: dev::str_at(v, 0) },
                "mouse_click" => Event::MouseClick { button: dev::num_at(v, 0) as i32, x: dev::num_at(v, 1) as i32, y: dev::num_at(v, 2) as i32 },
                "mouse_up" => Event::MouseUp { button: dev::num_at(v, 0) as i32, x: dev::num_at(v, 1) as i32, y: dev::num_at(v, 2) as i32 },
                "mouse_drag" => Event::MouseDrag { button: dev::num_at(v, 0) as i32, x: dev::num_at(v, 1) as i32, y: dev::num_at(v, 2) as i32 },
                "mouse_scroll" => Event::MouseScroll { direction: dev::num_at(v, 0) as i32, x: dev::num_at(v, 1) as i32, y: dev::num_at(v, 2) as i32 },
                "monitor_touch" => Event::MonitorTouch { side: dev::str_at(v, 0), x: dev::num_at(v, 1) as i32, y: dev::num_at(v, 2) as i32 },
                "monitor_resize" => Event::MonitorResize { side: dev::str_at(v, 0) },
                "term_resize" => Event::TermResize,
                "peripheral" => Event::Peripheral { side: dev::str_at(v, 0) },
                "peripheral_detach" => Event::PeripheralDetach { side: dev::str_at(v, 0) },
                "disk" => Event::Disk { side: dev::str_at(v, 0) },
                "disk_eject" => Event::DiskEject { side: dev::str_at(v, 0) },
                "speaker_audio_empty" => Event::SpeakerAudioEmpty { side: dev::str_at(v, 0) },
                "timer" => Event::Timer { id: dev::num_at(v, 0) as i32 },
                "alarm" => Event::Alarm { id: dev::num_at(v, 0) as i32 },
                "redstone" => Event::Redstone,
                "turtle_inventory" => Event::TurtleInventory,
                "rednet_message" => Event::RednetMessage {
                    sender: dev::num_at(v, 0) as i32,
                    message: if v.len() > 1 { v[1].clone() } else { Value::Nil },
                    protocol: dev::opt_str_at(v, 2),
                },
                "modem_message" => Event::ModemMessage {
                    side: dev::str_at(v, 0),
                    channel: dev::num_at(v, 1) as i32,
                    reply_channel: dev::num_at(v, 2) as i32,
                    message: if v.len() > 3 { v[3].clone() } else { Value::Nil },
                    distance: if v.len() > 4 { v[4].as_number() } else { Option::None },
                },
                "task_complete" => {
                    let mut rest = Vec::new();
                    let mut i = 2;
                    while i < v.len() { rest.push(v[i].clone()); i += 1; }
                    Event::TaskComplete { id: dev::num_at(v, 0) as i32, success: dev::bool_at(v, 1), values: rest }
                }
                "fusion_ignited" => Event::FusionIgnited { side: dev::str_at(v, 0) },
                "fusion_quench" => Event::FusionQuench { side: dev::str_at(v, 0), reason: dev::str_at(v, 1) },
                "fusion_low_fuel" => Event::FusionLowFuel { side: dev::str_at(v, 0), fuel: dev::num_at(v, 1) as i64 },
                "quantum_message" => Event::QuantumMessage {
                    side: dev::str_at(v, 0),
                    message: if v.len() > 1 { v[1].clone() } else { Value::Nil },
                },
                "collision" => Event::Collision { side: dev::str_at(v, 0) },
                "field_failed" => Event::FieldFailed { side: dev::str_at(v, 0), reason: dev::str_at(v, 1) },
                "ar_viewer" => Event::ArViewer { side: dev::str_at(v, 0), player: dev::str_at(v, 1), wearing: dev::bool_at(v, 2) },
                "turbine_trip" => Event::TurbineTrip { side: dev::str_at(v, 0), reason: dev::str_at(v, 1) },
                "turbine_damaged" => Event::TurbineDamaged { side: dev::str_at(v, 0), damage: dev::num_at(v, 1) },
                "reactor_alarm" => Event::ReactorAlarm { side: dev::str_at(v, 0), reason: dev::str_at(v, 1) },
                "reactor_scram" => Event::ReactorScram { side: dev::str_at(v, 0), reason: dev::str_at(v, 1) },
                "machine_done" => Event::MachineDone { side: dev::str_at(v, 0), made: dev::num_at(v, 1) as i32, reason: dev::str_at(v, 2) },
                "centrifuge_crash" => Event::CentrifugeCrash { side: dev::str_at(v, 0) },
                "terminate" => Event::Terminate,
                _ => Event::Other { name: String::from(name), values: values.clone() },
            }
        }

        pub fn name(&self) -> String {
            let n = match self {
                Event::Char { .. } => "char",
                Event::Key { .. } => "key",
                Event::KeyUp { .. } => "key_up",
                Event::Paste { .. } => "paste",
                Event::MouseClick { .. } => "mouse_click",
                Event::MouseUp { .. } => "mouse_up",
                Event::MouseDrag { .. } => "mouse_drag",
                Event::MouseScroll { .. } => "mouse_scroll",
                Event::MonitorTouch { .. } => "monitor_touch",
                Event::MonitorResize { .. } => "monitor_resize",
                Event::TermResize => "term_resize",
                Event::Peripheral { .. } => "peripheral",
                Event::PeripheralDetach { .. } => "peripheral_detach",
                Event::Disk { .. } => "disk",
                Event::DiskEject { .. } => "disk_eject",
                Event::SpeakerAudioEmpty { .. } => "speaker_audio_empty",
                Event::Timer { .. } => "timer",
                Event::Alarm { .. } => "alarm",
                Event::Redstone => "redstone",
                Event::TurtleInventory => "turtle_inventory",
                Event::RednetMessage { .. } => "rednet_message",
                Event::ModemMessage { .. } => "modem_message",
                Event::TaskComplete { .. } => "task_complete",
                Event::FusionIgnited { .. } => "fusion_ignited",
                Event::FusionQuench { .. } => "fusion_quench",
                Event::FusionLowFuel { .. } => "fusion_low_fuel",
                Event::QuantumMessage { .. } => "quantum_message",
                Event::Collision { .. } => "collision",
                Event::FieldFailed { .. } => "field_failed",
                Event::ArViewer { .. } => "ar_viewer",
                Event::TurbineTrip { .. } => "turbine_trip",
                Event::TurbineDamaged { .. } => "turbine_damaged",
                Event::ReactorAlarm { .. } => "reactor_alarm",
                Event::ReactorScram { .. } => "reactor_scram",
                Event::MachineDone { .. } => "machine_done",
                Event::CentrifugeCrash { .. } => "centrifuge_crash",
                Event::Terminate => "terminate",
                Event::Other { name, .. } => return name.clone(),
            };
            String::from(n)
        }
    }

    pub fn pull_event() -> Event {
        let (name, values) = os::pull_event();
        Event::from_raw(name.as_str(), values)
    }

    pub fn pull_event_named(name: &str) -> Event {
        let (got, values) = os::pull_event_named(name);
        Event::from_raw(got.as_str(), values)
    }

    pub fn pull_event_raw() -> Event {
        let mut all = call("os.pullEventRaw", Vec::new());
        if all.is_empty() {
            return Event::Other { name: String::new(), values: all };
        }
        let name = dev::str_at(&all, 0);
        all.remove(0);
        Event::from_raw(name.as_str(), all)
    }
}
