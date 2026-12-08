// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

pub mod iter {
    use crate::cmp::Ordering;

    #[lang = "iterator"]
    pub trait Iterator {
        type Item;
        fn next(&mut self) -> Option<Self::Item>;

        fn size_hint(&self) -> (usize, Option<usize>) { (0, None) }
        fn count(self) -> usize where Self: Sized {
            let mut it = self;
            let mut n = 0;
            while let Some(_) = it.next() { n += 1; }
            n
        }
        fn last(self) -> Option<Self::Item> where Self: Sized {
            let mut it = self;
            let mut last = None;
            while let Some(x) = it.next() { last = Some(x); }
            last
        }
        fn nth(&mut self, n: usize) -> Option<Self::Item> {
            let mut i = 0;
            while let Some(x) = self.next() {
                if i == n { return Some(x); }
                i += 1;
            }
            None
        }
        fn step_by(self, step: usize) -> StepBy<Self> where Self: Sized {
            if step == 0 { crate::panicking::panic_str("assertion failed: step != 0"); }
            StepBy { iter: self, step: step - 1, first: true }
        }
        fn chain<U: IntoIterator<Item = Self::Item>>(self, other: U) -> Chain<Self, U::IntoIter> where Self: Sized {
            Chain { a: Some(self), b: other.into_iter() }
        }
        fn zip<U: IntoIterator>(self, other: U) -> Zip<Self, U::IntoIter> where Self: Sized {
            Zip { a: self, b: other.into_iter() }
        }
        fn map<B, F: FnMut(Self::Item) -> B>(self, f: F) -> Map<Self, F> where Self: Sized { Map { iter: self, f } }
        fn for_each<F: FnMut(Self::Item)>(self, f: F) where Self: Sized {
            let mut it = self;
            let mut f = f;
            while let Some(x) = it.next() { f(x); }
        }
        fn filter<P: FnMut(&Self::Item) -> bool>(self, predicate: P) -> Filter<Self, P> where Self: Sized {
            Filter { iter: self, predicate }
        }
        fn filter_map<B, F: FnMut(Self::Item) -> Option<B>>(self, f: F) -> FilterMap<Self, F> where Self: Sized {
            FilterMap { iter: self, f }
        }
        fn enumerate(self) -> Enumerate<Self> where Self: Sized { Enumerate { iter: self, count: 0 } }
        fn peekable(self) -> Peekable<Self> where Self: Sized { Peekable { iter: self, peeked: None } }
        fn skip_while<P: FnMut(&Self::Item) -> bool>(self, predicate: P) -> SkipWhile<Self, P> where Self: Sized {
            SkipWhile { iter: self, flag: false, predicate }
        }
        fn take_while<P: FnMut(&Self::Item) -> bool>(self, predicate: P) -> TakeWhile<Self, P> where Self: Sized {
            TakeWhile { iter: self, flag: false, predicate }
        }
        fn map_while<B, P: FnMut(Self::Item) -> Option<B>>(self, predicate: P) -> MapWhile<Self, P> where Self: Sized {
            MapWhile { iter: self, predicate, done: false }
        }
        fn skip(self, n: usize) -> Skip<Self> where Self: Sized { Skip { iter: self, n } }
        fn take(self, n: usize) -> Take<Self> where Self: Sized { Take { iter: self, n } }
        fn scan<St, B, F: FnMut(&mut St, Self::Item) -> Option<B>>(self, initial_state: St, f: F) -> Scan<Self, St, F> where Self: Sized {
            Scan { iter: self, f, state: initial_state }
        }
        fn flat_map<U: IntoIterator, F: FnMut(Self::Item) -> U>(self, f: F) -> FlatMap<Self, U::IntoIter, F> where Self: Sized {
            FlatMap { iter: self, f, front: None }
        }
        fn flatten(self) -> Flatten<Self, <Self::Item as IntoIterator>::IntoIter> where Self: Sized, Self::Item: IntoIterator {
            Flatten { iter: self, front: None }
        }
        fn fuse(self) -> Fuse<Self> where Self: Sized { Fuse { iter: Some(self) } }
        fn inspect<F: FnMut(&Self::Item)>(self, f: F) -> Inspect<Self, F> where Self: Sized { Inspect { iter: self, f } }
        fn by_ref(&mut self) -> &mut Self where Self: Sized { self }
        fn collect<B: FromIterator<Self::Item>>(self) -> B where Self: Sized { B::from_iter(self) }
        fn partition<B: Default + Extend<Self::Item>, F: FnMut(&Self::Item) -> bool>(self, f: F) -> (B, B) where Self: Sized {
            let mut left: B = Default::default();
            let mut right: B = Default::default();
            let mut it = self;
            let mut f = f;
            while let Some(x) = it.next() {
                if f(&x) { left.extend(Some(x)); } else { right.extend(Some(x)); }
            }
            (left, right)
        }
        fn fold<B, F: FnMut(B, Self::Item) -> B>(self, init: B, f: F) -> B where Self: Sized {
            let mut it = self;
            let mut f = f;
            let mut acc = init;
            while let Some(x) = it.next() { acc = f(acc, x); }
            acc
        }
        fn try_fold<B, E, F: FnMut(B, Self::Item) -> Result<B, E>>(&mut self, init: B, f: F) -> Result<B, E> where Self: Sized {
            let mut f = f;
            let mut acc = init;
            while let Some(x) = self.next() { acc = f(acc, x)?; }
            Ok(acc)
        }
        fn reduce<F: FnMut(Self::Item, Self::Item) -> Self::Item>(self, f: F) -> Option<Self::Item> where Self: Sized {
            let mut it = self;
            let first = it.next()?;
            Some(it.fold(first, f))
        }
        fn all<F: FnMut(Self::Item) -> bool>(&mut self, f: F) -> bool where Self: Sized {
            let mut f = f;
            while let Some(x) = self.next() { if !f(x) { return false; } }
            true
        }
        fn any<F: FnMut(Self::Item) -> bool>(&mut self, f: F) -> bool where Self: Sized {
            let mut f = f;
            while let Some(x) = self.next() { if f(x) { return true; } }
            false
        }
        fn find<P: FnMut(&Self::Item) -> bool>(&mut self, predicate: P) -> Option<Self::Item> where Self: Sized {
            let mut predicate = predicate;
            while let Some(x) = self.next() { if predicate(&x) { return Some(x); } }
            None
        }
        fn find_map<B, F: FnMut(Self::Item) -> Option<B>>(&mut self, f: F) -> Option<B> where Self: Sized {
            let mut f = f;
            while let Some(x) = self.next() {
                if let Some(y) = f(x) { return Some(y); }
            }
            None
        }
        fn position<P: FnMut(Self::Item) -> bool>(&mut self, predicate: P) -> Option<usize> where Self: Sized {
            let mut predicate = predicate;
            let mut i = 0;
            while let Some(x) = self.next() {
                if predicate(x) { return Some(i); }
                i += 1;
            }
            None
        }
        fn rposition<P: FnMut(Self::Item) -> bool>(&mut self, predicate: P) -> Option<usize> where Self: Sized + DoubleEndedIterator + ExactSizeIterator {
            let mut predicate = predicate;
            let mut i = self.len();
            while let Some(x) = self.next_back() {
                i -= 1;
                if predicate(x) { return Some(i); }
            }
            None
        }
        fn max(self) -> Option<Self::Item> where Self: Sized, Self::Item: Ord {
            self.reduce(|a, b| if b >= a { b } else { a })
        }
        fn min(self) -> Option<Self::Item> where Self: Sized, Self::Item: Ord {
            self.reduce(|a, b| if b < a { b } else { a })
        }
        fn max_by_key<B: Ord, F: FnMut(&Self::Item) -> B>(self, f: F) -> Option<Self::Item> where Self: Sized {
            let mut f = f;
            let mut it = self;
            let mut best = it.next()?;
            let mut best_key = f(&best);
            while let Some(x) = it.next() {
                let k = f(&x);
                if k >= best_key { best = x; best_key = k; }
            }
            Some(best)
        }
        fn max_by<F: FnMut(&Self::Item, &Self::Item) -> Ordering>(self, compare: F) -> Option<Self::Item> where Self: Sized {
            let mut compare = compare;
            self.reduce(|a, b| match compare(&a, &b) { Ordering::Greater => a, _ => b })
        }
        fn min_by_key<B: Ord, F: FnMut(&Self::Item) -> B>(self, f: F) -> Option<Self::Item> where Self: Sized {
            let mut f = f;
            let mut it = self;
            let mut best = it.next()?;
            let mut best_key = f(&best);
            while let Some(x) = it.next() {
                let k = f(&x);
                if k < best_key { best = x; best_key = k; }
            }
            Some(best)
        }
        fn min_by<F: FnMut(&Self::Item, &Self::Item) -> Ordering>(self, compare: F) -> Option<Self::Item> where Self: Sized {
            let mut compare = compare;
            self.reduce(|a, b| match compare(&a, &b) { Ordering::Greater => b, _ => a })
        }
        fn rev(self) -> Rev<Self> where Self: Sized + DoubleEndedIterator { Rev { iter: self } }
        fn unzip<A, B, FromA: Default + Extend<A>, FromB: Default + Extend<B>>(self) -> (FromA, FromB) where Self: Sized + Iterator<Item = (A, B)> {
            let mut a: FromA = Default::default();
            let mut b: FromB = Default::default();
            let mut it = self;
            while let Some((x, y)) = it.next() {
                a.extend(Some(x));
                b.extend(Some(y));
            }
            (a, b)
        }
        fn copied<'a, T: 'a + Copy>(self) -> Copied<Self> where Self: Sized + Iterator<Item = &'a T> { Copied { iter: self } }
        fn cloned<'a, T: 'a + Clone>(self) -> Cloned<Self> where Self: Sized + Iterator<Item = &'a T> { Cloned { iter: self } }
        fn cycle(self) -> Cycle<Self> where Self: Sized + Clone { Cycle { orig: self.clone(), iter: self } }
        fn sum<S: Sum<Self::Item>>(self) -> S where Self: Sized { S::sum(self) }
        fn product<P: Product<Self::Item>>(self) -> P where Self: Sized { P::product(self) }
        fn cmp<I: IntoIterator<Item = Self::Item>>(self, other: I) -> Ordering where Self::Item: Ord, Self: Sized {
            let mut a = self;
            let mut b = other.into_iter();
            loop {
                match (a.next(), b.next()) {
                    (None, None) => return Ordering::Equal,
                    (None, _) => return Ordering::Less,
                    (_, None) => return Ordering::Greater,
                    (Some(x), Some(y)) => match x.cmp(&y) {
                        Ordering::Equal => {}
                        non_eq => return non_eq,
                    },
                }
            }
        }
        fn eq<I: IntoIterator>(self, other: I) -> bool where Self::Item: PartialEq<I::Item>, Self: Sized {
            let mut a = self;
            let mut b = other.into_iter();
            loop {
                match (a.next(), b.next()) {
                    (None, None) => return true,
                    (Some(x), Some(y)) => if x != y { return false; },
                    _ => return false,
                }
            }
        }
        fn is_sorted(self) -> bool where Self: Sized, Self::Item: PartialOrd {
            let mut it = self;
            let mut last = match it.next() { Some(x) => x, None => return true };
            while let Some(x) = it.next() {
                if x < last { return false; }
                last = x;
            }
            true
        }
    }

