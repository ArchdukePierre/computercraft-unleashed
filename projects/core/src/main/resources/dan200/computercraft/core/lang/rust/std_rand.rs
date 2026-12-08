
pub mod rand_crate {
    use crate::option::Option;
    use crate::option::Option::*;

    #[intrinsic = "rand_float"]
    fn unit() -> f64;
    #[intrinsic = "rand_int"]
    fn int_between(lo: f64, hi: f64) -> f64;

    pub trait SampleUniform: Sized + Copy + PartialOrd {
        fn sample_between(lo: Self, hi: Self, inclusive: bool) -> Self;
    }

    pub trait Standard: Sized {
        fn sample_standard() -> Self;
    }

    @@RAND_NUMBERS@@

    impl SampleUniform for f64 {
        fn sample_between(lo: f64, hi: f64, inclusive: bool) -> f64 {
            if !(lo < hi) && !(inclusive && lo == hi) { panic!("cannot sample empty range"); }
            lo + unit() * (hi - lo)
        }
    }
    impl SampleUniform for f32 {
        fn sample_between(lo: f32, hi: f32, inclusive: bool) -> f32 {
            if !(lo < hi) && !(inclusive && lo == hi) { panic!("cannot sample empty range"); }
            (lo as f64 + unit() * (hi as f64 - lo as f64)) as f32
        }
    }
    impl Standard for f64 { fn sample_standard() -> f64 { unit() } }
    impl Standard for f32 { fn sample_standard() -> f32 { unit() as f32 } }
    impl Standard for bool { fn sample_standard() -> bool { unit() < 0.5 } }
    impl Standard for char { fn sample_standard() -> char { crate::char::from_u32(int_between(97.0, 122.0) as u32).unwrap_or('a') } }

    pub trait SampleRange<T> {
        fn sample_single(self) -> T;
        fn is_empty(&self) -> bool;
    }
    impl<T: SampleUniform> SampleRange<T> for crate::ops::Range<T> {
        fn sample_single(self) -> T { T::sample_between(self.start, self.end, false) }
        fn is_empty(&self) -> bool { !(self.start < self.end) }
    }
    impl<T: SampleUniform> SampleRange<T> for crate::ops::RangeInclusive<T> {
        fn sample_single(self) -> T { T::sample_between(self.start, self.end, true) }
        fn is_empty(&self) -> bool { !(self.start <= self.end) }
    }

    pub trait Rng {
        fn gen_range<T: SampleUniform, R: SampleRange<T>>(&mut self, range: R) -> T { range.sample_single() }
        fn random_range<T: SampleUniform, R: SampleRange<T>>(&mut self, range: R) -> T { range.sample_single() }
        fn gen<T: Standard>(&mut self) -> T { T::sample_standard() }
        fn random<T: Standard>(&mut self) -> T { T::sample_standard() }
        fn gen_bool(&mut self, p: f64) -> bool { unit() < p }
        fn random_bool(&mut self, p: f64) -> bool { unit() < p }
        fn gen_ratio(&mut self, numerator: u32, denominator: u32) -> bool { unit() * (denominator as f64) < numerator as f64 }
    }

    #[derive(Clone, Debug)]
    pub struct ThreadRng;
    impl Rng for ThreadRng {}

    pub fn thread_rng() -> ThreadRng { ThreadRng }
    pub fn rng() -> ThreadRng { ThreadRng }
    pub fn random<T: Standard>() -> T { T::sample_standard() }
    pub fn random_range<T: SampleUniform, R: SampleRange<T>>(range: R) -> T { range.sample_single() }

    pub mod rngs {
        pub type ThreadRng = super::ThreadRng;
        #[derive(Clone, Debug)]
        pub struct StdRng;
        impl super::Rng for StdRng {}
        impl StdRng {
            pub fn seed_from_u64(seed: u64) -> StdRng { StdRng }
        }
    }

    pub trait SeedableRng: Sized {
        fn seed_from_u64(seed: u64) -> Self;
    }
    impl SeedableRng for rngs::StdRng {
        fn seed_from_u64(seed: u64) -> rngs::StdRng { rngs::StdRng }
    }

    pub mod seq {
        use crate::option::Option;
        use crate::option::Option::*;
        use super::Rng;

        pub trait SliceRandom {
            type Item;
            fn shuffle<R: Rng>(&mut self, rng: &mut R);
            fn choose<R: Rng>(&self, rng: &mut R) -> Option<&Self::Item>;
        }

        impl<T> SliceRandom for [T] {
            type Item = T;
            fn shuffle<R: Rng>(&mut self, rng: &mut R) {
                let n = self.len();
                if n < 2 { return; }
                let mut i = n - 1;
                while i > 0 {
                    let j = rng.gen_range(0..=i);
                    self.swap(i, j);
                    i -= 1;
                }
            }
            fn choose<R: Rng>(&self, rng: &mut R) -> Option<&T> {
                if self.is_empty() { None } else { Some(&self[rng.gen_range(0..self.len())]) }
            }
        }

        pub trait IndexedRandom {
            type Item;
            fn choose<R: Rng>(&self, rng: &mut R) -> Option<&Self::Item>;
        }
        impl<T> IndexedRandom for [T] {
            type Item = T;
            fn choose<R: Rng>(&self, rng: &mut R) -> Option<&T> {
                if self.is_empty() { None } else { Some(&self[rng.gen_range(0..self.len())]) }
            }
        }
    }

    pub mod prelude {
        pub use super::{Rng, thread_rng, random, SeedableRng};
        pub use super::seq::SliceRandom;
        pub use super::rngs::StdRng;
    }
}
