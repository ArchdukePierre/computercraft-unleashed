// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

pub mod slice {
    use crate::iter::VecIter;
    use crate::vec::Vec;
    use crate::cmp::Ordering;

    pub trait SliceRange {
        #[intrinsic = "range_bounds"]
        fn bounds(&self, len: usize) -> (usize, usize);
    }
    impl SliceRange for crate::ops::Range<usize> {
        #[intrinsic = "range_bounds"]
        fn bounds(&self, len: usize) -> (usize, usize);
    }
    impl SliceRange for crate::ops::RangeInclusive<usize> {
        #[intrinsic = "range_bounds"]
        fn bounds(&self, len: usize) -> (usize, usize);
    }
    impl SliceRange for crate::ops::RangeFrom<usize> {
        #[intrinsic = "range_bounds"]
        fn bounds(&self, len: usize) -> (usize, usize);
    }
    impl SliceRange for crate::ops::RangeTo<usize> {
        #[intrinsic = "range_bounds"]
        fn bounds(&self, len: usize) -> (usize, usize);
    }
    impl SliceRange for crate::ops::RangeToInclusive<usize> {
        #[intrinsic = "range_bounds"]
        fn bounds(&self, len: usize) -> (usize, usize);
    }
    impl SliceRange for crate::ops::RangeFull {
        #[intrinsic = "range_bounds"]
        fn bounds(&self, len: usize) -> (usize, usize);
    }

    pub struct Iter<'a, T> { s: &'a [T], i: usize, j: usize }
    impl<'a, T> Clone for Iter<'a, T> {
        fn clone(&self) -> Iter<'a, T> { Iter { s: self.s, i: self.i, j: self.j } }
    }
    impl<'a, T> Iter<'a, T> {
        pub fn as_slice(&self) -> &'a [T] { &self.s[self.i..self.j] }
    }
    impl<'a, T> Iterator for Iter<'a, T> {
        type Item = &'a T;
        #[intrinsic = "slice_iter_next"]
        fn next(&mut self) -> Option<&'a T>;
        fn size_hint(&self) -> (usize, Option<usize>) { (self.j - self.i, Some(self.j - self.i)) }
        fn count(self) -> usize { self.j - self.i }
        fn nth(&mut self, n: usize) -> Option<&'a T> {
            self.i = if self.i + n < self.j { self.i + n } else { self.j };
            self.next()
        }
    }
    impl<'a, T> DoubleEndedIterator for Iter<'a, T> {
        #[intrinsic = "slice_iter_next_back"]
        fn next_back(&mut self) -> Option<&'a T>;
    }
    impl<'a, T> ExactSizeIterator for Iter<'a, T> {
        fn len(&self) -> usize { self.j - self.i }
    }

    pub struct IterMut<'a, T> { s: &'a mut [T], i: usize, j: usize }
    impl<'a, T> Iterator for IterMut<'a, T> {
        type Item = &'a mut T;
        #[intrinsic = "slice_iter_mut_next"]
        fn next(&mut self) -> Option<&'a mut T>;
        fn size_hint(&self) -> (usize, Option<usize>) { (self.j - self.i, Some(self.j - self.i)) }
    }
    impl<'a, T> DoubleEndedIterator for IterMut<'a, T> {
        #[intrinsic = "slice_iter_mut_next_back"]
        fn next_back(&mut self) -> Option<&'a mut T>;
    }
    impl<'a, T> ExactSizeIterator for IterMut<'a, T> {
        fn len(&self) -> usize { self.j - self.i }
    }

    impl<T> [T] {
        #[intrinsic = "slice_len"]
        pub fn len(&self) -> usize;
        pub fn is_empty(&self) -> bool { self.len() == 0 }
        #[intrinsic = "slice_iter"]
        pub fn iter(&self) -> Iter<'_, T>;
        #[intrinsic = "slice_iter_mut"]
        pub fn iter_mut(&mut self) -> IterMut<'_, T>;
        pub fn first(&self) -> Option<&T> { if self.is_empty() { None } else { Some(&self[0]) } }
        pub fn last(&self) -> Option<&T> { if self.is_empty() { None } else { Some(&self[self.len() - 1]) } }
        pub fn first_mut(&mut self) -> Option<&mut T> { if self.is_empty() { None } else { Some(&mut self[0]) } }
        pub fn last_mut(&mut self) -> Option<&mut T> { let n = self.len(); if n == 0 { None } else { Some(&mut self[n - 1]) } }
        pub fn split_first(&self) -> Option<(&T, &[T])> { if self.is_empty() { None } else { Some((&self[0], &self[1..])) } }
        pub fn split_last(&self) -> Option<(&T, &[T])> { let n = self.len(); if n == 0 { None } else { Some((&self[n - 1], &self[..n - 1])) } }
        pub fn get(&self, index: usize) -> Option<&T> { if index < self.len() { Some(&self[index]) } else { None } }
        pub fn get_mut(&mut self, index: usize) -> Option<&mut T> { if index < self.len() { Some(&mut self[index]) } else { None } }
        #[intrinsic = "slice_range"]
        pub fn get_range<R: SliceRange>(&self, range: R) -> Option<&[T]>;
        #[intrinsic = "slice_swap"]
        pub fn swap(&mut self, a: usize, b: usize);
        #[intrinsic = "slice_reverse"]
        pub fn reverse(&mut self);
        pub fn contains(&self, x: &T) -> bool where T: PartialEq {
            for e in self.iter() { if *e == *x { return true; } }
            false
        }
        pub fn starts_with(&self, needle: &[T]) -> bool where T: PartialEq {
            let n = needle.len();
            if n > self.len() { return false; }
            let mut i = 0;
            while i < n { if self[i] != needle[i] { return false; } i += 1; }
            true
        }
        pub fn ends_with(&self, needle: &[T]) -> bool where T: PartialEq {
            let (m, n) = (self.len(), needle.len());
            if n > m { return false; }
            let mut i = 0;
            while i < n { if self[m - n + i] != needle[i] { return false; } i += 1; }
            true
        }
        #[intrinsic = "slice_sort_by"]
        pub fn sort_by<F: FnMut(&T, &T) -> Ordering>(&mut self, compare: F);
        pub fn sort(&mut self) where T: Ord { self.sort_by(|a, b| a.cmp(b)) }
        pub fn sort_unstable(&mut self) where T: Ord { self.sort_by(|a, b| a.cmp(b)) }
        pub fn sort_unstable_by<F: FnMut(&T, &T) -> Ordering>(&mut self, compare: F) { self.sort_by(compare) }
        pub fn sort_by_key<K: Ord, F: FnMut(&T) -> K>(&mut self, f: F) {
            let mut f = f;
            self.sort_by(|a, b| f(a).cmp(&f(b)))
        }
        pub fn sort_unstable_by_key<K: Ord, F: FnMut(&T) -> K>(&mut self, f: F) { self.sort_by_key(f) }
        pub fn sort_by_cached_key<K: Ord, F: FnMut(&T) -> K>(&mut self, f: F) { self.sort_by_key(f) }
        pub fn is_sorted(&self) -> bool where T: PartialOrd {
            let mut i = 1;
            while i < self.len() { if self[i] < self[i - 1] { return false; } i += 1; }
            true
        }
        pub fn binary_search_by<F: FnMut(&T) -> Ordering>(&self, f: F) -> Result<usize, usize> {
            let mut f = f;
            let mut lo = 0;
            let mut hi = self.len();
            while lo < hi {
                let mid = lo + (hi - lo) / 2;
                match f(&self[mid]) {
                    Ordering::Less => lo = mid + 1,
                    Ordering::Greater => hi = mid,
                    Ordering::Equal => return Ok(mid),
                }
            }
            Err(lo)
        }
        pub fn binary_search(&self, x: &T) -> Result<usize, usize> where T: Ord { self.binary_search_by(|p| p.cmp(x)) }
        pub fn binary_search_by_key<B: Ord, F: FnMut(&T) -> B>(&self, b: &B, f: F) -> Result<usize, usize> {
            let mut f = f;
            self.binary_search_by(|k| f(k).cmp(b))
        }
        pub fn partition_point<P: FnMut(&T) -> bool>(&self, pred: P) -> usize {
            let mut pred = pred;
            self.binary_search_by(|x| if pred(x) { Ordering::Less } else { Ordering::Greater }).unwrap_or_else(|i| i)
        }
        pub fn to_vec(&self) -> Vec<T> where T: Clone {
            let mut v = Vec::with_capacity(self.len());
            for x in self.iter() { v.push(x.clone()); }
            v
        }
        pub fn into_vec(self: crate::boxed::Box<[T]>) -> Vec<T> where T: Clone { self.to_vec() }
        #[intrinsic = "slice_fill"]
        pub fn fill(&mut self, value: T) where T: Clone;
        pub fn fill_with<F: FnMut() -> T>(&mut self, f: F) {
            let mut f = f;
            let mut i = 0;
            while i < self.len() { self[i] = f(); i += 1; }
        }
        pub fn swap_with_slice(&mut self, other: &mut [T]) {
            let mut i = 0;
            while i < self.len() { crate::mem::swap(&mut self[i], &mut other[i]); i += 1; }
        }
        pub fn copy_from_slice(&mut self, src: &[T]) where T: Copy {
            if self.len() != src.len() { crate::panicking::panic_str("source slice length does not match destination slice length"); }
            let mut i = 0;
            while i < src.len() { self[i] = src[i]; i += 1; }
        }
        pub fn clone_from_slice(&mut self, src: &[T]) where T: Clone {
            let mut i = 0;
            while i < src.len() { self[i] = src[i].clone(); i += 1; }
        }
        pub fn rotate_left(&mut self, mid: usize) {
            let n = self.len();
            if n == 0 { return; }
            self[..mid].reverse();
            self[mid..].reverse();
            self.reverse();
        }
        pub fn rotate_right(&mut self, k: usize) {
            let n = self.len();
            if n == 0 { return; }
            self.rotate_left(n - k % n);
        }
        #[intrinsic = "slice_split_at"]
        pub fn split_at(&self, mid: usize) -> (&[T], &[T]);
        #[intrinsic = "slice_split_at"]
        pub fn split_at_mut(&mut self, mid: usize) -> (&mut [T], &mut [T]);
        #[intrinsic = "slice_windows"]
        pub fn windows(&self, size: usize) -> VecIter<&[T]>;
        #[intrinsic = "slice_chunks"]
        pub fn chunks(&self, size: usize) -> VecIter<&[T]>;
        #[intrinsic = "slice_chunks"]
        pub fn chunks_mut(&mut self, size: usize) -> VecIter<&mut [T]>;
        #[intrinsic = "slice_chunks_exact"]
        pub fn chunks_exact(&self, size: usize) -> VecIter<&[T]>;
        #[intrinsic = "slice_rchunks"]
        pub fn rchunks(&self, size: usize) -> VecIter<&[T]>;
        pub fn split<F: FnMut(&T) -> bool>(&self, pred: F) -> VecIter<&[T]> {
            let mut pred = pred;
            let mut out = Vec::new();
            let mut start = 0;
            let mut i = 0;
            while i < self.len() {
                if pred(&self[i]) { out.push(&self[start..i]); start = i + 1; }
                i += 1;
            }
            out.push(&self[start..]);
            out.into_iter()
        }
        pub fn concat<Item: ?Sized>(&self) -> <[T] as Concat<Item>>::Output where [T]: Concat<Item> {
            <[T] as Concat<Item>>::concat_parts(self)
        }
        pub fn repeat(&self, n: usize) -> Vec<T> where T: Copy {
            let mut out = Vec::new();
            let mut k = 0;
            while k < n { out.extend_from_slice(self); k += 1; }
            out
        }
    }

    impl<T> crate::ops::Index<usize> for [T] {
        type Output = T;
        #[intrinsic = "slice_index"]
        fn index(&self, index: usize) -> &T;
    }
    impl<T> crate::ops::IndexMut<usize> for [T] {
        #[intrinsic = "slice_index_mut"]
        fn index_mut(&mut self, index: usize) -> &mut T;
    }
    impl<T, R: SliceRange> crate::ops::Index<R> for [T] {
        type Output = [T];
        #[intrinsic = "slice_index_range"]
        fn index(&self, index: R) -> &[T];
    }
    impl<T, R: SliceRange> crate::ops::IndexMut<R> for [T] {
        #[intrinsic = "slice_index_range"]
        fn index_mut(&mut self, index: R) -> &mut [T];
    }
    impl<'a, T> IntoIterator for &'a [T] {
        type Item = &'a T;
        type IntoIter = Iter<'a, T>;
        #[intrinsic = "slice_iter"]
        fn into_iter(self) -> Iter<'a, T>;
    }
    impl<'a, T> IntoIterator for &'a mut [T] {
        type Item = &'a mut T;
        type IntoIter = IterMut<'a, T>;
        #[intrinsic = "slice_iter_mut"]
        fn into_iter(self) -> IterMut<'a, T>;
    }
    impl<T: PartialEq> PartialEq for [T] {
        fn eq(&self, other: &[T]) -> bool {
            if self.len() != other.len() { return false; }
            let mut i = 0;
            while i < self.len() { if self[i] != other[i] { return false; } i += 1; }
            true
        }
    }
    impl<T: Eq> Eq for [T] {}
    impl<T: PartialOrd> PartialOrd for [T] {
        fn partial_cmp(&self, other: &[T]) -> Option<Ordering> {
            let n = if self.len() < other.len() { self.len() } else { other.len() };
            let mut i = 0;
            while i < n {
                match self[i].partial_cmp(&other[i]) {
                    Some(Ordering::Equal) => {}
                    non_eq => return non_eq,
                }
                i += 1;
            }
            self.len().partial_cmp(&other.len())
        }
    }
    impl<T: Ord> Ord for [T] {
        fn cmp(&self, other: &[T]) -> Ordering {
            let n = if self.len() < other.len() { self.len() } else { other.len() };
            let mut i = 0;
            while i < n {
                match self[i].cmp(&other[i]) {
                    Ordering::Equal => {}
                    non_eq => return non_eq,
                }
                i += 1;
            }
            self.len().cmp(&other.len())
        }
    }
    impl<T: crate::hash::Hash> crate::hash::Hash for [T] {}
    impl<T: crate::fmt::Debug> crate::fmt::Debug for [T] {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result {
            let mut list = f.debug_list();
            for x in self.iter() { list.entry(x); }
            list.finish()
        }
    }
    impl<T: Clone> crate::borrow::ToOwned for [T] {
        type Owned = Vec<T>;
        fn to_owned(&self) -> Vec<T> { self.to_vec() }
    }
    impl<T> AsRef<[T]> for [T] {
        #[intrinsic = "identity"]
        fn as_ref(&self) -> &[T];
    }

    pub trait Join<Sep> {
        type Output;
        fn join(&self, sep: Sep) -> Self::Output;
    }
    impl<S: crate::borrow::Borrow<str>> [S] {
        #[intrinsic = "slice_join_str"]
        pub fn join(&self, sep: &str) -> String;
    }

    pub trait Concat<Item: ?Sized> {
        type Output;
        fn concat_parts(parts: &Self) -> Self::Output;
    }
    impl<S: crate::borrow::Borrow<str>> Concat<str> for [S] {
        type Output = String;
        #[intrinsic = "slice_concat_str"]
        fn concat_parts(parts: &[S]) -> String;
    }
    impl<T: Clone, V: crate::borrow::Borrow<[T]>> Concat<T> for [V] {
        type Output = Vec<T>;
        fn concat_parts(parts: &[V]) -> Vec<T> {
            let mut out = Vec::new();
            for part in parts.iter() { out.extend_from_slice(part.borrow()); }
            out
        }
    }
}