    pub trait DoubleEndedIterator: Iterator {
        fn next_back(&mut self) -> Option<Self::Item>;
        fn rfind<P: FnMut(&Self::Item) -> bool>(&mut self, predicate: P) -> Option<Self::Item> where Self: Sized {
            let mut predicate = predicate;
            while let Some(x) = self.next_back() { if predicate(&x) { return Some(x); } }
            None
        }
        fn rfold<B, F: FnMut(B, Self::Item) -> B>(self, init: B, f: F) -> B where Self: Sized {
            let mut it = self;
            let mut f = f;
            let mut acc = init;
            while let Some(x) = it.next_back() { acc = f(acc, x); }
            acc
        }
        fn nth_back(&mut self, n: usize) -> Option<Self::Item> {
            let mut i = 0;
            while let Some(x) = self.next_back() {
                if i == n { return Some(x); }
                i += 1;
            }
            None
        }
    }

    pub trait ExactSizeIterator: Iterator {
        fn len(&self) -> usize { self.size_hint().0 }
        fn is_empty(&self) -> bool { self.len() == 0 }
    }

    #[lang = "into_iterator"]
    pub trait IntoIterator {
        type Item;
        type IntoIter: Iterator<Item = Self::Item>;
        fn into_iter(self) -> Self::IntoIter;
    }
    impl<I: Iterator> IntoIterator for I {
        type Item = I::Item;
        type IntoIter = I;
        fn into_iter(self) -> I { self }
    }

