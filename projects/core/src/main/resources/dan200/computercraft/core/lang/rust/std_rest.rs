// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

pub mod borrow_impls {
    impl<T: ?Sized> crate::borrow::Borrow<T> for T {
        #[intrinsic = "identity"]
        fn borrow(&self) -> &T;
    }
    impl<'a, T: ?Sized> crate::borrow::Borrow<T> for &'a T {
        #[intrinsic = "identity"]
        fn borrow(&self) -> &T;
    }
    impl<'a, T: ?Sized> crate::borrow::Borrow<T> for &'a mut T {
        #[intrinsic = "identity"]
        fn borrow(&self) -> &T;
    }
    impl<'a, T: ?Sized, U: ?Sized> crate::convert::AsRef<U> for &'a T where T: crate::convert::AsRef<U> {
        fn as_ref(&self) -> &U { (**self).as_ref() }
    }
    impl<'a, T: ?Sized + Clone> crate::borrow::ToOwned for &'a T {
        type Owned = T;
        fn to_owned(&self) -> T { (**self).clone() }
    }
    impl<'a, T: ?Sized> Clone for &'a T {
        #[intrinsic = "copy"]
        fn clone(&self) -> &'a T;
    }
    impl<'a, T: ?Sized> Copy for &'a T {}
    impl<'a, 'b, A: ?Sized + PartialEq<B>, B: ?Sized> PartialEq<&'b B> for &'a A {
        fn eq(&self, other: &&'b B) -> bool { PartialEq::eq(*self, *other) }
    }
    impl<'a, 'b, A: ?Sized + PartialEq<B>, B: ?Sized> PartialEq<&'b mut B> for &'a mut A {
        fn eq(&self, other: &&'b mut B) -> bool { PartialEq::eq(*self, *other) }
    }
    impl<'a, A: ?Sized + Eq> Eq for &'a A {}
    impl<'a, 'b, A: ?Sized + PartialOrd<B>, B: ?Sized> PartialOrd<&'b B> for &'a A {
        fn partial_cmp(&self, other: &&'b B) -> Option<crate::cmp::Ordering> { PartialOrd::partial_cmp(*self, *other) }
    }
    impl<'a, A: ?Sized + Ord> Ord for &'a A {
        fn cmp(&self, other: &&'a A) -> crate::cmp::Ordering { Ord::cmp(*self, *other) }
    }
    impl<'a, T: ?Sized + crate::hash::Hash> crate::hash::Hash for &'a T {}
    impl<'a, T: ?Sized + crate::fmt::Display> crate::fmt::Display for &'a T {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { crate::fmt::Display::fmt(*self, f) }
    }
    impl<'a, T: ?Sized + crate::fmt::Display> crate::fmt::Display for &'a mut T {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { crate::fmt::Display::fmt(&**self, f) }
    }
    impl<'a, T: ?Sized + crate::fmt::Debug> crate::fmt::Debug for &'a T {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { crate::fmt::Debug::fmt(*self, f) }
    }
    impl<'a, T: ?Sized + crate::fmt::Debug> crate::fmt::Debug for &'a mut T {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { crate::fmt::Debug::fmt(&**self, f) }
    }
    impl<'a, I: Iterator + ?Sized> Iterator for &'a mut I {
        type Item = I::Item;
        fn next(&mut self) -> Option<I::Item> { (**self).next() }
    }
    impl<'a, I: DoubleEndedIterator + ?Sized> DoubleEndedIterator for &'a mut I {
        fn next_back(&mut self) -> Option<I::Item> { (**self).next_back() }
    }

    impl crate::fmt::Debug for () {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { f.pad("()") }
    }
    impl Default for () {
        fn default() -> () {}
    }
    impl PartialEq for () {
        fn eq(&self, other: &()) -> bool { true }
    }
    impl Eq for () {}
    impl PartialOrd for () {
        fn partial_cmp(&self, other: &()) -> Option<crate::cmp::Ordering> { Some(crate::cmp::Ordering::Equal) }
    }
    impl Ord for () {
        fn cmp(&self, other: &()) -> crate::cmp::Ordering { crate::cmp::Ordering::Equal }
    }
    impl Clone for () {
        fn clone(&self) -> () {}
    }
    impl Copy for () {}
    impl crate::hash::Hash for () {}

