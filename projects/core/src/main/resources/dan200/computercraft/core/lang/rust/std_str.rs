// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

pub mod str {
    use crate::iter::VecIter;
    use crate::string::String;
    use crate::vec::Vec;

    pub trait FromStr: Sized {
        type Err;
        fn from_str(s: &str) -> Result<Self, Self::Err>;
    }

    pub type Chars = VecIter<char>;
    pub type IntoChars = VecIter<char>;
    pub type CharIndices = VecIter<(usize, char)>;
    pub type Bytes = VecIter<u8>;
    pub type Split<'a> = VecIter<&'a str>;
    pub type Lines<'a> = VecIter<&'a str>;
    pub type SplitWhitespace<'a> = VecIter<&'a str>;
    pub type Matches<'a> = VecIter<&'a str>;

    #[repr_kind = "opaque"]
    pub struct Matcher { inner: () }
    pub trait Pattern {
        fn into_matcher(self) -> Matcher;
    }
    impl Pattern for char {
        #[intrinsic = "matcher_char"]
        fn into_matcher(self) -> Matcher;
    }
    impl<'a> Pattern for &'a str {
        #[intrinsic = "matcher_str"]
        fn into_matcher(self) -> Matcher;
    }
    impl<'a> Pattern for &'a String {
        #[intrinsic = "matcher_str"]
        fn into_matcher(self) -> Matcher;
    }
    impl<'a, 'b> Pattern for &'a &'b str {
        #[intrinsic = "matcher_str"]
        fn into_matcher(self) -> Matcher;
    }
    impl<'a> Pattern for &'a [char] {
        #[intrinsic = "matcher_chars"]
        fn into_matcher(self) -> Matcher;
    }
    impl<const N: usize> Pattern for [char; N] {
        #[intrinsic = "matcher_chars"]
        fn into_matcher(self) -> Matcher;
    }
    impl<'a, const N: usize> Pattern for &'a [char; N] {
        #[intrinsic = "matcher_chars"]
        fn into_matcher(self) -> Matcher;
    }
    impl<F: FnMut(char) -> bool> Pattern for F {
        #[intrinsic = "matcher_fn"]
        fn into_matcher(self) -> Matcher;
    }

    #[derive(Debug, Clone, PartialEq, Eq)]
    pub struct Utf8Error { valid_up_to: usize }
    impl crate::fmt::Display for Utf8Error {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { f.write_str("invalid utf-8 sequence") }
    }
    #[intrinsic = "str_from_utf8"]
    pub fn from_utf8(v: &[u8]) -> Result<&str, Utf8Error>;