    #[lang = "from_iterator"]
    pub trait FromIterator<A>: Sized {
        fn from_iter<T: IntoIterator<Item = A>>(iter: T) -> Self;
    }
    pub trait Extend<A> {
        fn extend<T: IntoIterator<Item = A>>(&mut self, iter: T);
    }
    #[lang = "sum"]
    pub trait Sum<A = Self>: Sized {
        fn sum<I: Iterator<Item = A>>(iter: I) -> Self;
    }
    #[lang = "product"]
    pub trait Product<A = Self>: Sized {
        fn product<I: Iterator<Item = A>>(iter: I) -> Self;
    }

    impl<A, E, V: FromIterator<A>> FromIterator<Result<A, E>> for Result<V, E> {
        fn from_iter<I: IntoIterator<Item = Result<A, E>>>(iter: I) -> Result<V, E> {
            let mut error = None;
            let mut items = crate::vec::Vec::new();
            for x in iter {
                match x {
                    Ok(v) => items.push(v),
                    Err(e) => { error = Some(e); break; }
                }
            }
            match error { Some(e) => Err(e), None => Ok(items.into_iter().collect()) }
        }
    }
    impl<A, V: FromIterator<A>> FromIterator<Option<A>> for Option<V> {
        fn from_iter<I: IntoIterator<Item = Option<A>>>(iter: I) -> Option<V> {
            let mut items = crate::vec::Vec::new();
            for x in iter {
                match x {
                    Some(v) => items.push(v),
                    None => return None,
                }
            }
            Some(items.into_iter().collect())
        }
    }
    impl FromIterator<()> for () {
        fn from_iter<I: IntoIterator<Item = ()>>(iter: I) -> () { for _ in iter {} }
    }
    impl<T: Sum<T>> Sum<Option<T>> for Option<T> {
        fn sum<I: Iterator<Item = Option<T>>>(iter: I) -> Option<T> {
            let mut items = crate::vec::Vec::new();
            for x in iter { match x { Some(v) => items.push(v), None => return None } }
            Some(T::sum(items.into_iter()))
        }
    }
    impl<T: Product<T>> Product<Option<T>> for Option<T> {
        fn product<I: Iterator<Item = Option<T>>>(iter: I) -> Option<T> {
            let mut items = crate::vec::Vec::new();
            for x in iter { match x { Some(v) => items.push(v), None => return None } }
            Some(T::product(items.into_iter()))
        }
    }
    impl<T: Sum<T>, E> Sum<Result<T, E>> for Result<T, E> {
        fn sum<I: Iterator<Item = Result<T, E>>>(iter: I) -> Result<T, E> {
            let mut items = crate::vec::Vec::new();
            for x in iter { match x { Ok(v) => items.push(v), Err(e) => return Err(e) } }
            Ok(T::sum(items.into_iter()))
        }
    }
    impl<T: Product<T>, E> Product<Result<T, E>> for Result<T, E> {
        fn product<I: Iterator<Item = Result<T, E>>>(iter: I) -> Result<T, E> {
            let mut items = crate::vec::Vec::new();
            for x in iter { match x { Ok(v) => items.push(v), Err(e) => return Err(e) } }
            Ok(T::product(items.into_iter()))
        }
    }
    impl<A, B, EA: Default + Extend<A>, EB: Default + Extend<B>> Extend<(A, B)> for (EA, EB) {
        fn extend<T: IntoIterator<Item = (A, B)>>(&mut self, iter: T) {
            for (a, b) in iter {
                self.0.extend(Some(a));
                self.1.extend(Some(b));
            }
        }
    }