    impl Clone for bool {
        #[intrinsic = "copy"]
        fn clone(&self) -> bool;
    }
    impl Copy for bool {}
    impl PartialEq for bool {
        #[intrinsic = "eq"]
        fn eq(&self, other: &bool) -> bool;
    }
    impl Eq for bool {}
    impl PartialOrd for bool {
        #[intrinsic = "partial_cmp"]
        fn partial_cmp(&self, other: &bool) -> Option<crate::cmp::Ordering>;
    }
    impl Ord for bool {
        #[intrinsic = "cmp"]
        fn cmp(&self, other: &bool) -> crate::cmp::Ordering;
    }
    impl crate::hash::Hash for bool {}
    impl Default for bool {
        fn default() -> bool { false }
    }
    impl crate::fmt::Display for bool {
        #[intrinsic = "fmt_display_bool"]
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result;
    }
    impl crate::fmt::Debug for bool {
        #[intrinsic = "fmt_display_bool"]
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result;
    }
    impl crate::ops::Not for bool {
        type Output = bool;
        #[intrinsic = "not"]
        fn not(self) -> bool;
    }
    impl crate::str::FromStr for bool {
        type Err = crate::str_errors::ParseBoolError;
        #[intrinsic = "parse_bool"]
        fn from_str(s: &str) -> Result<bool, crate::str_errors::ParseBoolError>;
    }
    impl bool {
        pub fn then<T, F: FnOnce() -> T>(self, f: F) -> Option<T> { if self { Some(f()) } else { None } }
        pub fn then_some<T>(self, t: T) -> Option<T> { if self { Some(t) } else { None } }
    }
}

pub mod str_errors {
    #[derive(Debug, Clone, PartialEq, Eq)]
    pub struct ParseBoolError;
    impl crate::fmt::Display for ParseBoolError {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { f.write_str("provided string was not `true` or `false`") }
    }
    impl crate::error::Error for ParseBoolError {}
}

pub mod error {
    pub trait Error: crate::fmt::Debug + crate::fmt::Display {
        fn source(&self) -> Option<&dyn Error> { None }
        fn description(&self) -> &str { "description() is deprecated; use Display" }
    }
    impl Error for crate::fmt::Error {}
    impl Error for crate::string::FromUtf8Error {}
    impl Error for crate::char::ParseCharError {}
    #[derive(Debug)]
    pub struct StringError(pub crate::string::String);
    impl crate::fmt::Display for StringError {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { f.write_str(&self.0) }
    }
    impl Error for StringError {}
}

pub mod num {
    #[derive(Debug, Clone, Copy, PartialEq, Eq)]
    pub enum IntErrorKind { Empty, InvalidDigit, PosOverflow, NegOverflow, Zero }
    #[derive(Debug, Clone, PartialEq, Eq)]
    pub struct ParseIntError { kind: IntErrorKind }
    impl ParseIntError {
        pub fn kind(&self) -> &IntErrorKind { &self.kind }
    }
    impl crate::fmt::Display for ParseIntError {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result {
            f.write_str(match self.kind {
                IntErrorKind::Empty => "cannot parse integer from empty string",
                IntErrorKind::InvalidDigit => "invalid digit found in string",
                IntErrorKind::PosOverflow => "number too large to fit in target type",
                IntErrorKind::NegOverflow => "number too small to fit in target type",
                IntErrorKind::Zero => "number would be zero for non-zero type",
            })
        }
    }
    impl crate::error::Error for ParseIntError {}
    #[derive(Debug, Clone, PartialEq, Eq)]
    pub struct ParseFloatError { kind: u8 }
    impl crate::fmt::Display for ParseFloatError {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result {
            f.write_str(if self.kind == 0 { "cannot parse float from empty string" } else { "invalid float literal" })
        }
    }
    impl crate::error::Error for ParseFloatError {}
    #[derive(Debug, Clone, Copy, PartialEq, Eq)]
    pub struct TryFromIntError(());
    impl crate::fmt::Display for TryFromIntError {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { f.write_str("out of range integral type conversion attempted") }
    }
    impl crate::error::Error for TryFromIntError {}
    #[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Default, Hash)]
    pub struct Wrapping<T>(pub T);
}

pub mod io {
    use crate::string::String;

    pub type Result<T> = crate::result::Result<T, Error>;