pub mod array {
    impl<T: Clone, const N: usize> Clone for [T; N] {
        #[intrinsic = "array_clone"]
        fn clone(&self) -> [T; N];
    }
    impl<T: Copy, const N: usize> Copy for [T; N] {}
    impl<T, const N: usize> crate::borrow::Borrow<[T]> for [T; N] {
        fn borrow(&self) -> &[T] { &self[..] }
    }
    impl<T: Default, const N: usize> Default for [T; N] {
        #[intrinsic = "array_default"]
        fn default() -> [T; N];
    }
    impl<T, const N: usize> IntoIterator for [T; N] {
        type Item = T;
        type IntoIter = crate::iter::VecIter<T>;
        #[intrinsic = "vec_into_iter"]
        fn into_iter(self) -> crate::iter::VecIter<T>;
    }
    impl<'a, T, const N: usize> IntoIterator for &'a [T; N] {
        type Item = &'a T;
        type IntoIter = crate::slice::Iter<'a, T>;
        #[intrinsic = "slice_iter"]
        fn into_iter(self) -> crate::slice::Iter<'a, T>;
    }
    impl<'a, T, const N: usize> IntoIterator for &'a mut [T; N] {
        type Item = &'a mut T;
        type IntoIter = crate::slice::IterMut<'a, T>;
        #[intrinsic = "slice_iter_mut"]
        fn into_iter(self) -> crate::slice::IterMut<'a, T>;
    }
    impl<T: PartialEq, const N: usize> PartialEq for [T; N] {
        fn eq(&self, other: &[T; N]) -> bool { self[..] == other[..] }
    }
    impl<T: Eq, const N: usize> Eq for [T; N] {}
    impl<T, const N: usize> [T; N] {
        pub fn map<U, F: FnMut(T) -> U>(self, f: F) -> [U; N] {
            let mut f = f;
            let mut out = crate::vec::Vec::new();
            for x in self { out.push(f(x)); }
            crate::array::from_vec(out)
        }
        pub fn as_slice(&self) -> &[T] { &self[..] }
    }
    #[intrinsic = "identity"]
    pub fn from_vec<T, const N: usize>(v: crate::vec::Vec<T>) -> [T; N];
}

pub mod vec {
    use crate::iter::VecIter;
    use crate::slice::SliceRange;

    #[lang = "vec"]
    #[repr_kind = "vec"]
    pub struct Vec<T> { inner: crate::marker::PhantomData<T> }
    pub type IntoIter<T> = VecIter<T>;