    #[derive(Clone)]
    pub struct Map<I, F> { iter: I, f: F }
    impl<B, I: Iterator, F: FnMut(I::Item) -> B> Iterator for Map<I, F> {
        type Item = B;
        fn next(&mut self) -> Option<B> {
            match self.iter.next() { Some(x) => Some((self.f)(x)), None => None }
        }
        fn size_hint(&self) -> (usize, Option<usize>) { self.iter.size_hint() }
    }
    impl<B, I: DoubleEndedIterator, F: FnMut(I::Item) -> B> DoubleEndedIterator for Map<I, F> {
        fn next_back(&mut self) -> Option<B> {
            match self.iter.next_back() { Some(x) => Some((self.f)(x)), None => None }
        }
    }
    impl<B, I: ExactSizeIterator, F: FnMut(I::Item) -> B> ExactSizeIterator for Map<I, F> {}

    #[derive(Clone)]
    pub struct Filter<I, P> { iter: I, predicate: P }
    impl<I: Iterator, P: FnMut(&I::Item) -> bool> Iterator for Filter<I, P> {
        type Item = I::Item;
        fn next(&mut self) -> Option<I::Item> {
            while let Some(x) = self.iter.next() {
                if (self.predicate)(&x) { return Some(x); }
            }
            None
        }
    }
    impl<I: DoubleEndedIterator, P: FnMut(&I::Item) -> bool> DoubleEndedIterator for Filter<I, P> {
        fn next_back(&mut self) -> Option<I::Item> {
            while let Some(x) = self.iter.next_back() {
                if (self.predicate)(&x) { return Some(x); }
            }
            None
        }
    }

    #[derive(Clone)]
    pub struct FilterMap<I, F> { iter: I, f: F }
    impl<B, I: Iterator, F: FnMut(I::Item) -> Option<B>> Iterator for FilterMap<I, F> {
        type Item = B;
        fn next(&mut self) -> Option<B> {
            while let Some(x) = self.iter.next() {
                if let Some(y) = (self.f)(x) { return Some(y); }
            }
            None
        }
    }
    impl<B, I: DoubleEndedIterator, F: FnMut(I::Item) -> Option<B>> DoubleEndedIterator for FilterMap<I, F> {
        fn next_back(&mut self) -> Option<B> {
            while let Some(x) = self.iter.next_back() {
                if let Some(y) = (self.f)(x) { return Some(y); }
            }
            None
        }
    }

    #[derive(Clone)]
    pub struct Enumerate<I> { iter: I, count: usize }
    impl<I: Iterator> Iterator for Enumerate<I> {
        type Item = (usize, I::Item);
        fn next(&mut self) -> Option<(usize, I::Item)> {
            match self.iter.next() {
                Some(x) => { let i = self.count; self.count += 1; Some((i, x)) }
                None => None,
            }
        }
        fn size_hint(&self) -> (usize, Option<usize>) { self.iter.size_hint() }
    }
    impl<I: DoubleEndedIterator + ExactSizeIterator> DoubleEndedIterator for Enumerate<I> {
        fn next_back(&mut self) -> Option<(usize, I::Item)> {
            let len = self.iter.len();
            match self.iter.next_back() { Some(x) => Some((self.count + len - 1, x)), None => None }
        }
    }
    impl<I: ExactSizeIterator> ExactSizeIterator for Enumerate<I> {}