    #[derive(Debug, Clone, Copy, PartialEq, Eq)]
    pub enum ErrorKind { NotFound, PermissionDenied, AlreadyExists, InvalidInput, InvalidData, UnexpectedEof, Other }
    #[derive(Debug)]
    pub struct Error { kind: ErrorKind, message: String }
    impl Error {
        pub fn new<E: crate::fmt::Display>(kind: ErrorKind, error: E) -> Error { Error { kind, message: format!("{}", error) } }
        pub fn other<E: crate::fmt::Display>(error: E) -> Error { Error { kind: ErrorKind::Other, message: format!("{}", error) } }
        pub fn kind(&self) -> ErrorKind { self.kind }
    }
    impl crate::fmt::Display for Error {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { f.write_str(&self.message) }
    }
    impl crate::error::Error for Error {}

    pub struct Stdin { inner: () }
    pub struct Stdout { inner: () }
    pub struct Stderr { inner: () }
    pub fn stdin() -> Stdin { Stdin { inner: () } }
    pub fn stdout() -> Stdout { Stdout { inner: () } }
    pub fn stderr() -> Stderr { Stderr { inner: () } }

    impl Stdin {
        #[intrinsic = "io_read_line"]
        pub fn read_line(&self, buf: &mut String) -> Result<usize>;
        pub fn lines(self) -> Lines { Lines { inner: () } }
        pub fn lock(&self) -> Stdin { Stdin { inner: () } }
        pub fn read_to_string(&mut self, buf: &mut String) -> Result<usize> {
            let mut total = 0;
            loop {
                let n = self.read_line(buf)?;
                if n == 0 { return Ok(total); }
                total += n;
            }
        }
    }
    pub struct Lines { inner: () }
    impl Iterator for Lines {
        type Item = Result<String>;
        fn next(&mut self) -> Option<Result<String>> {
            let mut s = String::new();
            match stdin().read_line(&mut s) {
                Ok(0) => None,
                Ok(_) => {
                    if s.ends_with('\n') { s.pop(); }
                    Some(Ok(s))
                }
                Err(e) => Some(Err(e)),
            }
        }
    }
    pub trait BufRead {
        fn read_line(&mut self, buf: &mut String) -> Result<usize>;
    }
    impl BufRead for Stdin {
        fn read_line(&mut self, buf: &mut String) -> Result<usize> { Stdin::read_line(self, buf) }
    }
    pub trait Read {
        fn read_to_string(&mut self, buf: &mut String) -> Result<usize>;
    }
    impl Read for Stdin {
        fn read_to_string(&mut self, buf: &mut String) -> Result<usize> { Stdin::read_to_string(self, buf) }
    }
    pub trait Write {
        fn write_str_out(&mut self, s: &str) -> Result<()>;
        fn flush(&mut self) -> Result<()> { Ok(()) }
        fn write_all(&mut self, buf: &[u8]) -> Result<()> { Ok(()) }
    }
    impl Write for Stdout {
        #[intrinsic = "io_write_stdout"]
        fn write_str_out(&mut self, s: &str) -> Result<()>;
    }
    impl Write for Stderr {
        #[intrinsic = "io_write_stderr"]
        fn write_str_out(&mut self, s: &str) -> Result<()>;
    }
    impl Stdout {
        pub fn lock(&self) -> Stdout { Stdout { inner: () } }
    }
    impl crate::fmt::Write for Stdout {
        #[intrinsic = "io_write_stdout_fmt"]
        fn write_str(&mut self, s: &str) -> crate::fmt::Result;
    }
    impl crate::fmt::Write for Stderr {
        #[intrinsic = "io_write_stderr_fmt"]
        fn write_str(&mut self, s: &str) -> crate::fmt::Result;
    }
    pub struct BufReader<R> { inner: R }
    impl<R> BufReader<R> {
        pub fn new(inner: R) -> BufReader<R> { BufReader { inner } }
    }
    impl BufReader<Stdin> {
        pub fn lines(self) -> Lines { Lines { inner: () } }
        pub fn read_line(&mut self, buf: &mut String) -> Result<usize> { self.inner.read_line(buf) }
    }
    pub struct BufWriter<W> { inner: W }
    impl<W> BufWriter<W> {
        pub fn new(inner: W) -> BufWriter<W> { BufWriter { inner } }
        pub fn flush(&mut self) -> Result<()> { Ok(()) }
    }
    impl crate::fmt::Write for BufWriter<Stdout> {
        #[intrinsic = "io_write_stdout_fmt"]
        fn write_str(&mut self, s: &str) -> crate::fmt::Result;
    }
    pub mod prelude {
        pub use super::{BufRead, Read, Write};
    }
}

pub mod fs {
    use crate::string::String;
    #[intrinsic = "fs_read_to_string"]
    pub fn read_to_string(path: &str) -> crate::io::Result<String>;
    #[intrinsic = "fs_write"]
    pub fn write(path: &str, contents: &str) -> crate::io::Result<()>;
    #[intrinsic = "fs_exists"]
    pub fn exists(path: &str) -> bool;
    #[intrinsic = "fs_remove_file"]
    pub fn remove_file(path: &str) -> crate::io::Result<()>;
    #[intrinsic = "fs_create_dir"]
    pub fn create_dir(path: &str) -> crate::io::Result<()>;
    #[intrinsic = "fs_create_dir"]
    pub fn create_dir_all(path: &str) -> crate::io::Result<()>;
}

pub mod env {
    #[intrinsic = "env_args"]
    pub fn args() -> crate::iter::VecIter<crate::string::String>;
    pub fn var(key: &str) -> Result<crate::string::String, VarError> { Err(VarError::NotPresent) }
    #[derive(Debug, Clone, PartialEq, Eq)]
    pub enum VarError { NotPresent, NotUnicode(crate::string::String) }
    impl crate::fmt::Display for VarError {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { f.write_str("environment variable not found") }
    }
}

pub mod process {
    #[intrinsic = "process_exit"]
    pub fn exit(code: i32) -> !;
    #[intrinsic = "process_abort"]
    pub fn abort() -> !;
}

pub mod time {
    #[derive(Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Hash, Default)]
    pub struct Duration { nanos: u64 }
    impl crate::fmt::Debug for Duration {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result {
            let (whole, frac, digits, unit) = if self.nanos >= 1000000000 {
                (self.nanos / 1000000000, self.nanos % 1000000000, 9, "s")
            } else if self.nanos >= 1000000 {
                (self.nanos / 1000000, self.nanos % 1000000, 6, "ms")
            } else if self.nanos >= 1000 {
                (self.nanos / 1000, self.nanos % 1000, 3, "µs")
            } else {
                (self.nanos, 0, 0, "ns")
            };
            let mut text = crate::string::String::new();
            match f.precision() {
                Some(p) => {
                    let mut whole = whole;
                    let mut frac_text = crate::string::String::new();
                    if p > 0 {
                        let mut scaled = frac;
                        let mut d = digits;
                        let mut kept = 0;
                        let mut rounded: u64 = 0;
                        while kept < p {
                            if d > 0 {
                                let div = 10u64.pow(d - 1);
                                rounded = rounded * 10 + scaled / div;
                                scaled = scaled % div;
                                d -= 1;
                            } else {
                                rounded = rounded * 10;
                            }
                            kept += 1;
                        }
                        if d > 0 && scaled * 2 >= 10u64.pow(d) { rounded += 1; }
                        if rounded >= 10u64.pow(p as u32) { rounded -= 10u64.pow(p as u32); whole += 1; }
                        frac_text = format!("{:0width$}", rounded, width = p);
                    } else if digits > 0 && frac * 2 >= 10u64.pow(digits) {
                        whole += 1;
                    }
                    text.push_str(&whole.to_string());
                    if p > 0 { text.push('.'); text.push_str(&frac_text); }
                }
                None => {
                    text.push_str(&whole.to_string());
                    if frac > 0 {
                        let mut s = format!("{:0width$}", frac, width = digits as usize);
                        while s.ends_with('0') { s.pop(); }
                        text.push('.');
                        text.push_str(&s);
                    }
                }
            }
            text.push_str(unit);
            if f.precision().is_some() { return f.write_str(&text); }
            f.pad(&text)
        }
    }
    impl Duration {
        pub const ZERO: Duration = Duration { nanos: 0 };
        pub fn new(secs: u64, nanos: u32) -> Duration { Duration { nanos: secs * 1000000000 + nanos as u64 } }
        pub fn from_secs(secs: u64) -> Duration { Duration { nanos: secs * 1000000000 } }
        pub fn from_millis(millis: u64) -> Duration { Duration { nanos: millis * 1000000 } }
        pub fn from_micros(micros: u64) -> Duration { Duration { nanos: micros * 1000 } }
        pub fn from_nanos(nanos: u64) -> Duration { Duration { nanos } }
        pub fn from_secs_f64(secs: f64) -> Duration { Duration { nanos: (secs * 1000000000.0) as u64 } }
        pub fn from_secs_f32(secs: f32) -> Duration { Duration { nanos: (secs as f64 * 1000000000.0) as u64 } }
        pub fn as_secs(&self) -> u64 { self.nanos / 1000000000 }
        pub fn as_millis(&self) -> u128 { (self.nanos / 1000000) as u128 }
        pub fn as_micros(&self) -> u128 { (self.nanos / 1000) as u128 }
        pub fn as_nanos(&self) -> u128 { self.nanos as u128 }
        pub fn as_secs_f64(&self) -> f64 { self.nanos as f64 / 1000000000.0 }
        pub fn as_secs_f32(&self) -> f32 { (self.nanos as f64 / 1000000000.0) as f32 }
        pub fn subsec_millis(&self) -> u32 { ((self.nanos % 1000000000) / 1000000) as u32 }
        pub fn subsec_nanos(&self) -> u32 { (self.nanos % 1000000000) as u32 }
        pub fn is_zero(&self) -> bool { self.nanos == 0 }
    }
    impl crate::ops::Add for Duration {
        type Output = Duration;
        fn add(self, rhs: Duration) -> Duration { Duration { nanos: self.nanos + rhs.nanos } }
    }
    impl crate::ops::Sub for Duration {
        type Output = Duration;
        fn sub(self, rhs: Duration) -> Duration { Duration { nanos: self.nanos - rhs.nanos } }
    }
    impl crate::ops::Mul<u32> for Duration {
        type Output = Duration;
        fn mul(self, rhs: u32) -> Duration { Duration { nanos: self.nanos * rhs as u64 } }
    }
    impl crate::ops::AddAssign for Duration {
        fn add_assign(&mut self, rhs: Duration) { self.nanos += rhs.nanos; }
    }
    #[derive(Clone, Copy, Debug, PartialEq, Eq, PartialOrd, Ord, Hash)]
    pub struct Instant { millis: u64 }
    impl Instant {
        #[intrinsic = "instant_now"]
        pub fn now() -> Instant;
        pub fn elapsed(&self) -> Duration { Instant::now().duration_since(*self) }
        pub fn duration_since(&self, earlier: Instant) -> Duration {
            Duration::from_millis(if self.millis > earlier.millis { self.millis - earlier.millis } else { 0 })
        }
    }
    impl crate::ops::Sub for Instant {
        type Output = Duration;
        fn sub(self, rhs: Instant) -> Duration { self.duration_since(rhs) }
    }
    impl crate::ops::Add<Duration> for Instant {
        type Output = Instant;
        fn add(self, rhs: Duration) -> Instant { Instant { millis: self.millis + rhs.as_millis() as u64 } }
    }
    #[derive(Clone, Copy, Debug, PartialEq, Eq, PartialOrd, Ord, Hash)]
    pub struct SystemTime { millis: u64 }
    pub const UNIX_EPOCH: SystemTime = SystemTime { millis: 0 };
    impl SystemTime {
        pub const UNIX_EPOCH: SystemTime = SystemTime { millis: 0 };
        #[intrinsic = "system_time_now"]
        pub fn now() -> SystemTime;
        pub fn duration_since(&self, earlier: SystemTime) -> Result<Duration, SystemTimeError> {
            Ok(Duration::from_millis(self.millis - earlier.millis))
        }
        pub fn elapsed(&self) -> Result<Duration, SystemTimeError> { SystemTime::now().duration_since(*self) }
    }
    #[derive(Clone, Debug)]
    pub struct SystemTimeError;
}

pub mod thread {
    #[intrinsic = "thread_sleep"]
    pub fn sleep(dur: crate::time::Duration);
    #[intrinsic = "thread_yield"]
    pub fn yield_now();
}

pub mod prelude {
    pub use crate::marker::{Copy, Send, Sized, Sync, Unpin};
    pub use crate::ops::{Drop, Fn, FnMut, FnOnce};
    pub use crate::mem::drop;
    pub use crate::boxed::Box;
    pub use crate::borrow::ToOwned;
    pub use crate::clone::Clone;
    pub use crate::cmp::{PartialEq, PartialOrd, Eq, Ord};
    pub use crate::convert::{AsRef, AsMut, Into, From, TryFrom, TryInto};
    pub use crate::default::Default;
    pub use crate::iter::{Iterator, Extend, IntoIterator, DoubleEndedIterator, ExactSizeIterator, FromIterator};
    pub use crate::option::Option::{self, Some, None};
    pub use crate::result::Result::{self, Ok, Err};
    pub use crate::string::{String, ToString};
    pub use crate::vec::Vec;
}