    impl<T> Vec<T> {
        #[intrinsic = "vec_new"]
        pub fn new() -> Vec<T>;
        #[intrinsic = "vec_new"]
        pub fn with_capacity(capacity: usize) -> Vec<T>;
        #[intrinsic = "vec_push"]
        pub fn push(&mut self, value: T);
        #[intrinsic = "vec_pop"]
        pub fn pop(&mut self) -> Option<T>;
        #[intrinsic = "slice_len"]
        pub fn len(&self) -> usize;
        pub fn is_empty(&self) -> bool { self.len() == 0 }
        #[intrinsic = "slice_len"]
        pub fn capacity(&self) -> usize;
        pub fn reserve(&mut self, additional: usize) {}
        pub fn reserve_exact(&mut self, additional: usize) {}
        pub fn shrink_to_fit(&mut self) {}
        #[intrinsic = "vec_insert"]
        pub fn insert(&mut self, index: usize, element: T);
        #[intrinsic = "vec_remove"]
        pub fn remove(&mut self, index: usize) -> T;
        #[intrinsic = "vec_swap_remove"]
        pub fn swap_remove(&mut self, index: usize) -> T;
        #[intrinsic = "vec_truncate"]
        pub fn truncate(&mut self, len: usize);
        #[intrinsic = "vec_clear"]
        pub fn clear(&mut self);
        #[intrinsic = "vec_as_slice"]
        pub fn as_slice(&self) -> &[T];
        #[intrinsic = "vec_as_slice"]
        pub fn as_mut_slice(&mut self) -> &mut [T];
        pub fn extend_from_slice(&mut self, other: &[T]) where T: Clone {
            for x in other.iter() { self.push(x.clone()); }
        }
        #[intrinsic = "vec_append"]
        pub fn append(&mut self, other: &mut Vec<T>);
        #[intrinsic = "vec_split_off"]
        pub fn split_off(&mut self, at: usize) -> Vec<T>;
        #[intrinsic = "vec_drain"]
        pub fn drain<R: SliceRange>(&mut self, range: R) -> VecIter<T>;
        #[intrinsic = "vec_retain"]
        pub fn retain<F: FnMut(&T) -> bool>(&mut self, f: F);
        #[intrinsic = "vec_retain_mut"]
        pub fn retain_mut<F: FnMut(&mut T) -> bool>(&mut self, f: F);
        pub fn dedup(&mut self) where T: PartialEq { self.dedup_by(|a, b| a == b) }
        #[intrinsic = "vec_dedup_by"]
        pub fn dedup_by<F: FnMut(&mut T, &mut T) -> bool>(&mut self, same_bucket: F);
        pub fn dedup_by_key<K: PartialEq, F: FnMut(&mut T) -> K>(&mut self, key: F) {
            let mut key = key;
            self.dedup_by(|a, b| key(a) == key(b))
        }
        pub fn resize(&mut self, new_len: usize, value: T) where T: Clone {
            if new_len < self.len() {
                self.truncate(new_len);
            } else {
                while self.len() < new_len { self.push(value.clone()); }
            }
        }
        pub fn resize_with<F: FnMut() -> T>(&mut self, new_len: usize, f: F) {
            let mut f = f;
            if new_len < self.len() {
                self.truncate(new_len);
            } else {
                while self.len() < new_len { self.push(f()); }
            }
        }
        #[intrinsic = "identity"]
        pub fn into_boxed_slice(self) -> crate::boxed::Box<[T]>;
    }
    impl<T> crate::ops::Deref for Vec<T> {
        type Target = [T];
        #[intrinsic = "vec_as_slice"]
        fn deref(&self) -> &[T];
    }
    impl<T> crate::ops::DerefMut for Vec<T> {
        #[intrinsic = "vec_as_slice"]
        fn deref_mut(&mut self) -> &mut [T];
    }
    impl<T> crate::ops::Index<usize> for Vec<T> {
        type Output = T;
        #[intrinsic = "slice_index"]
        fn index(&self, index: usize) -> &T;
    }
    impl<T> crate::ops::IndexMut<usize> for Vec<T> {
        #[intrinsic = "slice_index_mut"]
        fn index_mut(&mut self, index: usize) -> &mut T;
    }
    impl<T, R: SliceRange> crate::ops::Index<R> for Vec<T> {
        type Output = [T];
        #[intrinsic = "slice_index_range"]
        fn index(&self, index: R) -> &[T];
    }
    impl<T, R: SliceRange> crate::ops::IndexMut<R> for Vec<T> {
        #[intrinsic = "slice_index_range"]
        fn index_mut(&mut self, index: R) -> &mut [T];
    }
    impl<T: Clone> Clone for Vec<T> {
        fn clone(&self) -> Vec<T> {
            let mut v = Vec::with_capacity(self.len());
            for x in self.iter() { v.push(x.clone()); }
            v
        }
    }
    impl<T> Default for Vec<T> {
        #[intrinsic = "vec_new"]
        fn default() -> Vec<T>;
    }
    impl<T: PartialEq> PartialEq for Vec<T> {
        fn eq(&self, other: &Vec<T>) -> bool { self[..] == other[..] }
    }
    impl<T: PartialEq> PartialEq<[T]> for Vec<T> {
        fn eq(&self, other: &[T]) -> bool { self[..] == *other }
    }
    impl<'a, T: PartialEq> PartialEq<&'a [T]> for Vec<T> {
        fn eq(&self, other: &&'a [T]) -> bool { self[..] == **other }
    }
    impl<T: PartialEq, const N: usize> PartialEq<[T; N]> for Vec<T> {
        fn eq(&self, other: &[T; N]) -> bool { self[..] == other[..] }
    }
    impl<'a, T: PartialEq, const N: usize> PartialEq<&'a [T; N]> for Vec<T> {
        fn eq(&self, other: &&'a [T; N]) -> bool { self[..] == other[..] }
    }
    impl<T: Eq> Eq for Vec<T> {}
    impl<T: PartialOrd> PartialOrd for Vec<T> {
        fn partial_cmp(&self, other: &Vec<T>) -> Option<crate::cmp::Ordering> { self[..].partial_cmp(&other[..]) }
    }
    impl<T: Ord> Ord for Vec<T> {
        fn cmp(&self, other: &Vec<T>) -> crate::cmp::Ordering { self[..].cmp(&other[..]) }
    }
    impl<T: crate::hash::Hash> crate::hash::Hash for Vec<T> {}
    impl<T: crate::fmt::Debug> crate::fmt::Debug for Vec<T> {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { self[..].fmt(f) }
    }
    impl<T> IntoIterator for Vec<T> {
        type Item = T;
        type IntoIter = VecIter<T>;
        #[intrinsic = "vec_into_iter"]
        fn into_iter(self) -> VecIter<T>;
    }
    impl<'a, T> IntoIterator for &'a Vec<T> {
        type Item = &'a T;
        type IntoIter = crate::slice::Iter<'a, T>;
        #[intrinsic = "slice_iter"]
        fn into_iter(self) -> crate::slice::Iter<'a, T>;
    }
    impl<'a, T> IntoIterator for &'a mut Vec<T> {
        type Item = &'a mut T;
        type IntoIter = crate::slice::IterMut<'a, T>;
        #[intrinsic = "slice_iter_mut"]
        fn into_iter(self) -> crate::slice::IterMut<'a, T>;
    }
    impl<T> FromIterator<T> for Vec<T> {
        fn from_iter<I: IntoIterator<Item = T>>(iter: I) -> Vec<T> {
            let mut v = Vec::new();
            for x in iter { v.push(x); }
            v
        }
    }
    impl<T> Extend<T> for Vec<T> {
        fn extend<I: IntoIterator<Item = T>>(&mut self, iter: I) { for x in iter { self.push(x); } }
    }
    impl<'a, T: Copy + 'a> Extend<&'a T> for Vec<T> {
        fn extend<I: IntoIterator<Item = &'a T>>(&mut self, iter: I) { for x in iter { self.push(*x); } }
    }
    impl<T: Clone> From<&[T]> for Vec<T> {
        fn from(s: &[T]) -> Vec<T> { s.to_vec() }
    }
    impl<T: Clone> From<&mut [T]> for Vec<T> {
        fn from(s: &mut [T]) -> Vec<T> { s.to_vec() }
    }
    impl<T, const N: usize> From<[T; N]> for Vec<T> {
        #[intrinsic = "identity"]
        fn from(s: [T; N]) -> Vec<T>;
    }
    impl From<&str> for Vec<u8> {
        #[intrinsic = "str_bytes_vec"]
        fn from(s: &str) -> Vec<u8>;
    }
    impl From<String> for Vec<u8> {
        #[intrinsic = "str_bytes_vec"]
        fn from(s: String) -> Vec<u8>;
    }
    impl<T> AsRef<[T]> for Vec<T> {
        #[intrinsic = "vec_as_slice"]
        fn as_ref(&self) -> &[T];
    }
    impl<T> AsMut<[T]> for Vec<T> {
        #[intrinsic = "vec_as_slice"]
        fn as_mut(&mut self) -> &mut [T];
    }
    impl<T> crate::borrow::Borrow<[T]> for Vec<T> {
        #[intrinsic = "vec_as_slice"]
        fn borrow(&self) -> &[T];
    }
}

pub mod boxed {
    #[lang = "box"]
    #[repr_kind = "box"]
    pub struct Box<T: ?Sized> { inner: crate::marker::PhantomData<T> }
    impl<T> Box<T> {
        #[intrinsic = "identity"]
        pub fn new(x: T) -> Box<T>;
        #[intrinsic = "identity"]
        pub fn into_inner(b: Box<T>) -> T;
        #[intrinsic = "identity"]
        pub fn leak(b: Box<T>) -> &'static mut T;
    }
    impl<T: ?Sized> crate::ops::Deref for Box<T> {
        type Target = T;
        #[intrinsic = "identity"]
        fn deref(&self) -> &T;
    }
    impl<T: ?Sized> crate::ops::DerefMut for Box<T> {
        #[intrinsic = "identity"]
        fn deref_mut(&mut self) -> &mut T;
    }
    impl<T: ?Sized> AsRef<T> for Box<T> {
        #[intrinsic = "identity"]
        fn as_ref(&self) -> &T;
    }
    impl<T: ?Sized> AsMut<T> for Box<T> {
        #[intrinsic = "identity"]
        fn as_mut(&mut self) -> &mut T;
    }
    impl<T: Clone> Clone for Box<T> {
        fn clone(&self) -> Box<T> { Box::new((**self).clone()) }
    }
    impl<T: Default> Default for Box<T> {
        fn default() -> Box<T> { Box::new(T::default()) }
    }
    impl<T: ?Sized + PartialEq> PartialEq for Box<T> {
        fn eq(&self, other: &Box<T>) -> bool { PartialEq::eq(&**self, &**other) }
    }
    impl<T: ?Sized + Eq> Eq for Box<T> {}
    impl<T: ?Sized + PartialOrd> PartialOrd for Box<T> {
        fn partial_cmp(&self, other: &Box<T>) -> Option<crate::cmp::Ordering> { PartialOrd::partial_cmp(&**self, &**other) }
    }
    impl<T: ?Sized + Ord> Ord for Box<T> {
        fn cmp(&self, other: &Box<T>) -> crate::cmp::Ordering { Ord::cmp(&**self, &**other) }
    }
    impl<T: ?Sized + crate::fmt::Display> crate::fmt::Display for Box<T> {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { crate::fmt::Display::fmt(&**self, f) }
    }
    impl<T: ?Sized + crate::fmt::Debug> crate::fmt::Debug for Box<T> {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { crate::fmt::Debug::fmt(&**self, f) }
    }
    impl<T: ?Sized + crate::hash::Hash> crate::hash::Hash for Box<T> {}
    impl<T> From<T> for Box<T> {
        #[intrinsic = "identity"]
        fn from(t: T) -> Box<T>;
    }
    impl From<&str> for Box<str> {
        #[intrinsic = "identity"]
        fn from(t: &str) -> Box<str>;
    }
    impl<I: Iterator + ?Sized> Iterator for Box<I> {
        type Item = I::Item;
        fn next(&mut self) -> Option<I::Item> { (**self).next() }
    }
    impl<E: crate::error::Error> From<E> for Box<dyn crate::error::Error> {
        #[intrinsic = "box_dyn_error"]
        fn from(err: E) -> Box<dyn crate::error::Error>;
    }
    impl From<&str> for Box<dyn crate::error::Error> {
        #[intrinsic = "box_dyn_error_str"]
        fn from(err: &str) -> Box<dyn crate::error::Error>;
    }
    impl From<String> for Box<dyn crate::error::Error> {
        #[intrinsic = "box_dyn_error_str"]
        fn from(err: String) -> Box<dyn crate::error::Error>;
    }
}

pub mod rc {
    #[lang = "rc"]
    #[repr_kind = "rc"]
    pub struct Rc<T: ?Sized> { inner: crate::marker::PhantomData<T> }
    #[repr_kind = "weak"]
    pub struct Weak<T: ?Sized> { inner: crate::marker::PhantomData<T> }
    impl<T> Rc<T> {
        #[intrinsic = "rc_new"]
        pub fn new(value: T) -> Rc<T>;
        #[intrinsic = "rc_strong_count"]
        pub fn strong_count(this: &Rc<T>) -> usize;
        #[intrinsic = "rc_weak_count"]
        pub fn weak_count(this: &Rc<T>) -> usize;
        #[intrinsic = "rc_ptr_eq"]
        pub fn ptr_eq(this: &Rc<T>, other: &Rc<T>) -> bool;
        #[intrinsic = "rc_downgrade"]
        pub fn downgrade(this: &Rc<T>) -> Weak<T>;
        #[intrinsic = "rc_try_unwrap"]
        pub fn try_unwrap(this: Rc<T>) -> Result<T, Rc<T>>;
        pub fn unwrap_or_clone(this: Rc<T>) -> T where T: Clone { (*this).clone() }
        #[intrinsic = "rc_get_mut"]
        pub fn get_mut(this: &mut Rc<T>) -> Option<&mut T>;
        #[intrinsic = "rc_make_mut"]
        pub fn make_mut(this: &mut Rc<T>) -> &mut T where T: Clone;
    }
    impl<T: ?Sized> Clone for Rc<T> {
        #[intrinsic = "rc_clone"]
        fn clone(&self) -> Rc<T>;
    }
    impl<T: ?Sized> crate::ops::Deref for Rc<T> {
        type Target = T;
        #[intrinsic = "rc_deref"]
        fn deref(&self) -> &T;
    }
    impl<T: ?Sized> Drop for Rc<T> {
        #[intrinsic = "rc_drop"]
        fn drop(&mut self);
    }
    impl<T: ?Sized + crate::fmt::Display> crate::fmt::Display for Rc<T> {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { crate::fmt::Display::fmt(&**self, f) }
    }
    impl<T: ?Sized + crate::fmt::Debug> crate::fmt::Debug for Rc<T> {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { crate::fmt::Debug::fmt(&**self, f) }
    }
    impl<T: ?Sized + PartialEq> PartialEq for Rc<T> {
        fn eq(&self, other: &Rc<T>) -> bool { PartialEq::eq(&**self, &**other) }
    }
    impl<T: ?Sized + Eq> Eq for Rc<T> {}
    impl<T: ?Sized + PartialOrd> PartialOrd for Rc<T> {
        fn partial_cmp(&self, other: &Rc<T>) -> Option<crate::cmp::Ordering> { PartialOrd::partial_cmp(&**self, &**other) }
    }
    impl<T: ?Sized + Ord> Ord for Rc<T> {
        fn cmp(&self, other: &Rc<T>) -> crate::cmp::Ordering { Ord::cmp(&**self, &**other) }
    }
    impl<T: Default> Default for Rc<T> {
        fn default() -> Rc<T> { Rc::new(T::default()) }
    }
    impl<T> From<T> for Rc<T> {
        fn from(t: T) -> Rc<T> { Rc::new(t) }
    }
    impl<T: ?Sized> Weak<T> {
        #[intrinsic = "weak_new"]
        pub fn new() -> Weak<T>;
        #[intrinsic = "weak_upgrade"]
        pub fn upgrade(&self) -> Option<Rc<T>>;
        #[intrinsic = "weak_strong_count"]
        pub fn strong_count(&self) -> usize;
    }
    impl<T: ?Sized> Clone for Weak<T> {
        #[intrinsic = "weak_clone"]
        fn clone(&self) -> Weak<T>;
    }
    impl<T: ?Sized> crate::fmt::Debug for Weak<T> {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { f.write_str("(Weak)") }
    }
}

pub mod cell {
    #[lang = "refcell"]
    #[repr_kind = "refcell"]
    pub struct RefCell<T: ?Sized> { inner: crate::marker::PhantomData<T> }
    #[lang = "cell_ref"]
    #[repr_kind = "ref"]
    pub struct Ref<'b, T: ?Sized> { inner: crate::marker::PhantomData<T> }
    #[lang = "cell_ref_mut"]
    #[repr_kind = "ref_mut"]
    pub struct RefMut<'b, T: ?Sized> { inner: crate::marker::PhantomData<T> }
    #[lang = "cell"]
    #[repr_kind = "cell"]
    pub struct Cell<T: ?Sized> { inner: crate::marker::PhantomData<T> }