    #[derive(Clone)]
    pub struct Peekable<I: Iterator> { iter: I, peeked: Option<Option<I::Item>> }
    impl<I: Iterator> Iterator for Peekable<I> {
        type Item = I::Item;
        fn next(&mut self) -> Option<I::Item> {
            match self.peeked.take() { Some(v) => v, None => self.iter.next() }
        }
        fn size_hint(&self) -> (usize, Option<usize>) { self.iter.size_hint() }
    }
    impl<I: Iterator> Peekable<I> {
        pub fn peek(&mut self) -> Option<&I::Item> {
            if self.peeked.is_none() { self.peeked = Some(self.iter.next()); }
            match &self.peeked { Some(Some(x)) => Some(x), _ => None }
        }
        pub fn peek_mut(&mut self) -> Option<&mut I::Item> {
            if self.peeked.is_none() { self.peeked = Some(self.iter.next()); }
            match &mut self.peeked { Some(Some(x)) => Some(x), _ => None }
        }
        pub fn next_if<F: FnOnce(&I::Item) -> bool>(&mut self, func: F) -> Option<I::Item> {
            let item = self.next()?;
            if func(&item) { Some(item) } else { self.peeked = Some(Some(item)); None }
        }
        pub fn next_if_eq<T: ?Sized>(&mut self, expected: &T) -> Option<I::Item> where I::Item: PartialEq<T> {
            self.next_if(|next| next == expected)
        }
    }

    #[derive(Clone)]
    pub struct SkipWhile<I, P> { iter: I, flag: bool, predicate: P }
    impl<I: Iterator, P: FnMut(&I::Item) -> bool> Iterator for SkipWhile<I, P> {
        type Item = I::Item;
        fn next(&mut self) -> Option<I::Item> {
            loop {
                let x = self.iter.next()?;
                if self.flag || !(self.predicate)(&x) {
                    self.flag = true;
                    return Some(x);
                }
            }
        }
    }

    #[derive(Clone)]
    pub struct TakeWhile<I, P> { iter: I, flag: bool, predicate: P }
    impl<I: Iterator, P: FnMut(&I::Item) -> bool> Iterator for TakeWhile<I, P> {
        type Item = I::Item;
        fn next(&mut self) -> Option<I::Item> {
            if self.flag { return None; }
            let x = self.iter.next()?;
            if (self.predicate)(&x) { Some(x) } else { self.flag = true; None }
        }
    }

    #[derive(Clone)]
    pub struct MapWhile<I, P> { iter: I, predicate: P, done: bool }
    impl<B, I: Iterator, P: FnMut(I::Item) -> Option<B>> Iterator for MapWhile<I, P> {
        type Item = B;
        fn next(&mut self) -> Option<B> {
            if self.done { return None; }
            let x = self.iter.next()?;
            let r = (self.predicate)(x);
            if r.is_none() { self.done = true; }
            r
        }
    }

    #[derive(Clone)]
    pub struct Skip<I> { iter: I, n: usize }
    impl<I: Iterator> Iterator for Skip<I> {
        type Item = I::Item;
        fn next(&mut self) -> Option<I::Item> {
            while self.n > 0 {
                self.n -= 1;
                self.iter.next()?;
            }
            self.iter.next()
        }
    }
    impl<I: DoubleEndedIterator + ExactSizeIterator> DoubleEndedIterator for Skip<I> {
        fn next_back(&mut self) -> Option<I::Item> {
            if self.iter.len() > self.n { self.iter.next_back() } else { None }
        }
    }
    impl<I: ExactSizeIterator> ExactSizeIterator for Skip<I> {
        fn len(&self) -> usize { let n = self.iter.len(); if n > self.n { n - self.n } else { 0 } }
    }

    #[derive(Clone)]
    pub struct Take<I> { iter: I, n: usize }
    impl<I: Iterator> Iterator for Take<I> {
        type Item = I::Item;
        fn next(&mut self) -> Option<I::Item> {
            if self.n == 0 { return None; }
            self.n -= 1;
            self.iter.next()
        }
        fn size_hint(&self) -> (usize, Option<usize>) {
            let (lo, hi) = self.iter.size_hint();
            (if lo < self.n { lo } else { self.n }, Some(match hi { Some(h) => if h < self.n { h } else { self.n }, None => self.n }))
        }
    }
    impl<I: DoubleEndedIterator + ExactSizeIterator> DoubleEndedIterator for Take<I> {
        fn next_back(&mut self) -> Option<I::Item> {
            if self.n == 0 { return None; }
            let len = self.iter.len();
            if len > self.n {
                let skip = len - self.n;
                let mut i = 0;
                while i < skip { self.iter.next_back(); i += 1; }
            }
            self.n -= 1;
            self.iter.next_back()
        }
    }
    impl<I: ExactSizeIterator> ExactSizeIterator for Take<I> {
        fn len(&self) -> usize { let n = self.iter.len(); if n < self.n { n } else { self.n } }
    }