    impl str {
        #[intrinsic = "str_len"]
        pub fn len(&self) -> usize;
        pub fn is_empty(&self) -> bool { self.len() == 0 }
        #[intrinsic = "str_chars"]
        pub fn chars(&self) -> Chars;
        #[intrinsic = "str_char_indices"]
        pub fn char_indices(&self) -> CharIndices;
        #[intrinsic = "str_bytes"]
        pub fn bytes(&self) -> Bytes;
        #[intrinsic = "str_as_bytes"]
        pub fn as_bytes(&self) -> &[u8];
        #[intrinsic = "str_split_whitespace"]
        pub fn split_whitespace(&self) -> SplitWhitespace<'_>;
        #[intrinsic = "str_split_whitespace"]
        pub fn split_ascii_whitespace(&self) -> SplitWhitespace<'_>;
        #[intrinsic = "str_lines"]
        pub fn lines(&self) -> Lines<'_>;
        #[intrinsic = "str_split"]
        fn split_impl(&self, m: Matcher, limit: usize, inclusive: bool, terminator: bool) -> Split<'_>;
        #[intrinsic = "str_rsplit"]
        fn rsplit_impl(&self, m: Matcher, limit: usize) -> Split<'_>;
        pub fn split<P: Pattern>(&self, pat: P) -> Split<'_> { self.split_impl(pat.into_matcher(), 0, false, false) }
        pub fn splitn<P: Pattern>(&self, n: usize, pat: P) -> Split<'_> { self.split_impl(pat.into_matcher(), n, false, false) }
        pub fn split_inclusive<P: Pattern>(&self, pat: P) -> Split<'_> { self.split_impl(pat.into_matcher(), 0, true, false) }
        pub fn split_terminator<P: Pattern>(&self, pat: P) -> Split<'_> { self.split_impl(pat.into_matcher(), 0, false, true) }
        pub fn rsplit<P: Pattern>(&self, pat: P) -> Split<'_> { self.rsplit_impl(pat.into_matcher(), 0) }
        pub fn rsplitn<P: Pattern>(&self, n: usize, pat: P) -> Split<'_> { self.rsplit_impl(pat.into_matcher(), n) }
        #[intrinsic = "str_split_once"]
        fn split_once_impl(&self, m: Matcher, last: bool) -> Option<(&str, &str)>;
        pub fn split_once<P: Pattern>(&self, delimiter: P) -> Option<(&str, &str)> { self.split_once_impl(delimiter.into_matcher(), false) }
        pub fn rsplit_once<P: Pattern>(&self, delimiter: P) -> Option<(&str, &str)> { self.split_once_impl(delimiter.into_matcher(), true) }
        #[intrinsic = "str_split_at"]
        pub fn split_at(&self, mid: usize) -> (&str, &str);
        #[intrinsic = "str_find"]
        fn find_impl(&self, m: Matcher, last: bool) -> Option<usize>;
        pub fn find<P: Pattern>(&self, pat: P) -> Option<usize> { self.find_impl(pat.into_matcher(), false) }
        pub fn rfind<P: Pattern>(&self, pat: P) -> Option<usize> { self.find_impl(pat.into_matcher(), true) }
        pub fn contains<P: Pattern>(&self, pat: P) -> bool { self.find_impl(pat.into_matcher(), false).is_some() }
        #[intrinsic = "str_starts_with"]
        fn starts_with_impl(&self, m: Matcher) -> bool;
        #[intrinsic = "str_ends_with"]
        fn ends_with_impl(&self, m: Matcher) -> bool;
        pub fn starts_with<P: Pattern>(&self, pat: P) -> bool { self.starts_with_impl(pat.into_matcher()) }
        pub fn ends_with<P: Pattern>(&self, pat: P) -> bool { self.ends_with_impl(pat.into_matcher()) }
        #[intrinsic = "str_matches"]
        fn matches_impl(&self, m: Matcher) -> Matches<'_>;
        pub fn matches<P: Pattern>(&self, pat: P) -> Matches<'_> { self.matches_impl(pat.into_matcher()) }
        #[intrinsic = "str_match_indices"]
        fn match_indices_impl(&self, m: Matcher) -> VecIter<(usize, &str)>;
        pub fn match_indices<P: Pattern>(&self, pat: P) -> VecIter<(usize, &str)> { self.match_indices_impl(pat.into_matcher()) }
        #[intrinsic = "str_replace"]
        fn replace_impl(&self, m: Matcher, to: &str, count: usize) -> String;
        pub fn replace<P: Pattern>(&self, from: P, to: &str) -> String { self.replace_impl(from.into_matcher(), to, 0) }
        pub fn replacen<P: Pattern>(&self, pat: P, to: &str, count: usize) -> String {
            if count == 0 { return String::from(self); }
            self.replace_impl(pat.into_matcher(), to, count)
        }
        #[intrinsic = "str_trim"]
        pub fn trim(&self) -> &str;
        #[intrinsic = "str_trim_start"]
        pub fn trim_start(&self) -> &str;
        #[intrinsic = "str_trim_end"]
        pub fn trim_end(&self) -> &str;
        #[intrinsic = "str_trim_start"]
        pub fn trim_left(&self) -> &str;
        #[intrinsic = "str_trim_end"]
        pub fn trim_right(&self) -> &str;
        #[intrinsic = "str_trim_matches"]
        fn trim_matches_impl(&self, m: Matcher, start: bool, end: bool) -> &str;
        pub fn trim_matches<P: Pattern>(&self, pat: P) -> &str { self.trim_matches_impl(pat.into_matcher(), true, true) }
        pub fn trim_start_matches<P: Pattern>(&self, pat: P) -> &str { self.trim_matches_impl(pat.into_matcher(), true, false) }
        pub fn trim_end_matches<P: Pattern>(&self, pat: P) -> &str { self.trim_matches_impl(pat.into_matcher(), false, true) }
        #[intrinsic = "str_strip_prefix"]
        fn strip_prefix_impl(&self, m: Matcher) -> Option<&str>;
        #[intrinsic = "str_strip_suffix"]
        fn strip_suffix_impl(&self, m: Matcher) -> Option<&str>;
        pub fn strip_prefix<P: Pattern>(&self, prefix: P) -> Option<&str> { self.strip_prefix_impl(prefix.into_matcher()) }
        pub fn strip_suffix<P: Pattern>(&self, suffix: P) -> Option<&str> { self.strip_suffix_impl(suffix.into_matcher()) }
        #[intrinsic = "str_to_uppercase"]
        pub fn to_uppercase(&self) -> String;
        #[intrinsic = "str_to_lowercase"]
        pub fn to_lowercase(&self) -> String;
        #[intrinsic = "str_to_uppercase"]
        pub fn to_ascii_uppercase(&self) -> String;
        #[intrinsic = "str_to_lowercase"]
        pub fn to_ascii_lowercase(&self) -> String;
        #[intrinsic = "str_eq_ignore_ascii_case"]
        pub fn eq_ignore_ascii_case(&self, other: &str) -> bool;
        #[intrinsic = "str_is_ascii"]
        pub fn is_ascii(&self) -> bool;
        #[intrinsic = "str_repeat"]
        pub fn repeat(&self, n: usize) -> String;
        #[intrinsic = "string_identity"]
        pub fn to_owned(&self) -> String;
        #[intrinsic = "string_identity"]
        pub fn to_string(&self) -> String;
        #[intrinsic = "str_parse"]
        fn parse_dummy(&self) -> ();
        pub fn parse<F: FromStr>(&self) -> Result<F, F::Err> { F::from_str(self) }
        #[intrinsic = "str_get"]
        pub fn get<R: crate::slice::SliceRange>(&self, range: R) -> Option<&str>;
        #[intrinsic = "str_is_char_boundary"]
        pub fn is_char_boundary(&self, index: usize) -> bool;
        #[intrinsic = "string_identity"]
        pub fn as_str(&self) -> &str;
        #[intrinsic = "str_char_count"]
        fn char_count(&self) -> usize;
        #[intrinsic = "str_escape_debug"]
        pub fn escape_debug(&self) -> String;
        #[intrinsic = "str_escape_default"]
        pub fn escape_default(&self) -> String;
        #[intrinsic = "string_identity"]
        pub fn into_string(self: crate::boxed::Box<str>) -> String;
    }