    #[derive(Debug)]
    pub struct BorrowError;
    #[derive(Debug)]
    pub struct BorrowMutError;

    impl<T> RefCell<T> {
        #[intrinsic = "cell_new"]
        pub fn new(value: T) -> RefCell<T>;
        #[intrinsic = "cell_borrow"]
        pub fn borrow(&self) -> Ref<'_, T>;
        #[intrinsic = "cell_borrow_mut"]
        pub fn borrow_mut(&self) -> RefMut<'_, T>;
        pub fn try_borrow(&self) -> Result<Ref<'_, T>, BorrowError> { Ok(self.borrow()) }
        pub fn try_borrow_mut(&self) -> Result<RefMut<'_, T>, BorrowMutError> { Ok(self.borrow_mut()) }
        #[intrinsic = "cell_into_inner"]
        pub fn into_inner(self) -> T;
        #[intrinsic = "cell_replace"]
        pub fn replace(&self, t: T) -> T;
        pub fn replace_with<F: FnOnce(&mut T) -> T>(&self, f: F) -> T {
            let mut b = self.borrow_mut();
            let new = f(&mut *b);
            crate::mem::replace(&mut *b, new)
        }
        pub fn take(&self) -> T where T: Default { self.replace(T::default()) }
        #[intrinsic = "cell_borrow_mut"]
        pub fn get_mut(&mut self) -> &mut T;
        pub fn swap(&self, other: &RefCell<T>) { crate::mem::swap(&mut *self.borrow_mut(), &mut *other.borrow_mut()) }
    }
    impl<T: Clone> Clone for RefCell<T> {
        fn clone(&self) -> RefCell<T> { RefCell::new(self.borrow().clone()) }
    }
    impl<T: Default> Default for RefCell<T> {
        fn default() -> RefCell<T> { RefCell::new(T::default()) }
    }
    impl<T: crate::fmt::Debug> crate::fmt::Debug for RefCell<T> {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result {
            f.write_str("RefCell { value: ");
            crate::fmt::Debug::fmt(&*self.borrow(), f);
            f.write_str(" }")
        }
    }
    impl<T: PartialEq> PartialEq for RefCell<T> {
        fn eq(&self, other: &RefCell<T>) -> bool { *self.borrow() == *other.borrow() }
    }
    impl<'b, T: ?Sized> crate::ops::Deref for Ref<'b, T> {
        type Target = T;
        #[intrinsic = "identity"]
        fn deref(&self) -> &T;
    }
    impl<'b, T: ?Sized> crate::ops::Deref for RefMut<'b, T> {
        type Target = T;
        #[intrinsic = "ref_mut_deref"]
        fn deref(&self) -> &T;
    }
    impl<'b, T: ?Sized> crate::ops::DerefMut for RefMut<'b, T> {
        #[intrinsic = "identity"]
        fn deref_mut(&mut self) -> &mut T;
    }
    impl<'b, T: ?Sized + crate::fmt::Display> crate::fmt::Display for Ref<'b, T> {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { crate::fmt::Display::fmt(&**self, f) }
    }
    impl<'b, T: ?Sized + crate::fmt::Debug> crate::fmt::Debug for Ref<'b, T> {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { crate::fmt::Debug::fmt(&**self, f) }
    }
    impl<'b, T: ?Sized + crate::fmt::Debug> crate::fmt::Debug for RefMut<'b, T> {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result { crate::fmt::Debug::fmt(&**self, f) }
    }
    impl<T: Copy> Cell<T> {
        #[intrinsic = "cell_new"]
        pub fn new(value: T) -> Cell<T>;
        #[intrinsic = "cell_get"]
        pub fn get(&self) -> T;
        #[intrinsic = "cell_set"]
        pub fn set(&self, val: T);
        #[intrinsic = "cell_replace"]
        pub fn replace(&self, val: T) -> T;
        #[intrinsic = "cell_into_inner"]
        pub fn into_inner(self) -> T;
        pub fn take(&self) -> T where T: Default { self.replace(T::default()) }
        pub fn update<F: FnOnce(T) -> T>(&self, f: F) { let v = f(self.get()); self.set(v); }
    }
    impl<T: Copy + crate::fmt::Debug> crate::fmt::Debug for Cell<T> {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result {
            f.write_str("Cell { value: ");
            crate::fmt::Debug::fmt(&self.get(), f);
            f.write_str(" }")
        }
    }
    impl<T: Copy> Clone for Cell<T> {
        fn clone(&self) -> Cell<T> { Cell::new(self.get()) }
    }
    impl<T: Copy + Default> Default for Cell<T> {
        fn default() -> Cell<T> { Cell::new(T::default()) }
    }
}

pub mod collections {
    use crate::iter::VecIter;
    use crate::vec::Vec;