    #[derive(Clone)]
    pub struct StepBy<I> { iter: I, step: usize, first: bool }
    fn step_by_count(n: usize, step: usize, first: bool) -> usize {
        if first { if n == 0 { 0 } else { 1 + (n - 1) / (step + 1) } } else { n / (step + 1) }
    }
    impl<I: Iterator> Iterator for StepBy<I> {
        type Item = I::Item;
        fn next(&mut self) -> Option<I::Item> {
            if self.first {
                self.first = false;
                self.iter.next()
            } else {
                self.iter.nth(self.step)
            }
        }
        fn size_hint(&self) -> (usize, Option<usize>) {
            let (lo, hi) = self.iter.size_hint();
            let hi = match hi { Some(h) => Some(step_by_count(h, self.step, self.first)), None => None };
            (step_by_count(lo, self.step, self.first), hi)
        }
    }
    impl<I: DoubleEndedIterator + ExactSizeIterator> DoubleEndedIterator for StepBy<I> {
        fn next_back(&mut self) -> Option<I::Item> {
            let rem = self.iter.len() % (self.step + 1);
            let skip = if self.first { if rem == 0 { self.step } else { rem - 1 } } else { rem };
            self.iter.nth_back(skip)
        }
    }
    impl<I: ExactSizeIterator> ExactSizeIterator for StepBy<I> {}

    #[derive(Clone)]
    pub struct Chain<A, B> { a: Option<A>, b: B }
    impl<A: Iterator, B: Iterator<Item = A::Item>> Iterator for Chain<A, B> {
        type Item = A::Item;
        fn next(&mut self) -> Option<A::Item> {
            if let Some(a) = &mut self.a {
                match a.next() {
                    Some(x) => return Some(x),
                    None => self.a = None,
                }
            }
            self.b.next()
        }
    }
    impl<A: DoubleEndedIterator, B: DoubleEndedIterator<Item = A::Item>> DoubleEndedIterator for Chain<A, B> {
        fn next_back(&mut self) -> Option<A::Item> {
            match self.b.next_back() {
                Some(x) => Some(x),
                None => match &mut self.a { Some(a) => a.next_back(), None => None },
            }
        }
    }

    #[derive(Clone)]
    pub struct Zip<A, B> { a: A, b: B }
    impl<A: Iterator, B: Iterator> Iterator for Zip<A, B> {
        type Item = (A::Item, B::Item);
        fn next(&mut self) -> Option<(A::Item, B::Item)> {
            let x = self.a.next()?;
            let y = self.b.next()?;
            Some((x, y))
        }
    }
    impl<A: DoubleEndedIterator + ExactSizeIterator, B: DoubleEndedIterator + ExactSizeIterator> DoubleEndedIterator for Zip<A, B> {
        fn next_back(&mut self) -> Option<(A::Item, B::Item)> {
            let la = self.a.len();
            let lb = self.b.len();
            let mut i = la;
            while i > lb { self.a.next_back(); i -= 1; }
            let mut j = lb;
            while j > la { self.b.next_back(); j -= 1; }
            let x = self.a.next_back()?;
            let y = self.b.next_back()?;
            Some((x, y))
        }
    }
    impl<A: ExactSizeIterator, B: ExactSizeIterator> ExactSizeIterator for Zip<A, B> {
        fn len(&self) -> usize { let a = self.a.len(); let b = self.b.len(); if a < b { a } else { b } }
    }

    #[derive(Clone)]
    pub struct Rev<I> { iter: I }
    impl<I: DoubleEndedIterator> Iterator for Rev<I> {
        type Item = I::Item;
        fn next(&mut self) -> Option<I::Item> { self.iter.next_back() }
        fn size_hint(&self) -> (usize, Option<usize>) { self.iter.size_hint() }
    }
    impl<I: DoubleEndedIterator> DoubleEndedIterator for Rev<I> {
        fn next_back(&mut self) -> Option<I::Item> { self.iter.next() }
    }
    impl<I: DoubleEndedIterator + ExactSizeIterator> ExactSizeIterator for Rev<I> {
        fn len(&self) -> usize { self.iter.len() }
    }