    impl PartialEq for str {
        #[intrinsic = "eq"]
        fn eq(&self, other: &str) -> bool;
    }
    impl Eq for str {}
    impl PartialOrd for str {
        #[intrinsic = "partial_cmp"]
        fn partial_cmp(&self, other: &str) -> Option<crate::cmp::Ordering>;
        #[intrinsic = "lt"]
        fn lt(&self, other: &str) -> bool;
        #[intrinsic = "le"]
        fn le(&self, other: &str) -> bool;
        #[intrinsic = "gt"]
        fn gt(&self, other: &str) -> bool;
        #[intrinsic = "ge"]
        fn ge(&self, other: &str) -> bool;
    }
    impl Ord for str {
        #[intrinsic = "cmp"]
        fn cmp(&self, other: &str) -> crate::cmp::Ordering;
    }
    impl crate::hash::Hash for str {}
    impl crate::fmt::Display for str {
        #[intrinsic = "fmt_display_str"]
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result;
    }
    impl crate::fmt::Debug for str {
        #[intrinsic = "fmt_debug_str"]
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result;
    }
    impl crate::borrow::ToOwned for str {
        type Owned = String;
        #[intrinsic = "string_identity"]
        fn to_owned(&self) -> String;
    }
    impl crate::convert::AsRef<str> for str {
        #[intrinsic = "string_identity"]
        fn as_ref(&self) -> &str;
    }
    impl<'a> Default for &'a str {
        #[intrinsic = "string_new"]
        fn default() -> &'a str;
    }
    impl crate::ops::Index<crate::ops::Range<usize>> for str {
        type Output = str;
        #[intrinsic = "str_index_range"]
        fn index(&self, index: crate::ops::Range<usize>) -> &str;
    }
    impl crate::ops::Index<crate::ops::RangeInclusive<usize>> for str {
        type Output = str;
        #[intrinsic = "str_index_range"]
        fn index(&self, index: crate::ops::RangeInclusive<usize>) -> &str;
    }
    impl crate::ops::Index<crate::ops::RangeFrom<usize>> for str {
        type Output = str;
        #[intrinsic = "str_index_range"]
        fn index(&self, index: crate::ops::RangeFrom<usize>) -> &str;
    }
    impl crate::ops::Index<crate::ops::RangeTo<usize>> for str {
        type Output = str;
        #[intrinsic = "str_index_range"]
        fn index(&self, index: crate::ops::RangeTo<usize>) -> &str;
    }
    impl crate::ops::Index<crate::ops::RangeToInclusive<usize>> for str {
        type Output = str;
        #[intrinsic = "str_index_range"]
        fn index(&self, index: crate::ops::RangeToInclusive<usize>) -> &str;
    }
    impl crate::ops::Index<crate::ops::RangeFull> for str {
        type Output = str;
        #[intrinsic = "str_index_range"]
        fn index(&self, index: crate::ops::RangeFull) -> &str;
    }
    impl crate::ops::Index<crate::ops::Range<usize>> for String {
        type Output = str;
        #[intrinsic = "str_index_range"]
        fn index(&self, index: crate::ops::Range<usize>) -> &str;
    }
    impl crate::ops::Index<crate::ops::RangeInclusive<usize>> for String {
        type Output = str;
        #[intrinsic = "str_index_range"]
        fn index(&self, index: crate::ops::RangeInclusive<usize>) -> &str;
    }
    impl crate::ops::Index<crate::ops::RangeFrom<usize>> for String {
        type Output = str;
        #[intrinsic = "str_index_range"]
        fn index(&self, index: crate::ops::RangeFrom<usize>) -> &str;
    }
    impl crate::ops::Index<crate::ops::RangeTo<usize>> for String {
        type Output = str;
        #[intrinsic = "str_index_range"]
        fn index(&self, index: crate::ops::RangeTo<usize>) -> &str;
    }
    impl crate::ops::Index<crate::ops::RangeFull> for String {
        type Output = str;
        #[intrinsic = "str_index_range"]
        fn index(&self, index: crate::ops::RangeFull) -> &str;
    }
}