    pub mod hash_map {
        pub use super::HashMap;
        pub use super::Entry;
        pub type Iter<'a, K, V> = crate::iter::VecIter<(&'a K, &'a V)>;
        pub type IterMut<'a, K, V> = crate::iter::VecIter<(&'a K, &'a mut V)>;
        pub type Keys<'a, K> = crate::iter::VecIter<&'a K>;
        pub type Values<'a, V> = crate::iter::VecIter<&'a V>;
        pub type IntoIter<K, V> = crate::iter::VecIter<(K, V)>;
    }
    pub mod hash_set {
        pub use super::HashSet;
        pub type Iter<'a, T> = crate::iter::VecIter<&'a T>;
        pub type IntoIter<T> = crate::iter::VecIter<T>;
    }
    pub mod btree_map {
        pub use super::BTreeMap;
        pub use super::Entry;
    }
    pub mod btree_set {
        pub use super::BTreeSet;
    }
    pub mod vec_deque {
        pub use super::VecDeque;
    }
    pub mod binary_heap {
        pub use super::BinaryHeap;
    }

    #[lang = "hashmap"]
    #[repr_kind = "hashmap"]
    pub struct HashMap<K, V> { inner: crate::marker::PhantomData<(K, V)> }

    pub enum Entry<'a, K, V> {
        Occupied(OccupiedEntry<'a, K, V>),
        Vacant(VacantEntry<'a, K, V>),
    }
    pub struct OccupiedEntry<'a, K, V> { map: &'a mut HashMap<K, V>, key: K }
    pub struct VacantEntry<'a, K, V> { map: &'a mut HashMap<K, V>, key: K }