    #[derive(Clone)]
    pub struct Copied<I> { iter: I }
    impl<'a, T: 'a + Copy, I: Iterator<Item = &'a T>> Iterator for Copied<I> {
        type Item = T;
        fn next(&mut self) -> Option<T> { match self.iter.next() { Some(x) => Some(*x), None => None } }
        fn size_hint(&self) -> (usize, Option<usize>) { self.iter.size_hint() }
    }
    impl<'a, T: 'a + Copy, I: DoubleEndedIterator<Item = &'a T>> DoubleEndedIterator for Copied<I> {
        fn next_back(&mut self) -> Option<T> { match self.iter.next_back() { Some(x) => Some(*x), None => None } }
    }
    impl<'a, T: 'a + Copy, I: ExactSizeIterator<Item = &'a T>> ExactSizeIterator for Copied<I> {}

    #[derive(Clone)]
    pub struct Cloned<I> { iter: I }
    impl<'a, T: 'a + Clone, I: Iterator<Item = &'a T>> Iterator for Cloned<I> {
        type Item = T;
        fn next(&mut self) -> Option<T> { match self.iter.next() { Some(x) => Some(x.clone()), None => None } }
        fn size_hint(&self) -> (usize, Option<usize>) { self.iter.size_hint() }
    }
    impl<'a, T: 'a + Clone, I: DoubleEndedIterator<Item = &'a T>> DoubleEndedIterator for Cloned<I> {
        fn next_back(&mut self) -> Option<T> { match self.iter.next_back() { Some(x) => Some(x.clone()), None => None } }
    }
    impl<'a, T: 'a + Clone, I: ExactSizeIterator<Item = &'a T>> ExactSizeIterator for Cloned<I> {}

    pub struct FlatMap<I, U, F> { iter: I, f: F, front: Option<U> }
    impl<I: Iterator, U: Iterator, X: IntoIterator<IntoIter = U, Item = U::Item>, F: FnMut(I::Item) -> X> Iterator for FlatMap<I, U, F> {
        type Item = U::Item;
        fn next(&mut self) -> Option<U::Item> {
            loop {
                if let Some(inner) = &mut self.front {
                    if let Some(x) = inner.next() { return Some(x); }
                }
                match self.iter.next() {
                    Some(x) => self.front = Some((self.f)(x).into_iter()),
                    None => return None,
                }
            }
        }
    }

    pub struct Flatten<I, U> { iter: I, front: Option<U> }
    impl<I: Iterator, U: Iterator> Iterator for Flatten<I, U> where I::Item: IntoIterator<IntoIter = U, Item = U::Item> {
        type Item = U::Item;
        fn next(&mut self) -> Option<U::Item> {
            loop {
                if let Some(inner) = &mut self.front {
                    if let Some(x) = inner.next() { return Some(x); }
                }
                match self.iter.next() {
                    Some(x) => self.front = Some(x.into_iter()),
                    None => return None,
                }
            }
        }
    }

    #[derive(Clone)]
    pub struct Fuse<I> { iter: Option<I> }
    impl<I: Iterator> Iterator for Fuse<I> {
        type Item = I::Item;
        fn next(&mut self) -> Option<I::Item> {
            let r = match &mut self.iter { Some(it) => it.next(), None => None };
            if r.is_none() { self.iter = None; }
            r
        }
    }

    #[derive(Clone)]
    pub struct Inspect<I, F> { iter: I, f: F }
    impl<I: Iterator, F: FnMut(&I::Item)> Iterator for Inspect<I, F> {
        type Item = I::Item;
        fn next(&mut self) -> Option<I::Item> {
            let x = self.iter.next()?;
            (self.f)(&x);
            Some(x)
        }
    }

    pub struct Scan<I, St, F> { iter: I, f: F, state: St }
    impl<B, I: Iterator, St, F: FnMut(&mut St, I::Item) -> Option<B>> Iterator for Scan<I, St, F> {
        type Item = B;
        fn next(&mut self) -> Option<B> {
            let a = self.iter.next()?;
            (self.f)(&mut self.state, a)
        }
    }

    #[derive(Clone)]
    pub struct Cycle<I> { orig: I, iter: I }
    impl<I: Iterator + Clone> Iterator for Cycle<I> {
        type Item = I::Item;
        fn next(&mut self) -> Option<I::Item> {
            match self.iter.next() {
                None => { self.iter = self.orig.clone(); self.iter.next() }
                y => y,
            }
        }
    }

    #[derive(Clone)]
    pub struct Repeat<T> { element: T }
    pub fn repeat<T: Clone>(elt: T) -> Repeat<T> { Repeat { element: elt } }
    impl<T: Clone> Iterator for Repeat<T> {
        type Item = T;
        fn next(&mut self) -> Option<T> { Some(self.element.clone()) }
    }
    pub fn repeat_n<T: Clone>(element: T, count: usize) -> Take<Repeat<T>> { repeat(element).take(count) }

    #[derive(Clone)]
    pub struct Once<T> { inner: Option<T> }
    pub fn once<T>(value: T) -> Once<T> { Once { inner: Some(value) } }
    impl<T> Iterator for Once<T> {
        type Item = T;
        fn next(&mut self) -> Option<T> { self.inner.take() }
    }
    impl<T> DoubleEndedIterator for Once<T> {
        fn next_back(&mut self) -> Option<T> { self.inner.take() }
    }

    #[derive(Clone)]
    pub struct Empty<T> { inner: Option<T> }
    pub fn empty<T>() -> Empty<T> { Empty { inner: None } }
    impl<T> Iterator for Empty<T> {
        type Item = T;
        fn next(&mut self) -> Option<T> { None }
    }

    pub struct FromFn<F> { f: F }
    pub fn from_fn<T, F: FnMut() -> Option<T>>(f: F) -> FromFn<F> { FromFn { f } }
    impl<T, F: FnMut() -> Option<T>> Iterator for FromFn<F> {
        type Item = T;
        fn next(&mut self) -> Option<T> { (self.f)() }
    }

    pub struct Successors<T, F> { next: Option<T>, succ: F }
    pub fn successors<T, F: FnMut(&T) -> Option<T>>(first: Option<T>, succ: F) -> Successors<T, F> { Successors { next: first, succ } }
    impl<T, F: FnMut(&T) -> Option<T>> Iterator for Successors<T, F> {
        type Item = T;
        fn next(&mut self) -> Option<T> {
            let item = self.next.take()?;
            self.next = (self.succ)(&item);
            Some(item)
        }
    }

    pub fn zip<A: IntoIterator, B: IntoIterator>(a: A, b: B) -> Zip<A::IntoIter, B::IntoIter> { Zip { a: a.into_iter(), b: b.into_iter() } }

    #[derive(Clone)]
    pub struct VecIter<T> { v: crate::vec::Vec<T>, i: usize, j: usize }
    impl<T> VecIter<T> {
        pub fn new(v: crate::vec::Vec<T>) -> VecIter<T> { let j = v.len(); VecIter { v, i: 0, j } }
        #[intrinsic = "veciter_as_str"]
        pub fn as_str(&self) -> &str where T: crate::fmt::Display;
    }
    impl<T> Iterator for VecIter<T> {
        type Item = T;
        #[intrinsic = "veciter_next"]
        fn next(&mut self) -> Option<T>;
        fn size_hint(&self) -> (usize, Option<usize>) { (self.j - self.i, Some(self.j - self.i)) }
        fn count(self) -> usize { self.j - self.i }
    }
    impl<T> DoubleEndedIterator for VecIter<T> {
        #[intrinsic = "veciter_next_back"]
        fn next_back(&mut self) -> Option<T>;
    }
    impl<T> ExactSizeIterator for VecIter<T> {
        fn len(&self) -> usize { self.j - self.i }
    }

    pub trait Step: Clone + PartialOrd + Sized {
        fn forward(start: Self, n: usize) -> Self;
        fn backward(start: Self, n: usize) -> Self;
        fn steps_between(start: &Self, end: &Self) -> usize;
    }
    impl<A: Step> Iterator for crate::ops::Range<A> {
        type Item = A;
        fn next(&mut self) -> Option<A> {
            if self.start < self.end {
                let n = self.start.clone();
                self.start = Step::forward(n.clone(), 1);
                Some(n)
            } else {
                None
            }
        }
        fn size_hint(&self) -> (usize, Option<usize>) {
            let n = if self.start < self.end { Step::steps_between(&self.start, &self.end) } else { 0 };
            (n, Some(n))
        }
        fn nth(&mut self, n: usize) -> Option<A> {
            let target = Step::forward(self.start.clone(), n);
            if target < self.end {
                self.start = Step::forward(target.clone(), 1);
                Some(target)
            } else {
                self.start = self.end.clone();
                None
            }
        }
    }
    impl<A: Step> DoubleEndedIterator for crate::ops::Range<A> {
        fn next_back(&mut self) -> Option<A> {
            if self.start < self.end {
                self.end = Step::backward(self.end.clone(), 1);
                Some(self.end.clone())
            } else {
                None
            }
        }
    }
    impl<A: Step> ExactSizeIterator for crate::ops::Range<A> {}
    impl<A: Step> Iterator for crate::ops::RangeInclusive<A> {
        type Item = A;
        fn next(&mut self) -> Option<A> {
            if self.exhausted || !(self.start <= self.end) { return None; }
            let n = self.start.clone();
            if n < self.end {
                self.start = Step::forward(n.clone(), 1);
            } else {
                self.exhausted = true;
            }
            Some(n)
        }
        fn size_hint(&self) -> (usize, Option<usize>) {
            let n = if self.exhausted || !(self.start <= self.end) { 0 } else { Step::steps_between(&self.start, &self.end) + 1 };
            (n, Some(n))
        }
    }
    impl<A: Step> DoubleEndedIterator for crate::ops::RangeInclusive<A> {
        fn next_back(&mut self) -> Option<A> {
            if self.exhausted || !(self.start <= self.end) { return None; }
            let n = self.end.clone();
            if self.start < n {
                self.end = Step::backward(n.clone(), 1);
            } else {
                self.exhausted = true;
            }
            Some(n)
        }
    }
    impl<A: Step> ExactSizeIterator for crate::ops::RangeInclusive<A> {}
    impl<A: Step> Iterator for crate::ops::RangeFrom<A> {
        type Item = A;
        fn next(&mut self) -> Option<A> {
            let n = self.start.clone();
            self.start = Step::forward(n.clone(), 1);
            Some(n)
        }
    }
    impl Step for char {
        fn forward(start: char, n: usize) -> char { crate::char::from_u32(start as u32 + n as u32).unwrap_or('\0') }
        fn backward(start: char, n: usize) -> char { crate::char::from_u32(start as u32 - n as u32).unwrap_or('\0') }
        fn steps_between(start: &char, end: &char) -> usize { (*end as u32 - *start as u32) as usize }
    }
}