pub mod char {
    #[intrinsic = "char_from_u32"]
    pub fn from_u32(i: u32) -> Option<char>;
    #[intrinsic = "char_from_digit"]
    pub fn from_digit(num: u32, radix: u32) -> Option<char>;
    pub const MAX: char = '\u{10FFFF}';

    #[derive(Debug, Clone, PartialEq, Eq)]
    pub struct ParseCharError;
    impl crate::fmt::Display for ParseCharError {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { f.write_str("too many characters in string") }
    }
    #[derive(Debug, Clone, Copy, PartialEq, Eq)]
    pub struct CharTryFromError;

    impl char {
        pub const MAX: char = '\u{10FFFF}';
        #[intrinsic = "char_is_alphabetic"]
        pub fn is_alphabetic(self) -> bool;
        #[intrinsic = "char_is_numeric"]
        pub fn is_numeric(self) -> bool;
        #[intrinsic = "char_is_alphanumeric"]
        pub fn is_alphanumeric(self) -> bool;
        #[intrinsic = "char_is_whitespace"]
        pub fn is_whitespace(self) -> bool;
        #[intrinsic = "char_is_uppercase"]
        pub fn is_uppercase(self) -> bool;
        #[intrinsic = "char_is_lowercase"]
        pub fn is_lowercase(self) -> bool;
        #[intrinsic = "char_is_control"]
        pub fn is_control(self) -> bool;
        #[intrinsic = "char_is_ascii"]
        pub fn is_ascii(&self) -> bool;
        #[intrinsic = "char_is_ascii_alphabetic"]
        pub fn is_ascii_alphabetic(&self) -> bool;
        #[intrinsic = "char_is_ascii_uppercase"]
        pub fn is_ascii_uppercase(&self) -> bool;
        #[intrinsic = "char_is_ascii_lowercase"]
        pub fn is_ascii_lowercase(&self) -> bool;
        #[intrinsic = "char_is_ascii_digit"]
        pub fn is_ascii_digit(&self) -> bool;
        #[intrinsic = "char_is_ascii_hexdigit"]
        pub fn is_ascii_hexdigit(&self) -> bool;
        #[intrinsic = "char_is_ascii_alphanumeric"]
        pub fn is_ascii_alphanumeric(&self) -> bool;
        #[intrinsic = "char_is_ascii_whitespace"]
        pub fn is_ascii_whitespace(&self) -> bool;
        #[intrinsic = "char_is_ascii_punctuation"]
        pub fn is_ascii_punctuation(&self) -> bool;
        #[intrinsic = "char_is_ascii_graphic"]
        pub fn is_ascii_graphic(&self) -> bool;
        #[intrinsic = "char_is_ascii_control"]
        pub fn is_ascii_control(&self) -> bool;
        #[intrinsic = "char_is_digit"]
        pub fn is_digit(self, radix: u32) -> bool;
        #[intrinsic = "char_to_digit"]
        pub fn to_digit(self, radix: u32) -> Option<u32>;
        #[intrinsic = "char_to_uppercase"]
        pub fn to_uppercase(self) -> crate::iter::VecIter<char>;
        #[intrinsic = "char_to_lowercase"]
        pub fn to_lowercase(self) -> crate::iter::VecIter<char>;
        #[intrinsic = "char_to_ascii_uppercase"]
        pub fn to_ascii_uppercase(&self) -> char;
        #[intrinsic = "char_to_ascii_lowercase"]
        pub fn to_ascii_lowercase(&self) -> char;
        #[intrinsic = "char_eq_ignore_ascii_case"]
        pub fn eq_ignore_ascii_case(&self, other: &char) -> bool;
        #[intrinsic = "char_len_utf8"]
        pub fn len_utf8(self) -> usize;
        #[intrinsic = "char_from_u32"]
        pub fn from_u32(i: u32) -> Option<char>;
        #[intrinsic = "char_from_digit"]
        pub fn from_digit(num: u32, radix: u32) -> Option<char>;
        pub fn make_ascii_uppercase(&mut self) { *self = self.to_ascii_uppercase(); }
        pub fn make_ascii_lowercase(&mut self) { *self = self.to_ascii_lowercase(); }
    }
    impl Clone for char {
        #[intrinsic = "copy"]
        fn clone(&self) -> char;
    }
    impl Copy for char {}
    impl PartialEq for char {
        #[intrinsic = "eq"]
        fn eq(&self, other: &char) -> bool;
    }
    impl Eq for char {}
    impl PartialOrd for char {
        #[intrinsic = "partial_cmp"]
        fn partial_cmp(&self, other: &char) -> Option<crate::cmp::Ordering>;
        #[intrinsic = "lt"]
        fn lt(&self, other: &char) -> bool;
        #[intrinsic = "le"]
        fn le(&self, other: &char) -> bool;
        #[intrinsic = "gt"]
        fn gt(&self, other: &char) -> bool;
        #[intrinsic = "ge"]
        fn ge(&self, other: &char) -> bool;
    }
    impl Ord for char {
        #[intrinsic = "cmp"]
        fn cmp(&self, other: &char) -> crate::cmp::Ordering;
    }
    impl crate::hash::Hash for char {}
    impl Default for char {
        fn default() -> char { '\0' }
    }
    impl crate::fmt::Display for char {
        #[intrinsic = "fmt_display_str"]
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result;
    }
    impl crate::fmt::Debug for char {
        #[intrinsic = "fmt_debug_char"]
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result;
    }
    impl crate::str::FromStr for char {
        type Err = ParseCharError;
        #[intrinsic = "parse_char"]
        fn from_str(s: &str) -> Result<char, ParseCharError>;
    }
    impl From<u8> for char {
        #[intrinsic = "char_from_byte"]
        fn from(b: u8) -> char;
    }
    impl From<char> for u32 {
        #[intrinsic = "char_to_u32"]
        fn from(c: char) -> u32;
    }
    impl TryFrom<u32> for char {
        type Error = CharTryFromError;
        fn try_from(i: u32) -> Result<char, CharTryFromError> {
            match from_u32(i) { Some(c) => Ok(c), None => Err(CharTryFromError) }
        }
    }
}