    impl<K, V> HashMap<K, V> {
        #[intrinsic = "map_new"]
        pub fn new() -> HashMap<K, V>;
        #[intrinsic = "map_new"]
        pub fn with_capacity(capacity: usize) -> HashMap<K, V>;
        #[intrinsic = "map_len"]
        pub fn len(&self) -> usize;
        pub fn is_empty(&self) -> bool { self.len() == 0 }
        #[intrinsic = "map_insert"]
        pub fn insert(&mut self, k: K, v: V) -> Option<V>;
        #[intrinsic = "map_get"]
        pub fn get<Q: ?Sized>(&self, k: &Q) -> Option<&V> where K: crate::borrow::Borrow<Q>;
        #[intrinsic = "map_get_mut"]
        pub fn get_mut<Q: ?Sized>(&mut self, k: &Q) -> Option<&mut V> where K: crate::borrow::Borrow<Q>;
        #[intrinsic = "map_get_key_value"]
        pub fn get_key_value<Q: ?Sized>(&self, k: &Q) -> Option<(&K, &V)> where K: crate::borrow::Borrow<Q>;
        #[intrinsic = "map_contains_key"]
        pub fn contains_key<Q: ?Sized>(&self, k: &Q) -> bool where K: crate::borrow::Borrow<Q>;
        #[intrinsic = "map_remove"]
        pub fn remove<Q: ?Sized>(&mut self, k: &Q) -> Option<V> where K: crate::borrow::Borrow<Q>;
        #[intrinsic = "map_remove_entry"]
        pub fn remove_entry<Q: ?Sized>(&mut self, k: &Q) -> Option<(K, V)> where K: crate::borrow::Borrow<Q>;
        #[intrinsic = "map_clear"]
        pub fn clear(&mut self);
        #[intrinsic = "map_iter"]
        pub fn iter(&self) -> VecIter<(&K, &V)>;
        #[intrinsic = "map_iter_mut"]
        pub fn iter_mut(&mut self) -> VecIter<(&K, &mut V)>;
        #[intrinsic = "map_keys"]
        pub fn keys(&self) -> VecIter<&K>;
        #[intrinsic = "map_values"]
        pub fn values(&self) -> VecIter<&V>;
        #[intrinsic = "map_values_mut"]
        pub fn values_mut(&mut self) -> VecIter<&mut V>;
        #[intrinsic = "map_into_keys"]
        pub fn into_keys(self) -> VecIter<K>;
        #[intrinsic = "map_into_values"]
        pub fn into_values(self) -> VecIter<V>;
        #[intrinsic = "map_drain"]
        pub fn drain(&mut self) -> VecIter<(K, V)>;
        #[intrinsic = "map_retain"]
        pub fn retain<F: FnMut(&K, &mut V) -> bool>(&mut self, f: F);
        pub fn entry(&mut self, key: K) -> Entry<'_, K, V> {
            if self.contains_key(&key) {
                Entry::Occupied(OccupiedEntry { map: self, key })
            } else {
                Entry::Vacant(VacantEntry { map: self, key })
            }
        }
        pub fn reserve(&mut self, additional: usize) {}
        pub fn shrink_to_fit(&mut self) {}
        pub fn capacity(&self) -> usize { self.len() }
    }
    impl<'a, K, V> Entry<'a, K, V> {
        pub fn or_insert(self, default: V) -> &'a mut V {
            match self {
                Entry::Occupied(e) => e.into_mut(),
                Entry::Vacant(e) => e.insert(default),
            }
        }
        pub fn or_insert_with<F: FnOnce() -> V>(self, default: F) -> &'a mut V {
            match self {
                Entry::Occupied(e) => e.into_mut(),
                Entry::Vacant(e) => e.insert(default()),
            }
        }
        pub fn or_insert_with_key<F: FnOnce(&K) -> V>(self, default: F) -> &'a mut V {
            match self {
                Entry::Occupied(e) => e.into_mut(),
                Entry::Vacant(e) => { let v = default(&e.key); e.insert(v) }
            }
        }
        pub fn or_default(self) -> &'a mut V where V: Default {
            match self {
                Entry::Occupied(e) => e.into_mut(),
                Entry::Vacant(e) => e.insert(V::default()),
            }
        }
        pub fn and_modify<F: FnOnce(&mut V)>(self, f: F) -> Entry<'a, K, V> {
            match self {
                Entry::Occupied(e) => { f(e.map.get_mut(&e.key).unwrap()); Entry::Occupied(e) }
                Entry::Vacant(e) => Entry::Vacant(e),
            }
        }
        pub fn key(&self) -> &K {
            match self { Entry::Occupied(e) => &e.key, Entry::Vacant(e) => &e.key }
        }
    }
    impl<'a, K, V> OccupiedEntry<'a, K, V> {
        pub fn get(&self) -> &V { self.map.get(&self.key).unwrap() }
        pub fn get_mut(&mut self) -> &mut V { self.map.get_mut(&self.key).unwrap() }
        pub fn into_mut(self) -> &'a mut V { self.map.get_mut(&self.key).unwrap() }
        pub fn insert(&mut self, value: V) -> V { self.map.insert_back(&self.key, value) }
        pub fn remove(self) -> V { self.map.remove(&self.key).unwrap() }
        pub fn key(&self) -> &K { &self.key }
    }
    impl<'a, K, V> VacantEntry<'a, K, V> {
        pub fn insert(self, value: V) -> &'a mut V {
            let map = self.map;
            map.insert_get_mut(self.key, value)
        }
        pub fn key(&self) -> &K { &self.key }
        pub fn into_key(self) -> K { self.key }
    }
    impl<K, V> HashMap<K, V> {
        #[intrinsic = "map_insert_get_mut"]
        fn insert_get_mut(&mut self, k: K, v: V) -> &mut V;
        #[intrinsic = "map_insert_back"]
        fn insert_back(&mut self, k: &K, v: V) -> V;
    }
    impl<K, V> Default for HashMap<K, V> {
        #[intrinsic = "map_new"]
        fn default() -> HashMap<K, V>;
    }
    impl<K: Clone, V: Clone> Clone for HashMap<K, V> {
        fn clone(&self) -> HashMap<K, V> {
            let mut m = HashMap::new();
            for (k, v) in self.iter() { m.insert(k.clone(), v.clone()); }
            m
        }
    }
    impl<K: crate::fmt::Debug, V: crate::fmt::Debug> crate::fmt::Debug for HashMap<K, V> {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result {
            let mut m = f.debug_map();
            for (k, v) in self.iter() { m.entry(k, v); }
            m.finish()
        }
    }
    impl<K: PartialEq, V: PartialEq> PartialEq for HashMap<K, V> {
        fn eq(&self, other: &HashMap<K, V>) -> bool {
            if self.len() != other.len() { return false; }
            for (k, v) in self.iter() {
                match other.get(k) { Some(w) => if *v != *w { return false; }, None => return false }
            }
            true
        }
    }
    impl<K: Eq, V: Eq> Eq for HashMap<K, V> {}
    impl<'a, K, Q: ?Sized, V> crate::ops::Index<&'a Q> for HashMap<K, V> where K: crate::borrow::Borrow<Q> {
        type Output = V;
        #[intrinsic = "map_index"]
        fn index(&self, key: &'a Q) -> &V;
    }
    impl<K, V> IntoIterator for HashMap<K, V> {
        type Item = (K, V);
        type IntoIter = VecIter<(K, V)>;
        #[intrinsic = "map_into_iter"]
        fn into_iter(self) -> VecIter<(K, V)>;
    }
    impl<'a, K, V> IntoIterator for &'a HashMap<K, V> {
        type Item = (&'a K, &'a V);
        type IntoIter = VecIter<(&'a K, &'a V)>;
        #[intrinsic = "map_iter"]
        fn into_iter(self) -> VecIter<(&'a K, &'a V)>;
    }
    impl<'a, K, V> IntoIterator for &'a mut HashMap<K, V> {
        type Item = (&'a K, &'a mut V);
        type IntoIter = VecIter<(&'a K, &'a mut V)>;
        #[intrinsic = "map_iter_mut"]
        fn into_iter(self) -> VecIter<(&'a K, &'a mut V)>;
    }
    impl<K, V> FromIterator<(K, V)> for HashMap<K, V> {
        fn from_iter<I: IntoIterator<Item = (K, V)>>(iter: I) -> HashMap<K, V> {
            let mut m = HashMap::new();
            for (k, v) in iter { m.insert(k, v); }
            m
        }
    }
    impl<K, V> Extend<(K, V)> for HashMap<K, V> {
        fn extend<I: IntoIterator<Item = (K, V)>>(&mut self, iter: I) { for (k, v) in iter { self.insert(k, v); } }
    }
    impl<K, V, const N: usize> From<[(K, V); N]> for HashMap<K, V> {
        fn from(arr: [(K, V); N]) -> HashMap<K, V> { arr.into_iter().collect() }
    }

    #[lang = "hashset"]
    #[repr_kind = "hashset"]
    pub struct HashSet<T> { inner: crate::marker::PhantomData<T> }
    impl<T> HashSet<T> {
        #[intrinsic = "set_new"]
        pub fn new() -> HashSet<T>;
        #[intrinsic = "set_new"]
        pub fn with_capacity(capacity: usize) -> HashSet<T>;
        #[intrinsic = "set_len"]
        pub fn len(&self) -> usize;
        pub fn is_empty(&self) -> bool { self.len() == 0 }
        #[intrinsic = "set_insert"]
        pub fn insert(&mut self, value: T) -> bool;
        #[intrinsic = "set_contains"]
        pub fn contains<Q: ?Sized>(&self, value: &Q) -> bool where T: crate::borrow::Borrow<Q>;
        #[intrinsic = "set_remove"]
        pub fn remove<Q: ?Sized>(&mut self, value: &Q) -> bool where T: crate::borrow::Borrow<Q>;
        #[intrinsic = "set_take"]
        pub fn take<Q: ?Sized>(&mut self, value: &Q) -> Option<T> where T: crate::borrow::Borrow<Q>;
        #[intrinsic = "set_get"]
        pub fn get<Q: ?Sized>(&self, value: &Q) -> Option<&T> where T: crate::borrow::Borrow<Q>;
        #[intrinsic = "set_clear"]
        pub fn clear(&mut self);
        #[intrinsic = "set_iter"]
        pub fn iter(&self) -> VecIter<&T>;
        #[intrinsic = "set_drain"]
        pub fn drain(&mut self) -> VecIter<T>;
        #[intrinsic = "set_retain"]
        pub fn retain<F: FnMut(&T) -> bool>(&mut self, f: F);
        pub fn union<'a>(&'a self, other: &'a HashSet<T>) -> VecIter<&'a T> {
            let mut out = Vec::new();
            for x in self.iter() { out.push(x); }
            for x in other.iter() { if !self.contains(x) { out.push(x); } }
            out.into_iter()
        }
        pub fn intersection<'a>(&'a self, other: &'a HashSet<T>) -> VecIter<&'a T> {
            let mut out = Vec::new();
            for x in self.iter() { if other.contains(x) { out.push(x); } }
            out.into_iter()
        }
        pub fn difference<'a>(&'a self, other: &'a HashSet<T>) -> VecIter<&'a T> {
            let mut out = Vec::new();
            for x in self.iter() { if !other.contains(x) { out.push(x); } }
            out.into_iter()
        }
        pub fn symmetric_difference<'a>(&'a self, other: &'a HashSet<T>) -> VecIter<&'a T> {
            let mut out = Vec::new();
            for x in self.iter() { if !other.contains(x) { out.push(x); } }
            for x in other.iter() { if !self.contains(x) { out.push(x); } }
            out.into_iter()
        }
        pub fn is_subset(&self, other: &HashSet<T>) -> bool {
            for x in self.iter() { if !other.contains(x) { return false; } }
            true
        }
        pub fn is_superset(&self, other: &HashSet<T>) -> bool { other.is_subset(self) }
        pub fn is_disjoint(&self, other: &HashSet<T>) -> bool {
            for x in self.iter() { if other.contains(x) { return false; } }
            true
        }
        pub fn reserve(&mut self, additional: usize) {}
    }
    impl<T> Default for HashSet<T> {
        #[intrinsic = "set_new"]
        fn default() -> HashSet<T>;
    }
    impl<T: Clone> Clone for HashSet<T> {
        fn clone(&self) -> HashSet<T> {
            let mut s = HashSet::new();
            for x in self.iter() { s.insert(x.clone()); }
            s
        }
    }
    impl<T: crate::fmt::Debug> crate::fmt::Debug for HashSet<T> {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result {
            let mut s = f.debug_set();
            for x in self.iter() { s.entry(x); }
            s.finish()
        }
    }
    impl<T: PartialEq> PartialEq for HashSet<T> {
        fn eq(&self, other: &HashSet<T>) -> bool {
            if self.len() != other.len() { return false; }
            for x in self.iter() { if !other.contains(x) { return false; } }
            true
        }
    }
    impl<T: Eq> Eq for HashSet<T> {}
    impl<T> IntoIterator for HashSet<T> {
        type Item = T;
        type IntoIter = VecIter<T>;
        #[intrinsic = "set_into_iter"]
        fn into_iter(self) -> VecIter<T>;
    }
    impl<'a, T> IntoIterator for &'a HashSet<T> {
        type Item = &'a T;
        type IntoIter = VecIter<&'a T>;
        #[intrinsic = "set_iter"]
        fn into_iter(self) -> VecIter<&'a T>;
    }
    impl<T> FromIterator<T> for HashSet<T> {
        fn from_iter<I: IntoIterator<Item = T>>(iter: I) -> HashSet<T> {
            let mut s = HashSet::new();
            for x in iter { s.insert(x); }
            s
        }
    }
    impl<T> Extend<T> for HashSet<T> {
        fn extend<I: IntoIterator<Item = T>>(&mut self, iter: I) { for x in iter { self.insert(x); } }
    }
    impl<'a, T: Copy + 'a> Extend<&'a T> for HashSet<T> {
        fn extend<I: IntoIterator<Item = &'a T>>(&mut self, iter: I) { for x in iter { self.insert(*x); } }
    }
    impl<T, const N: usize> From<[T; N]> for HashSet<T> {
        fn from(arr: [T; N]) -> HashSet<T> { arr.into_iter().collect() }
    }

    #[lang = "btreemap"]
    #[repr_kind = "btreemap"]
    pub struct BTreeMap<K, V> { inner: crate::marker::PhantomData<(K, V)> }
    impl<K: Ord, V> BTreeMap<K, V> {
        #[intrinsic = "map_new"]
        pub fn new() -> BTreeMap<K, V>;
        #[intrinsic = "map_len"]
        pub fn len(&self) -> usize;
        pub fn is_empty(&self) -> bool { self.len() == 0 }
        #[intrinsic = "map_insert"]
        pub fn insert(&mut self, k: K, v: V) -> Option<V>;
        #[intrinsic = "map_get"]
        pub fn get<Q: ?Sized>(&self, k: &Q) -> Option<&V> where K: crate::borrow::Borrow<Q>;
        #[intrinsic = "map_get_mut"]
        pub fn get_mut<Q: ?Sized>(&mut self, k: &Q) -> Option<&mut V> where K: crate::borrow::Borrow<Q>;
        #[intrinsic = "map_contains_key"]
        pub fn contains_key<Q: ?Sized>(&self, k: &Q) -> bool where K: crate::borrow::Borrow<Q>;
        #[intrinsic = "map_remove"]
        pub fn remove<Q: ?Sized>(&mut self, k: &Q) -> Option<V> where K: crate::borrow::Borrow<Q>;
        #[intrinsic = "map_clear"]
        pub fn clear(&mut self);
        #[intrinsic = "map_iter"]
        pub fn iter(&self) -> VecIter<(&K, &V)>;
        #[intrinsic = "map_iter_mut"]
        pub fn iter_mut(&mut self) -> VecIter<(&K, &mut V)>;
        #[intrinsic = "map_keys"]
        pub fn keys(&self) -> VecIter<&K>;
        #[intrinsic = "map_values"]
        pub fn values(&self) -> VecIter<&V>;
        #[intrinsic = "map_values_mut"]
        pub fn values_mut(&mut self) -> VecIter<&mut V>;
        #[intrinsic = "map_retain"]
        pub fn retain<F: FnMut(&K, &mut V) -> bool>(&mut self, f: F);
        pub fn first_key_value(&self) -> Option<(&K, &V)> { self.iter().next() }
        pub fn last_key_value(&self) -> Option<(&K, &V)> { self.iter().next_back() }
        pub fn pop_first(&mut self) -> Option<(K, V)> where K: Clone {
            let k = self.keys().next()?.clone();
            let v = self.remove(&k)?;
            Some((k, v))
        }
        pub fn pop_last(&mut self) -> Option<(K, V)> where K: Clone {
            let k = self.keys().next_back()?.clone();
            let v = self.remove(&k)?;
            Some((k, v))
        }
        pub fn entry(&mut self, key: K) -> BEntry<'_, K, V> { BEntry { map: self, key } }
        pub fn range<R: crate::ops::RangeBounds<K>>(&self, range: R) -> VecIter<(&K, &V)> {
            let mut out = Vec::new();
            for (k, v) in self.iter() { if range.contains_value(k) { out.push((k, v)); } }
            out.into_iter()
        }
    }
    pub struct BEntry<'a, K, V> { map: &'a mut BTreeMap<K, V>, key: K }
    impl<'a, K: Ord, V> BEntry<'a, K, V> {
        pub fn or_insert(self, default: V) -> &'a mut V {
            let map = self.map;
            if !map.contains_key(&self.key) { return map.insert_get_mut(self.key, default); }
            map.get_mut(&self.key).unwrap()
        }
        pub fn or_insert_with<F: FnOnce() -> V>(self, default: F) -> &'a mut V {
            let map = self.map;
            if !map.contains_key(&self.key) { return map.insert_get_mut(self.key, default()); }
            map.get_mut(&self.key).unwrap()
        }
        pub fn or_default(self) -> &'a mut V where V: Default {
            let map = self.map;
            if !map.contains_key(&self.key) { return map.insert_get_mut(self.key, V::default()); }
            map.get_mut(&self.key).unwrap()
        }
        pub fn and_modify<F: FnOnce(&mut V)>(self, f: F) -> BEntry<'a, K, V> {
            if let Some(v) = self.map.get_mut(&self.key) { f(v); }
            self
        }
    }
    impl<K: Ord, V> BTreeMap<K, V> {
        #[intrinsic = "map_insert_get_mut"]
        fn insert_get_mut(&mut self, k: K, v: V) -> &mut V;
    }
    impl<K: Ord, V> Default for BTreeMap<K, V> {
        #[intrinsic = "map_new"]
        fn default() -> BTreeMap<K, V>;
    }
    impl<K: Ord + Clone, V: Clone> Clone for BTreeMap<K, V> {
        fn clone(&self) -> BTreeMap<K, V> {
            let mut m = BTreeMap::new();
            for (k, v) in self.iter() { m.insert(k.clone(), v.clone()); }
            m
        }
    }
    impl<K: Ord + crate::fmt::Debug, V: crate::fmt::Debug> crate::fmt::Debug for BTreeMap<K, V> {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result {
            let mut m = f.debug_map();
            for (k, v) in self.iter() { m.entry(k, v); }
            m.finish()
        }
    }
    impl<K: Ord + PartialEq, V: PartialEq> PartialEq for BTreeMap<K, V> {
        fn eq(&self, other: &BTreeMap<K, V>) -> bool {
            if self.len() != other.len() { return false; }
            for (k, v) in self.iter() {
                match other.get(k) { Some(w) => if *v != *w { return false; }, None => return false }
            }
            true
        }
    }
    impl<'a, K: Ord, Q: ?Sized, V> crate::ops::Index<&'a Q> for BTreeMap<K, V> where K: crate::borrow::Borrow<Q> {
        type Output = V;
        #[intrinsic = "map_index"]
        fn index(&self, key: &'a Q) -> &V;
    }
    impl<K: Ord, V> IntoIterator for BTreeMap<K, V> {
        type Item = (K, V);
        type IntoIter = VecIter<(K, V)>;
        #[intrinsic = "map_into_iter"]
        fn into_iter(self) -> VecIter<(K, V)>;
    }
    impl<'a, K: Ord, V> IntoIterator for &'a BTreeMap<K, V> {
        type Item = (&'a K, &'a V);
        type IntoIter = VecIter<(&'a K, &'a V)>;
        #[intrinsic = "map_iter"]
        fn into_iter(self) -> VecIter<(&'a K, &'a V)>;
    }
    impl<K: Ord, V> FromIterator<(K, V)> for BTreeMap<K, V> {
        fn from_iter<I: IntoIterator<Item = (K, V)>>(iter: I) -> BTreeMap<K, V> {
            let mut m = BTreeMap::new();
            for (k, v) in iter { m.insert(k, v); }
            m
        }
    }
    impl<K: Ord, V> Extend<(K, V)> for BTreeMap<K, V> {
        fn extend<I: IntoIterator<Item = (K, V)>>(&mut self, iter: I) { for (k, v) in iter { self.insert(k, v); } }
    }
    impl<K: Ord, V, const N: usize> From<[(K, V); N]> for BTreeMap<K, V> {
        fn from(arr: [(K, V); N]) -> BTreeMap<K, V> { arr.into_iter().collect() }
    }

    #[lang = "btreeset"]
    #[repr_kind = "btreeset"]
    pub struct BTreeSet<T> { inner: crate::marker::PhantomData<T> }
    impl<T: Ord> BTreeSet<T> {
        #[intrinsic = "set_new"]
        pub fn new() -> BTreeSet<T>;
        #[intrinsic = "set_len"]
        pub fn len(&self) -> usize;
        pub fn is_empty(&self) -> bool { self.len() == 0 }
        #[intrinsic = "set_insert"]
        pub fn insert(&mut self, value: T) -> bool;
        #[intrinsic = "set_contains"]
        pub fn contains<Q: ?Sized>(&self, value: &Q) -> bool where T: crate::borrow::Borrow<Q>;
        #[intrinsic = "set_remove"]
        pub fn remove<Q: ?Sized>(&mut self, value: &Q) -> bool where T: crate::borrow::Borrow<Q>;
        #[intrinsic = "set_clear"]
        pub fn clear(&mut self);
        #[intrinsic = "set_iter"]
        pub fn iter(&self) -> VecIter<&T>;
        #[intrinsic = "set_retain"]
        pub fn retain<F: FnMut(&T) -> bool>(&mut self, f: F);
        pub fn first(&self) -> Option<&T> { self.iter().next() }
        pub fn last(&self) -> Option<&T> { self.iter().next_back() }
        pub fn pop_first(&mut self) -> Option<T> where T: Clone {
            let x = self.iter().next()?.clone();
            self.remove(&x);
            Some(x)
        }
        pub fn pop_last(&mut self) -> Option<T> where T: Clone {
            let x = self.iter().next_back()?.clone();
            self.remove(&x);
            Some(x)
        }
        pub fn union<'a>(&'a self, other: &'a BTreeSet<T>) -> VecIter<&'a T> {
            let mut out: Vec<&T> = self.iter().collect();
            for x in other.iter() { if !self.contains(x) { out.push(x); } }
            out.sort();
            out.into_iter()
        }
        pub fn intersection<'a>(&'a self, other: &'a BTreeSet<T>) -> VecIter<&'a T> {
            let mut out = Vec::new();
            for x in self.iter() { if other.contains(x) { out.push(x); } }
            out.into_iter()
        }
        pub fn difference<'a>(&'a self, other: &'a BTreeSet<T>) -> VecIter<&'a T> {
            let mut out = Vec::new();
            for x in self.iter() { if !other.contains(x) { out.push(x); } }
            out.into_iter()
        }
        pub fn is_subset(&self, other: &BTreeSet<T>) -> bool {
            for x in self.iter() { if !other.contains(x) { return false; } }
            true
        }
        pub fn range<R: crate::ops::RangeBounds<T>>(&self, range: R) -> VecIter<&T> {
            let mut out = Vec::new();
            for x in self.iter() { if range.contains_value(x) { out.push(x); } }
            out.into_iter()
        }
    }
    impl<T: Ord> Default for BTreeSet<T> {
        #[intrinsic = "set_new"]
        fn default() -> BTreeSet<T>;
    }
    impl<T: Ord + Clone> Clone for BTreeSet<T> {
        fn clone(&self) -> BTreeSet<T> {
            let mut s = BTreeSet::new();
            for x in self.iter() { s.insert(x.clone()); }
            s
        }
    }
    impl<T: Ord + crate::fmt::Debug> crate::fmt::Debug for BTreeSet<T> {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result {
            let mut s = f.debug_set();
            for x in self.iter() { s.entry(x); }
            s.finish()
        }
    }
    impl<T: Ord> IntoIterator for BTreeSet<T> {
        type Item = T;
        type IntoIter = VecIter<T>;
        #[intrinsic = "set_into_iter"]
        fn into_iter(self) -> VecIter<T>;
    }
    impl<'a, T: Ord> IntoIterator for &'a BTreeSet<T> {
        type Item = &'a T;
        type IntoIter = VecIter<&'a T>;
        #[intrinsic = "set_iter"]
        fn into_iter(self) -> VecIter<&'a T>;
    }
    impl<T: Ord> FromIterator<T> for BTreeSet<T> {
        fn from_iter<I: IntoIterator<Item = T>>(iter: I) -> BTreeSet<T> {
            let mut s = BTreeSet::new();
            for x in iter { s.insert(x); }
            s
        }
    }
    impl<T: Ord> Extend<T> for BTreeSet<T> {
        fn extend<I: IntoIterator<Item = T>>(&mut self, iter: I) { for x in iter { self.insert(x); } }
    }
    impl<T: Ord, const N: usize> From<[T; N]> for BTreeSet<T> {
        fn from(arr: [T; N]) -> BTreeSet<T> { arr.into_iter().collect() }
    }

    #[lang = "vecdeque"]
    #[repr_kind = "vecdeque"]
    pub struct VecDeque<T> { inner: crate::marker::PhantomData<T> }
    impl<T> VecDeque<T> {
        #[intrinsic = "deque_new"]
        pub fn new() -> VecDeque<T>;
        #[intrinsic = "deque_new"]
        pub fn with_capacity(capacity: usize) -> VecDeque<T>;
        #[intrinsic = "deque_len"]
        pub fn len(&self) -> usize;
        pub fn is_empty(&self) -> bool { self.len() == 0 }
        #[intrinsic = "deque_push_back"]
        pub fn push_back(&mut self, value: T);
        #[intrinsic = "deque_push_front"]
        pub fn push_front(&mut self, value: T);
        #[intrinsic = "deque_pop_back"]
        pub fn pop_back(&mut self) -> Option<T>;
        #[intrinsic = "deque_pop_front"]
        pub fn pop_front(&mut self) -> Option<T>;
        #[intrinsic = "deque_get"]
        pub fn get(&self, index: usize) -> Option<&T>;
        #[intrinsic = "deque_get_mut"]
        pub fn get_mut(&mut self, index: usize) -> Option<&mut T>;
        pub fn front(&self) -> Option<&T> { self.get(0) }
        pub fn back(&self) -> Option<&T> { if self.is_empty() { None } else { self.get(self.len() - 1) } }
        pub fn front_mut(&mut self) -> Option<&mut T> { self.get_mut(0) }
        pub fn back_mut(&mut self) -> Option<&mut T> { let n = self.len(); if n == 0 { None } else { self.get_mut(n - 1) } }
        #[intrinsic = "deque_clear"]
        pub fn clear(&mut self);
        #[intrinsic = "deque_iter"]
        pub fn iter(&self) -> VecIter<&T>;
        #[intrinsic = "deque_iter_mut"]
        pub fn iter_mut(&mut self) -> VecIter<&mut T>;
        pub fn contains(&self, x: &T) -> bool where T: PartialEq {
            for e in self.iter() { if *e == *x { return true; } }
            false
        }
        #[intrinsic = "deque_insert"]
        pub fn insert(&mut self, index: usize, value: T);
        #[intrinsic = "deque_remove"]
        pub fn remove(&mut self, index: usize) -> Option<T>;
        #[intrinsic = "deque_truncate"]
        pub fn truncate(&mut self, len: usize);
        #[intrinsic = "deque_make_contiguous"]
        pub fn make_contiguous(&mut self) -> &mut [T];
        #[intrinsic = "deque_drain"]
        pub fn drain<R: crate::slice::SliceRange>(&mut self, range: R) -> VecIter<T>;
        pub fn extend_from_slice(&mut self, s: &[T]) where T: Clone { for x in s.iter() { self.push_back(x.clone()); } }
        pub fn rotate_left(&mut self, n: usize) { let mut i = 0; while i < n { if let Some(x) = self.pop_front() { self.push_back(x); } i += 1; } }
        pub fn rotate_right(&mut self, n: usize) { let mut i = 0; while i < n { if let Some(x) = self.pop_back() { self.push_front(x); } i += 1; } }
        #[intrinsic = "deque_swap"]
        pub fn swap(&mut self, i: usize, j: usize);
        pub fn retain<F: FnMut(&T) -> bool>(&mut self, f: F) {
            let mut f = f;
            let n = self.len();
            let mut i = 0;
            while i < n {
                let x = self.pop_front().unwrap();
                if f(&x) { self.push_back(x); }
                i += 1;
            }
        }
    }
    impl<T> crate::ops::Index<usize> for VecDeque<T> {
        type Output = T;
        #[intrinsic = "deque_index"]
        fn index(&self, index: usize) -> &T;
    }
    impl<T> crate::ops::IndexMut<usize> for VecDeque<T> {
        #[intrinsic = "deque_index_mut"]
        fn index_mut(&mut self, index: usize) -> &mut T;
    }
    impl<T> Default for VecDeque<T> {
        #[intrinsic = "deque_new"]
        fn default() -> VecDeque<T>;
    }
    impl<T: Clone> Clone for VecDeque<T> {
        fn clone(&self) -> VecDeque<T> {
            let mut d = VecDeque::new();
            for x in self.iter() { d.push_back(x.clone()); }
            d
        }
    }
    impl<T: crate::fmt::Debug> crate::fmt::Debug for VecDeque<T> {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result {
            let mut l = f.debug_list();
            for x in self.iter() { l.entry(x); }
            l.finish()
        }
    }
    impl<T: PartialEq> PartialEq for VecDeque<T> {
        fn eq(&self, other: &VecDeque<T>) -> bool {
            if self.len() != other.len() { return false; }
            let mut i = 0;
            while i < self.len() { if self[i] != other[i] { return false; } i += 1; }
            true
        }
    }
    impl<T> IntoIterator for VecDeque<T> {
        type Item = T;
        type IntoIter = VecIter<T>;
        #[intrinsic = "deque_into_iter"]
        fn into_iter(self) -> VecIter<T>;
    }
    impl<'a, T> IntoIterator for &'a VecDeque<T> {
        type Item = &'a T;
        type IntoIter = VecIter<&'a T>;
        #[intrinsic = "deque_iter"]
        fn into_iter(self) -> VecIter<&'a T>;
    }
    impl<T> FromIterator<T> for VecDeque<T> {
        fn from_iter<I: IntoIterator<Item = T>>(iter: I) -> VecDeque<T> {
            let mut d = VecDeque::new();
            for x in iter { d.push_back(x); }
            d
        }
    }
    impl<T> Extend<T> for VecDeque<T> {
        fn extend<I: IntoIterator<Item = T>>(&mut self, iter: I) { for x in iter { self.push_back(x); } }
    }
    impl<T> From<Vec<T>> for VecDeque<T> {
        fn from(v: Vec<T>) -> VecDeque<T> { v.into_iter().collect() }
    }
    impl<T, const N: usize> From<[T; N]> for VecDeque<T> {
        fn from(arr: [T; N]) -> VecDeque<T> { arr.into_iter().collect() }
    }

    #[lang = "binaryheap"]
    #[repr_kind = "binaryheap"]
    pub struct BinaryHeap<T> { inner: crate::marker::PhantomData<T> }
    impl<T: Ord> BinaryHeap<T> {
        #[intrinsic = "heap_new"]
        pub fn new() -> BinaryHeap<T>;
        #[intrinsic = "heap_new"]
        pub fn with_capacity(capacity: usize) -> BinaryHeap<T>;
        #[intrinsic = "heap_len"]
        pub fn len(&self) -> usize;
        pub fn is_empty(&self) -> bool { self.len() == 0 }
        #[intrinsic = "heap_push"]
        pub fn push(&mut self, item: T);
        #[intrinsic = "heap_pop"]
        pub fn pop(&mut self) -> Option<T>;
        #[intrinsic = "heap_peek"]
        pub fn peek(&self) -> Option<&T>;
        #[intrinsic = "heap_clear"]
        pub fn clear(&mut self);
        #[intrinsic = "heap_into_vec"]
        pub fn into_vec(self) -> Vec<T>;
        pub fn into_sorted_vec(self) -> Vec<T> { let mut v = self.into_vec(); v.sort(); v }
        #[intrinsic = "heap_iter"]
        pub fn iter(&self) -> VecIter<&T>;
        #[intrinsic = "heap_drain"]
        pub fn drain(&mut self) -> VecIter<T>;
    }
    impl<T: Ord> Default for BinaryHeap<T> {
        #[intrinsic = "heap_new"]
        fn default() -> BinaryHeap<T>;
    }
    impl<T: Ord + Clone> Clone for BinaryHeap<T> {
        fn clone(&self) -> BinaryHeap<T> {
            let mut h = BinaryHeap::new();
            for x in self.iter() { h.push(x.clone()); }
            h
        }
    }
    impl<T: Ord + crate::fmt::Debug> crate::fmt::Debug for BinaryHeap<T> {
        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result {
            let mut l = f.debug_list();
            for x in self.iter() { l.entry(x); }
            l.finish()
        }
    }
    impl<T: Ord> FromIterator<T> for BinaryHeap<T> {
        fn from_iter<I: IntoIterator<Item = T>>(iter: I) -> BinaryHeap<T> {
            let mut h = BinaryHeap::new();
            for x in iter { h.push(x); }
            h
        }
    }
    impl<T: Ord> Extend<T> for BinaryHeap<T> {
        fn extend<I: IntoIterator<Item = T>>(&mut self, iter: I) { for x in iter { self.push(x); } }
    }
    impl<T: Ord> From<Vec<T>> for BinaryHeap<T> {
        fn from(v: Vec<T>) -> BinaryHeap<T> { v.into_iter().collect() }
    }
    impl<T: Ord> IntoIterator for BinaryHeap<T> {
        type Item = T;
        type IntoIter = VecIter<T>;
        #[intrinsic = "heap_into_iter"]
        fn into_iter(self) -> VecIter<T>;
    }
}
