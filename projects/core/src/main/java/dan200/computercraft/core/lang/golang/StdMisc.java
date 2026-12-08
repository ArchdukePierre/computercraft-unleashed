// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import org.jspecify.annotations.Nullable;

final class StdMisc {
    private StdMisc() {
    }

    static @Nullable String source(String path) {
        return switch (path) {
            case "math" -> MATH;
            case "math/rand" -> RAND;
            case "math/bits" -> BITS;
            case "cmp" -> CMP;
            case "sort" -> SORT;
            case "slices" -> SLICES;
            case "maps" -> MAPS;
            case "container/heap" -> HEAP;
            case "container/list" -> LIST;
            case "container/ring" -> RING;
            default -> null;
        };
    }

    private static final String MATH = """
        package math

        const (
            E   = 2.71828182845904523536028747135266249775724709369995957496696763
            Pi  = 3.14159265358979323846264338327950288419716939937510582097494459
            Phi = 1.61803398874989484820458683436563811772030917980576286213544862

            Sqrt2   = 1.41421356237309504880168872420969807856967187537694807317667974
            SqrtE   = 1.64872127070012814684865078831848487430529001498097290046920939
            SqrtPi  = 1.77245385090551602729816748334114518279754945612238712821380779
            SqrtPhi = 1.27201964951406896425242246173749149171560804184009624861664038

            Ln2    = 0.693147180559945309417232121458176568075500134360255254120680009
            Log2E  = 1 / Ln2
            Ln10   = 2.30258509299404568401799145468436420760110148862877297603332790
            Log10E = 1 / Ln10
        )

        const (
            MaxFloat32             = 0x1p127 * (1 + (1 - 0x1p-23))
            SmallestNonzeroFloat32 = 0x1p-126 * 0x1p-23
            MaxFloat64             = 0x1p1023 * (1 + (1 - 0x1p-52))
            SmallestNonzeroFloat64 = 0x1p-1022 * 0x1p-52
        )

        const (
            intSize = 64

            MaxInt    = 1<<(intSize-1) - 1
            MinInt    = -1 << (intSize - 1)
            MaxInt8   = 1<<7 - 1
            MinInt8   = -1 << 7
            MaxInt16  = 1<<15 - 1
            MinInt16  = -1 << 15
            MaxInt32  = 1<<31 - 1
            MinInt32  = -1 << 31
            MaxInt64  = 1<<63 - 1
            MinInt64  = -1 << 63
            MaxUint   = 1<<intSize - 1
            MaxUint8  = 1<<8 - 1
            MaxUint16 = 1<<16 - 1
            MaxUint32 = 1<<32 - 1
            MaxUint64 = 1<<64 - 1
        )

        func Abs(x float64) float64
        func Acos(x float64) float64
        func Acosh(x float64) float64
        func Asin(x float64) float64
        func Asinh(x float64) float64
        func Atan(x float64) float64
        func Atan2(y, x float64) float64
        func Atanh(x float64) float64
        func Cbrt(x float64) float64
        func Ceil(x float64) float64
        func Copysign(f, sign float64) float64
        func Cos(x float64) float64
        func Cosh(x float64) float64
        func Dim(x, y float64) float64
        func Exp(x float64) float64
        func Exp2(x float64) float64
        func Expm1(x float64) float64
        func Floor(x float64) float64
        func FMA(x, y, z float64) float64 { return x*y + z }
        func Frexp(f float64) (frac float64, exp int)
        func Gamma(x float64) float64
        func Hypot(p, q float64) float64
        func Inf(sign int) float64
        func IsInf(f float64, sign int) bool
        func IsNaN(f float64) (is bool)
        func Ldexp(frac float64, exp int) float64
        func Log(x float64) float64
        func Log10(x float64) float64
        func Log1p(x float64) float64
        func Log2(x float64) float64
        func Logb(x float64) float64
        func Max(x, y float64) float64
        func Min(x, y float64) float64
        func Mod(x, y float64) float64
        func Modf(f float64) (int float64, frac float64)
        func NaN() float64
        func Nextafter(x, y float64) (r float64)
        func Pow(x, y float64) float64
        func Pow10(n int) float64
        func Remainder(x, y float64) float64
        func Round(x float64) float64
        func RoundToEven(x float64) float64
        func Signbit(x float64) bool
        func Sin(x float64) float64
        func Sincos(x float64) (sin, cos float64) {
            return Sin(x), Cos(x)
        }
        func Sinh(x float64) float64
        func Sqrt(x float64) float64
        func Tan(x float64) float64
        func Tanh(x float64) float64
        func Trunc(x float64) float64
        func Float64bits(f float64) uint64
        func Float64frombits(b uint64) float64
        func Float32bits(f float32) uint32
        func Float32frombits(b uint32) float32
        """;

    private static final String RAND = """
        package rand

        type Source interface {
            Int63() int64
            Seed(seed int64)
        }

        type Source64 interface {
            Source
            Uint64() uint64
        }

        type lcgSource struct {
            state any
        }

        func newState(seed int64) any
        func next63(state any) int64
        func reseed(state any, seed int64)

        func (s *lcgSource) Int63() int64     { return next63(s.state) }
        func (s *lcgSource) Seed(seed int64)  { reseed(s.state, seed) }
        func (s *lcgSource) Uint64() uint64   { return uint64(next63(s.state))<<1 ^ uint64(next63(s.state)) }

        func NewSource(seed int64) Source {
            return &lcgSource{newState(seed)}
        }

        type Rand struct {
            src Source
        }

        func New(src Source) *Rand { return &Rand{src} }

        func (r *Rand) Seed(seed int64) { r.src.Seed(seed) }
        func (r *Rand) Int63() int64    { return r.src.Int63() }
        func (r *Rand) Uint32() uint32  { return uint32(r.Int63() >> 31) }
        func (r *Rand) Uint64() uint64 {
            return uint64(r.Int63())>>31 | uint64(r.Int63())<<32
        }
        func (r *Rand) Int31() int32 { return int32(r.Int63() >> 32) }
        func (r *Rand) Int() int {
            u := uint(r.Int63())
            return int(u << 1 >> 1)
        }
        func (r *Rand) Int63n(n int64) int64 {
            if n <= 0 {
                panic("invalid argument to Int63n")
            }
            if n&(n-1) == 0 {
                return r.Int63() & (n - 1)
            }
            max := int64((1 << 63) - 1 - (1<<63)%uint64(n))
            v := r.Int63()
            for v > max {
                v = r.Int63()
            }
            return v % n
        }
        func (r *Rand) Int31n(n int32) int32 {
            if n <= 0 {
                panic("invalid argument to Int31n")
            }
            return int32(r.Int63n(int64(n)))
        }
        func (r *Rand) Intn(n int) int {
            if n <= 0 {
                panic("invalid argument to Intn")
            }
            return int(r.Int63n(int64(n)))
        }
        func (r *Rand) Float64() float64 {
        again:
            f := float64(r.Int63()) / (1 << 63)
            if f == 1 {
                goto again
            }
            return f
        }
        func (r *Rand) Float32() float32 {
        again:
            f := float32(r.Float64())
            if f == 1 {
                goto again
            }
            return f
        }
        func (r *Rand) Perm(n int) []int {
            m := make([]int, n)
            for i := 0; i < n; i++ {
                j := r.Intn(i + 1)
                m[i] = m[j]
                m[j] = i
            }
            return m
        }
        func (r *Rand) Shuffle(n int, swap func(i, j int)) {
            if n < 0 {
                panic("invalid argument to Shuffle")
            }
            for i := n - 1; i > 0; i-- {
                j := int(r.Int63n(int64(i + 1)))
                swap(i, j)
            }
        }
        func (r *Rand) NormFloat64() float64 {
            return normal(r.Float64(), r.Float64())
        }
        func (r *Rand) ExpFloat64() float64 {
            return -logf(1 - r.Float64())
        }

        func normal(a, b float64) float64
        func logf(a float64) float64

        type globalSource struct{}

        func global63() int64
        func globalSeed(seed int64)

        func (globalSource) Int63() int64    { return global63() }
        func (globalSource) Seed(seed int64) { globalSeed(seed) }

        var globalRand = New(globalSource{})

        func Seed(seed int64)                  { globalRand.Seed(seed) }
        func Int63() int64                     { return globalRand.Int63() }
        func Uint32() uint32                   { return globalRand.Uint32() }
        func Uint64() uint64                   { return globalRand.Uint64() }
        func Int31() int32                     { return globalRand.Int31() }
        func Int() int                         { return globalRand.Int() }
        func Int63n(n int64) int64             { return globalRand.Int63n(n) }
        func Int31n(n int32) int32             { return globalRand.Int31n(n) }
        func Intn(n int) int                   { return globalRand.Intn(n) }
        func Float64() float64                 { return globalRand.Float64() }
        func Float32() float32                 { return globalRand.Float32() }
        func Perm(n int) []int                 { return globalRand.Perm(n) }
        func Shuffle(n int, swap func(i, j int)) { globalRand.Shuffle(n, swap) }
        func NormFloat64() float64             { return globalRand.NormFloat64() }
        func ExpFloat64() float64              { return globalRand.ExpFloat64() }
        """;

    private static final String BITS = """
        package bits

        const UintSize = 64

        func OnesCount(x uint) int         { return OnesCount64(uint64(x)) }
        func OnesCount8(x uint8) int       { return OnesCount64(uint64(x)) }
        func OnesCount16(x uint16) int     { return OnesCount64(uint64(x)) }
        func OnesCount32(x uint32) int     { return OnesCount64(uint64(x)) }
        func OnesCount64(x uint64) int
        func LeadingZeros(x uint) int      { return LeadingZeros64(uint64(x)) }
        func LeadingZeros8(x uint8) int    { return LeadingZeros64(uint64(x)) - 56 }
        func LeadingZeros16(x uint16) int  { return LeadingZeros64(uint64(x)) - 48 }
        func LeadingZeros32(x uint32) int  { return LeadingZeros64(uint64(x)) - 32 }
        func LeadingZeros64(x uint64) int
        func TrailingZeros(x uint) int     { return TrailingZeros64(uint64(x)) }
        func TrailingZeros8(x uint8) int {
            if x == 0 {
                return 8
            }
            return TrailingZeros64(uint64(x))
        }
        func TrailingZeros16(x uint16) int {
            if x == 0 {
                return 16
            }
            return TrailingZeros64(uint64(x))
        }
        func TrailingZeros32(x uint32) int {
            if x == 0 {
                return 32
            }
            return TrailingZeros64(uint64(x))
        }
        func TrailingZeros64(x uint64) int
        func Len(x uint) int     { return Len64(uint64(x)) }
        func Len8(x uint8) int   { return Len64(uint64(x)) }
        func Len16(x uint16) int { return Len64(uint64(x)) }
        func Len32(x uint32) int { return Len64(uint64(x)) }
        func Len64(x uint64) int { return 64 - LeadingZeros64(x) }
        func Reverse(x uint) uint { return uint(Reverse64(uint64(x))) }
        func Reverse8(x uint8) uint8 { return uint8(Reverse64(uint64(x)) >> 56) }
        func Reverse16(x uint16) uint16 { return uint16(Reverse64(uint64(x)) >> 48) }
        func Reverse32(x uint32) uint32 { return uint32(Reverse64(uint64(x)) >> 32) }
        func Reverse64(x uint64) uint64
        func ReverseBytes16(x uint16) uint16 { return x>>8 | x<<8 }
        func ReverseBytes32(x uint32) uint32 {
            return x>>24 | (x>>8)&0xff00 | (x<<8)&0xff0000 | x<<24
        }
        func ReverseBytes64(x uint64) uint64
        func RotateLeft(x uint, k int) uint { return uint(RotateLeft64(uint64(x), k)) }
        func RotateLeft8(x uint8, k int) uint8 {
            const n = 8
            s := uint(k) & (n - 1)
            return x<<s | x>>(n-s)
        }
        func RotateLeft16(x uint16, k int) uint16 {
            const n = 16
            s := uint(k) & (n - 1)
            return x<<s | x>>(n-s)
        }
        func RotateLeft32(x uint32, k int) uint32 {
            const n = 32
            s := uint(k) & (n - 1)
            return x<<s | x>>(n-s)
        }
        func RotateLeft64(x uint64, k int) uint64 {
            const n = 64
            s := uint(k) & (n - 1)
            return x<<s | x>>(n-s)
        }
        func Add64(x, y, carry uint64) (sum, carryOut uint64) {
            sum = x + y + carry
            carryOut = ((x & y) | ((x | y) &^ sum)) >> 63
            return
        }
        func Sub64(x, y, borrow uint64) (diff, borrowOut uint64) {
            diff = x - y - borrow
            borrowOut = ((^x & y) | (^(x ^ y) & diff)) >> 63
            return
        }
        func Mul64(x, y uint64) (hi, lo uint64)
        """;

    private static final String CMP = """
        package cmp

        type Ordered interface {
            ~int | ~int8 | ~int16 | ~int32 | ~int64 |
                ~uint | ~uint8 | ~uint16 | ~uint32 | ~uint64 | ~uintptr |
                ~float32 | ~float64 |
                ~string
        }

        func Less[T Ordered](x, y T) bool {
            return (isNaN(x) && !isNaN(y)) || x < y
        }

        func Compare[T Ordered](x, y T) int {
            xNaN := isNaN(x)
            yNaN := isNaN(y)
            if xNaN {
                if yNaN {
                    return 0
                }
                return -1
            }
            if yNaN {
                return +1
            }
            if x < y {
                return -1
            }
            if x > y {
                return +1
            }
            return 0
        }

        func isNaN[T Ordered](x T) bool {
            return x != x
        }

        func Or[T comparable](vals ...T) T {
            var zero T
            for _, v := range vals {
                if v != zero {
                    return v
                }
            }
            return zero
        }
        """;

    private static final String SORT = """
        package sort

        type Interface interface {
            Len() int
            Less(i, j int) bool
            Swap(i, j int)
        }

        func Sort(data Interface) {
            n := data.Len()
            if n <= 1 {
                return
            }
            limit := bitsLen(uint(n))
            pdqsort(data, 0, n, limit)
        }

        func bitsLen(x uint) int {
            n := 0
            for x != 0 {
                x >>= 1
                n++
            }
            return n
        }

        func Stable(data Interface) {
            stable(data, data.Len())
        }

        func IsSorted(data Interface) bool {
            n := data.Len()
            for i := n - 1; i > 0; i-- {
                if data.Less(i, i-1) {
                    return false
                }
            }
            return true
        }

        type reverse struct {
            Interface
        }

        func (r reverse) Less(i, j int) bool {
            return r.Interface.Less(j, i)
        }

        func Reverse(data Interface) Interface {
            return &reverse{data}
        }

        type IntSlice []int

        func (x IntSlice) Len() int           { return len(x) }
        func (x IntSlice) Less(i, j int) bool { return x[i] < x[j] }
        func (x IntSlice) Swap(i, j int)      { x[i], x[j] = x[j], x[i] }
        func (x IntSlice) Sort()              { Sort(x) }
        func (x IntSlice) Search(v int) int   { return SearchInts(x, v) }

        type Float64Slice []float64

        func (x Float64Slice) Len() int { return len(x) }
        func (x Float64Slice) Less(i, j int) bool { return x[i] < x[j] || (isNaN(x[i]) && !isNaN(x[j])) }
        func (x Float64Slice) Swap(i, j int)      { x[i], x[j] = x[j], x[i] }
        func (x Float64Slice) Sort()              { Sort(x) }

        func isNaN(f float64) bool { return f != f }

        type StringSlice []string

        func (x StringSlice) Len() int           { return len(x) }
        func (x StringSlice) Less(i, j int) bool { return x[i] < x[j] }
        func (x StringSlice) Swap(i, j int)      { x[i], x[j] = x[j], x[i] }
        func (x StringSlice) Sort()              { Sort(x) }

        func sortInts(x []int)
        func sortFloat64s(x []float64)
        func sortStrings(x []string)

        func Ints(x []int)         { sortInts(x) }
        func Float64s(x []float64) { sortFloat64s(x) }
        func Strings(x []string)   { sortStrings(x) }

        func IntsAreSorted(x []int) bool         { return IsSorted(IntSlice(x)) }
        func Float64sAreSorted(x []float64) bool { return IsSorted(Float64Slice(x)) }
        func StringsAreSorted(x []string) bool   { return IsSorted(StringSlice(x)) }

        type funcSorter struct {
            x    any
            n    int
            less func(i, j int) bool
        }

        func (f *funcSorter) Len() int           { return f.n }
        func (f *funcSorter) Less(i, j int) bool { return f.less(i, j) }
        func (f *funcSorter) Swap(i, j int)      { swapSlice(f.x, i, j) }

        func swapSlice(x any, i, j int)

        func sliceSort(x any, less func(i, j int) bool, isStable bool) {
            n := sliceLen(x)
            data := &funcSorter{x, n, less}
            if isStable {
                stable(data, n)
                return
            }
            pdqsort(data, 0, n, bitsLen(uint(n)))
        }

        func Slice(x any, less func(i, j int) bool) {
            sliceSort(x, less, false)
        }

        func SliceStable(x any, less func(i, j int) bool) {
            sliceSort(x, less, true)
        }

        func SliceIsSorted(x any, less func(i, j int) bool) bool {
            n := sliceLen(x)
            for i := n - 1; i > 0; i-- {
                if less(i, i-1) {
                    return false
                }
            }
            return true
        }

        func sliceLen(x any) int

        func Search(n int, f func(int) bool) int {
            i, j := 0, n
            for i < j {
                h := int(uint(i+j) >> 1)
                if !f(h) {
                    i = h + 1
                } else {
                    j = h
                }
            }
            return i
        }

        func Find(n int, cmp func(int) int) (i int, found bool) {
            i, j := 0, n
            for i < j {
                h := int(uint(i+j) >> 1)
                if cmp(h) > 0 {
                    i = h + 1
                } else {
                    j = h
                }
            }
            return i, i < n && cmp(i) == 0
        }

        func SearchInts(a []int, x int) int {
            return Search(len(a), func(i int) bool { return a[i] >= x })
        }

        func SearchFloat64s(a []float64, x float64) int {
            return Search(len(a), func(i int) bool { return a[i] >= x })
        }

        func SearchStrings(a []string, x string) int {
            return Search(len(a), func(i int) bool { return a[i] >= x })
        }

        // pdqsort, as in Go's sort package (so the order of equal elements matches).

        func insertionSort(data Interface, a, b int) {
            for i := a + 1; i < b; i++ {
                for j := i; j > a && data.Less(j, j-1); j-- {
                    data.Swap(j, j-1)
                }
            }
        }

        func siftDown(data Interface, lo, hi, first int) {
            root := lo
            for {
                child := 2*root + 1
                if child >= hi {
                    return
                }
                if child+1 < hi && data.Less(first+child, first+child+1) {
                    child++
                }
                if !data.Less(first+root, first+child) {
                    return
                }
                data.Swap(first+root, first+child)
                root = child
            }
        }

        func heapSort(data Interface, a, b int) {
            first := a
            lo := 0
            hi := b - a
            for i := (hi - 1) / 2; i >= 0; i-- {
                siftDown(data, i, hi, first)
            }
            for i := hi - 1; i >= 0; i-- {
                data.Swap(first, first+i)
                siftDown(data, lo, i, first)
            }
        }

        type sortedHint int

        const (
            unknownHint sortedHint = iota
            increasingHint
            decreasingHint
        )

        type xorshift uint64

        func (r *xorshift) Next() uint64 {
            *r ^= *r << 13
            *r ^= *r >> 7
            *r ^= *r << 17
            return uint64(*r)
        }

        func nextPowerOfTwo(length int) uint {
            shift := uint(bitsLen(uint(length)))
            return uint(1 << shift)
        }

        func pdqsort(data Interface, a, b, limit int) {
            const maxInsertion = 12
            var (
                wasBalanced    = true
                wasPartitioned = true
            )
            for {
                length := b - a
                if length <= maxInsertion {
                    insertionSort(data, a, b)
                    return
                }
                if limit == 0 {
                    heapSort(data, a, b)
                    return
                }
                if !wasBalanced {
                    breakPatterns(data, a, b)
                    limit--
                }
                pivot, hint := choosePivot(data, a, b)
                if hint == decreasingHint {
                    reverseRange(data, a, b)
                    pivot = (b - 1) - (pivot - a)
                    hint = increasingHint
                }
                if wasBalanced && wasPartitioned && hint == increasingHint {
                    if partialInsertionSort(data, a, b) {
                        return
                    }
                }
                if a > 0 && !data.Less(a-1, pivot) {
                    mid := partitionEqual(data, a, b, pivot)
                    a = mid
                    continue
                }
                mid, alreadyPartitioned := partition(data, a, b, pivot)
                wasPartitioned = alreadyPartitioned
                leftLen, rightLen := mid-a, b-mid
                balanceThreshold := length / 8
                if leftLen < rightLen {
                    wasBalanced = leftLen >= balanceThreshold
                    pdqsort(data, a, mid, limit)
                    a = mid + 1
                } else {
                    wasBalanced = rightLen >= balanceThreshold
                    pdqsort(data, mid+1, b, limit)
                    b = mid
                }
            }
        }

        func partition(data Interface, a, b, pivot int) (newpivot int, alreadyPartitioned bool) {
            data.Swap(a, pivot)
            i, j := a+1, b-1
            for i <= j && data.Less(i, a) {
                i++
            }
            for i <= j && !data.Less(j, a) {
                j--
            }
            if i > j {
                data.Swap(j, a)
                return j, true
            }
            data.Swap(i, j)
            i++
            j--
            for {
                for i <= j && data.Less(i, a) {
                    i++
                }
                for i <= j && !data.Less(j, a) {
                    j--
                }
                if i > j {
                    break
                }
                data.Swap(i, j)
                i++
                j--
            }
            data.Swap(j, a)
            return j, false
        }

        func partitionEqual(data Interface, a, b, pivot int) (newpivot int) {
            data.Swap(a, pivot)
            i, j := a+1, b-1
            for {
                for i <= j && !data.Less(a, i) {
                    i++
                }
                for i <= j && data.Less(a, j) {
                    j--
                }
                if i > j {
                    break
                }
                data.Swap(i, j)
                i++
                j--
            }
            return i
        }

        func partialInsertionSort(data Interface, a, b int) bool {
            const (
                maxSteps         = 5
                shortestShifting = 50
            )
            i := a + 1
            for j := 0; j < maxSteps; j++ {
                for i < b && !data.Less(i, i-1) {
                    i++
                }
                if i == b {
                    return true
                }
                if b-a < shortestShifting {
                    return false
                }
                data.Swap(i, i-1)
                if i-a >= 2 {
                    for j := i - 1; j >= 1; j-- {
                        if !data.Less(j, j-1) {
                            break
                        }
                        data.Swap(j, j-1)
                    }
                }
                if b-i >= 2 {
                    for j := i + 1; j < b; j++ {
                        if !data.Less(j, j-1) {
                            break
                        }
                        data.Swap(j, j-1)
                    }
                }
            }
            return false
        }

        func breakPatterns(data Interface, a, b int) {
            length := b - a
            if length >= 8 {
                random := xorshift(length)
                modulus := nextPowerOfTwo(length)
                idx := a + (length/4)*2 - 1
                for i := 0; i < 3; i++ {
                    other := int(uint(random.Next()) & (modulus - 1))
                    if other >= length {
                        other -= length
                    }
                    data.Swap(idx-1+i, a+other)
                }
            }
        }

        func choosePivot(data Interface, a, b int) (pivot int, hint sortedHint) {
            const (
                shortestNinther = 50
                maxSwaps        = 4 * 3
            )
            l := b - a
            var (
                swaps int
                i     = a + l/4*1
                j     = a + l/4*2
                k     = a + l/4*3
            )
            if l >= 8 {
                if l >= shortestNinther {
                    i = medianAdjacent(data, i, &swaps)
                    j = medianAdjacent(data, j, &swaps)
                    k = medianAdjacent(data, k, &swaps)
                }
                j = median(data, i, j, k, &swaps)
            }
            switch swaps {
            case 0:
                return j, increasingHint
            case maxSwaps:
                return j, decreasingHint
            default:
                return j, unknownHint
            }
        }

        func order2(data Interface, a, b int, swaps *int) (int, int) {
            if data.Less(b, a) {
                *swaps++
                return b, a
            }
            return a, b
        }

        func median(data Interface, a, b, c int, swaps *int) int {
            a, b = order2(data, a, b, swaps)
            b, c = order2(data, b, c, swaps)
            a, b = order2(data, a, b, swaps)
            return b
        }

        func medianAdjacent(data Interface, a int, swaps *int) int {
            return median(data, a-1, a, a+1, swaps)
        }

        func reverseRange(data Interface, a, b int) {
            i := a
            j := b - 1
            for i < j {
                data.Swap(i, j)
                i++
                j--
            }
        }

        func stable(data Interface, n int) {
            blockSize := 20
            a, b := 0, blockSize
            for b <= n {
                insertionSort(data, a, b)
                a = b
                b += blockSize
            }
            insertionSort(data, a, n)
            for blockSize < n {
                a, b = 0, 2*blockSize
                for b <= n {
                    symMerge(data, a, a+blockSize, b)
                    a = b
                    b += 2 * blockSize
                }
                if m := a + blockSize; m < n {
                    symMerge(data, a, m, n)
                }
                blockSize *= 2
            }
        }

        func symMerge(data Interface, a, m, b int) {
            if m-a == 1 {
                i := m
                j := b
                for i < j {
                    h := int(uint(i+j) >> 1)
                    if data.Less(h, a) {
                        i = h + 1
                    } else {
                        j = h
                    }
                }
                for k := a; k < i-1; k++ {
                    data.Swap(k, k+1)
                }
                return
            }
            if b-m == 1 {
                i := a
                j := m
                for i < j {
                    h := int(uint(i+j) >> 1)
                    if !data.Less(m, h) {
                        i = h + 1
                    } else {
                        j = h
                    }
                }
                for k := m; k > i; k-- {
                    data.Swap(k, k-1)
                }
                return
            }
            mid := int(uint(a+b) >> 1)
            n := mid + m
            var start, r int
            if m > mid {
                start = n - b
                r = mid
            } else {
                start = a
                r = m
            }
            p := n - 1
            for start < r {
                c := int(uint(start+r) >> 1)
                if !data.Less(p-c, c) {
                    start = c + 1
                } else {
                    r = c
                }
            }
            end := n - start
            if start < m && m < end {
                rotate(data, start, m, end)
            }
            if a < start && start < mid {
                symMerge(data, a, start, mid)
            }
            if mid < end && end < b {
                symMerge(data, mid, end, b)
            }
        }

        func swapRange(data Interface, a, b, n int) {
            for i := 0; i < n; i++ {
                data.Swap(a+i, b+i)
            }
        }

        func rotate(data Interface, a, m, b int) {
            i := m - a
            j := b - m
            for i != j {
                if i > j {
                    swapRange(data, m-i, m, j)
                    i -= j
                } else {
                    swapRange(data, m-i, m+j-i, i)
                    j -= i
                }
            }
            swapRange(data, m-i, m, i)
        }
        """;

    private static final String SLICES = """
        package slices

        import "cmp"

        func sortOrdered(x any)

        func Sort[S ~[]E, E cmp.Ordered](x S) {
            sortOrdered(x)
        }

        func SortFunc[S ~[]E, E any](x S, cmp func(a, b E) int) {
            n := len(x)
            pdqsortCmpFunc([]E(x), 0, n, bitsLen(uint(n)), cmp)
        }

        func SortStableFunc[S ~[]E, E any](x S, cmp func(a, b E) int) {
            stableCmpFunc([]E(x), len(x), cmp)
        }

        // pdqsort, as in Go's slices package (so the order of equal elements matches).

        func bitsLen(x uint) int {
            n := 0
            for x != 0 {
                x >>= 1
                n++
            }
            return n
        }

        func insertionSortCmpFunc[E any](data []E, a, b int, cmp func(a, b E) int) {
            for i := a + 1; i < b; i++ {
                for j := i; j > a && (cmp(data[j], data[j-1]) < 0); j-- {
                    data[j], data[j-1] = data[j-1], data[j]
                }
            }
        }

        func siftDownCmpFunc[E any](data []E, lo, hi, first int, cmp func(a, b E) int) {
            root := lo
            for {
                child := 2*root + 1
                if child >= hi {
                    return
                }
                if child+1 < hi && (cmp(data[first+child], data[first+child+1]) < 0) {
                    child++
                }
                if !(cmp(data[first+root], data[first+child]) < 0) {
                    return
                }
                data[first+root], data[first+child] = data[first+child], data[first+root]
                root = child
            }
        }

        func heapSortCmpFunc[E any](data []E, a, b int, cmp func(a, b E) int) {
            first := a
            lo := 0
            hi := b - a
            for i := (hi - 1) / 2; i >= 0; i-- {
                siftDownCmpFunc(data, i, hi, first, cmp)
            }
            for i := hi - 1; i >= 0; i-- {
                data[first], data[first+i] = data[first+i], data[first]
                siftDownCmpFunc(data, lo, i, first, cmp)
            }
        }

        type sortedHint int

        const (
            unknownHint sortedHint = iota
            increasingHint
            decreasingHint
        )

        type xorshift uint64

        func (r *xorshift) Next() uint64 {
            *r ^= *r << 13
            *r ^= *r >> 7
            *r ^= *r << 17
            return uint64(*r)
        }

        func nextPowerOfTwo(length int) uint {
            shift := uint(bitsLen(uint(length)))
            return uint(1 << shift)
        }

        func pdqsortCmpFunc[E any](data []E, a, b, limit int, cmp func(a, b E) int) {
            const maxInsertion = 12
            var (
                wasBalanced    = true
                wasPartitioned = true
            )
            for {
                length := b - a
                if length <= maxInsertion {
                    insertionSortCmpFunc(data, a, b, cmp)
                    return
                }
                if limit == 0 {
                    heapSortCmpFunc(data, a, b, cmp)
                    return
                }
                if !wasBalanced {
                    breakPatternsCmpFunc(data, a, b, cmp)
                    limit--
                }
                pivot, hint := choosePivotCmpFunc(data, a, b, cmp)
                if hint == decreasingHint {
                    reverseRangeCmpFunc(data, a, b, cmp)
                    pivot = (b - 1) - (pivot - a)
                    hint = increasingHint
                }
                if wasBalanced && wasPartitioned && hint == increasingHint {
                    if partialInsertionSortCmpFunc(data, a, b, cmp) {
                        return
                    }
                }
                if a > 0 && !(cmp(data[a-1], data[pivot]) < 0) {
                    mid := partitionEqualCmpFunc(data, a, b, pivot, cmp)
                    a = mid
                    continue
                }
                mid, alreadyPartitioned := partitionCmpFunc(data, a, b, pivot, cmp)
                wasPartitioned = alreadyPartitioned
                leftLen, rightLen := mid-a, b-mid
                balanceThreshold := length / 8
                if leftLen < rightLen {
                    wasBalanced = leftLen >= balanceThreshold
                    pdqsortCmpFunc(data, a, mid, limit, cmp)
                    a = mid + 1
                } else {
                    wasBalanced = rightLen >= balanceThreshold
                    pdqsortCmpFunc(data, mid+1, b, limit, cmp)
                    b = mid
                }
            }
        }

        func partitionCmpFunc[E any](data []E, a, b, pivot int, cmp func(a, b E) int) (newpivot int, alreadyPartitioned bool) {
            data[a], data[pivot] = data[pivot], data[a]
            i, j := a+1, b-1
            for i <= j && (cmp(data[i], data[a]) < 0) {
                i++
            }
            for i <= j && !(cmp(data[j], data[a]) < 0) {
                j--
            }
            if i > j {
                data[j], data[a] = data[a], data[j]
                return j, true
            }
            data[i], data[j] = data[j], data[i]
            i++
            j--
            for {
                for i <= j && (cmp(data[i], data[a]) < 0) {
                    i++
                }
                for i <= j && !(cmp(data[j], data[a]) < 0) {
                    j--
                }
                if i > j {
                    break
                }
                data[i], data[j] = data[j], data[i]
                i++
                j--
            }
            data[j], data[a] = data[a], data[j]
            return j, false
        }

        func partitionEqualCmpFunc[E any](data []E, a, b, pivot int, cmp func(a, b E) int) (newpivot int) {
            data[a], data[pivot] = data[pivot], data[a]
            i, j := a+1, b-1
            for {
                for i <= j && !(cmp(data[a], data[i]) < 0) {
                    i++
                }
                for i <= j && (cmp(data[a], data[j]) < 0) {
                    j--
                }
                if i > j {
                    break
                }
                data[i], data[j] = data[j], data[i]
                i++
                j--
            }
            return i
        }

        func partialInsertionSortCmpFunc[E any](data []E, a, b int, cmp func(a, b E) int) bool {
            const (
                maxSteps         = 5
                shortestShifting = 50
            )
            i := a + 1
            for j := 0; j < maxSteps; j++ {
                for i < b && !(cmp(data[i], data[i-1]) < 0) {
                    i++
                }
                if i == b {
                    return true
                }
                if b-a < shortestShifting {
                    return false
                }
                data[i], data[i-1] = data[i-1], data[i]
                if i-a >= 2 {
                    for j := i - 1; j >= 1; j-- {
                        if !(cmp(data[j], data[j-1]) < 0) {
                            break
                        }
                        data[j], data[j-1] = data[j-1], data[j]
                    }
                }
                if b-i >= 2 {
                    for j := i + 1; j < b; j++ {
                        if !(cmp(data[j], data[j-1]) < 0) {
                            break
                        }
                        data[j], data[j-1] = data[j-1], data[j]
                    }
                }
            }
            return false
        }

        func breakPatternsCmpFunc[E any](data []E, a, b int, cmp func(a, b E) int) {
            length := b - a
            if length >= 8 {
                random := xorshift(length)
                modulus := nextPowerOfTwo(length)
                idx := a + (length/4)*2 - 1
                for i := 0; i < 3; i++ {
                    other := int(uint(random.Next()) & (modulus - 1))
                    if other >= length {
                        other -= length
                    }
                    data[idx-1+i], data[a+other] = data[a+other], data[idx-1+i]
                }
            }
        }

        func choosePivotCmpFunc[E any](data []E, a, b int, cmp func(a, b E) int) (pivot int, hint sortedHint) {
            const (
                shortestNinther = 50
                maxSwaps        = 4 * 3
            )
            l := b - a
            var (
                swaps int
                i     = a + l/4*1
                j     = a + l/4*2
                k     = a + l/4*3
            )
            if l >= 8 {
                if l >= shortestNinther {
                    i = medianAdjacentCmpFunc(data, i, &swaps, cmp)
                    j = medianAdjacentCmpFunc(data, j, &swaps, cmp)
                    k = medianAdjacentCmpFunc(data, k, &swaps, cmp)
                }
                j = medianCmpFunc(data, i, j, k, &swaps, cmp)
            }
            switch swaps {
            case 0:
                return j, increasingHint
            case maxSwaps:
                return j, decreasingHint
            default:
                return j, unknownHint
            }
        }

        func order2CmpFunc[E any](data []E, a, b int, swaps *int, cmp func(a, b E) int) (int, int) {
            if (cmp(data[b], data[a]) < 0) {
                *swaps++
                return b, a
            }
            return a, b
        }

        func medianCmpFunc[E any](data []E, a, b, c int, swaps *int, cmp func(a, b E) int) int {
            a, b = order2CmpFunc(data, a, b, swaps, cmp)
            b, c = order2CmpFunc(data, b, c, swaps, cmp)
            a, b = order2CmpFunc(data, a, b, swaps, cmp)
            return b
        }

        func medianAdjacentCmpFunc[E any](data []E, a int, swaps *int, cmp func(a, b E) int) int {
            return medianCmpFunc(data, a-1, a, a+1, swaps, cmp)
        }

        func reverseRangeCmpFunc[E any](data []E, a, b int, cmp func(a, b E) int) {
            i := a
            j := b - 1
            for i < j {
                data[i], data[j] = data[j], data[i]
                i++
                j--
            }
        }

        func stableCmpFunc[E any](data []E, n int, cmp func(a, b E) int) {
            blockSize := 20
            a, b := 0, blockSize
            for b <= n {
                insertionSortCmpFunc(data, a, b, cmp)
                a = b
                b += blockSize
            }
            insertionSortCmpFunc(data, a, n, cmp)
            for blockSize < n {
                a, b = 0, 2*blockSize
                for b <= n {
                    symMergeCmpFunc(data, a, a+blockSize, b, cmp)
                    a = b
                    b += 2 * blockSize
                }
                if m := a + blockSize; m < n {
                    symMergeCmpFunc(data, a, m, n, cmp)
                }
                blockSize *= 2
            }
        }

        func symMergeCmpFunc[E any](data []E, a, m, b int, cmp func(a, b E) int) {
            if m-a == 1 {
                i := m
                j := b
                for i < j {
                    h := int(uint(i+j) >> 1)
                    if (cmp(data[h], data[a]) < 0) {
                        i = h + 1
                    } else {
                        j = h
                    }
                }
                for k := a; k < i-1; k++ {
                    data[k], data[k+1] = data[k+1], data[k]
                }
                return
            }
            if b-m == 1 {
                i := a
                j := m
                for i < j {
                    h := int(uint(i+j) >> 1)
                    if !(cmp(data[m], data[h]) < 0) {
                        i = h + 1
                    } else {
                        j = h
                    }
                }
                for k := m; k > i; k-- {
                    data[k], data[k-1] = data[k-1], data[k]
                }
                return
            }
            mid := int(uint(a+b) >> 1)
            n := mid + m
            var start, r int
            if m > mid {
                start = n - b
                r = mid
            } else {
                start = a
                r = m
            }
            p := n - 1
            for start < r {
                c := int(uint(start+r) >> 1)
                if !(cmp(data[p-c], data[c]) < 0) {
                    start = c + 1
                } else {
                    r = c
                }
            }
            end := n - start
            if start < m && m < end {
                rotateCmpFunc(data, start, m, end, cmp)
            }
            if a < start && start < mid {
                symMergeCmpFunc(data, a, start, mid, cmp)
            }
            if mid < end && end < b {
                symMergeCmpFunc(data, mid, end, b, cmp)
            }
        }

        func swapRangeCmpFunc[E any](data []E, a, b, n int, cmp func(a, b E) int) {
            for i := 0; i < n; i++ {
                data[a+i], data[b+i] = data[b+i], data[a+i]
            }
        }

        func rotateCmpFunc[E any](data []E, a, m, b int, cmp func(a, b E) int) {
            i := m - a
            j := b - m
            for i != j {
                if i > j {
                    swapRangeCmpFunc(data, m-i, m, j, cmp)
                    i -= j
                } else {
                    swapRangeCmpFunc(data, m-i, m+j-i, i, cmp)
                    j -= i
                }
            }
            swapRangeCmpFunc(data, m-i, m, i, cmp)
        }

        func IsSorted[S ~[]E, E cmp.Ordered](x S) bool {
            for i := len(x) - 1; i > 0; i-- {
                if cmp.Less(x[i], x[i-1]) {
                    return false
                }
            }
            return true
        }

        func IsSortedFunc[S ~[]E, E any](x S, cmp func(a, b E) int) bool {
            for i := len(x) - 1; i > 0; i-- {
                if cmp(x[i], x[i-1]) < 0 {
                    return false
                }
            }
            return true
        }

        func BinarySearch[S ~[]E, E cmp.Ordered](x S, target E) (int, bool) {
            n := len(x)
            i, j := 0, n
            for i < j {
                h := int(uint(i+j) >> 1)
                if cmp.Less(x[h], target) {
                    i = h + 1
                } else {
                    j = h
                }
            }
            return i, i < n && (x[i] == target || (x[i] != x[i] && target != target))
        }

        func BinarySearchFunc[S ~[]E, E, T any](x S, target T, cmp func(E, T) int) (int, bool) {
            n := len(x)
            i, j := 0, n
            for i < j {
                h := int(uint(i+j) >> 1)
                if cmp(x[h], target) < 0 {
                    i = h + 1
                } else {
                    j = h
                }
            }
            return i, i < n && cmp(x[i], target) == 0
        }

        func Contains[S ~[]E, E comparable](s S, v E) bool {
            return Index(s, v) >= 0
        }

        func ContainsFunc[S ~[]E, E any](s S, f func(E) bool) bool {
            return IndexFunc(s, f) >= 0
        }

        func Index[S ~[]E, E comparable](s S, v E) int {
            for i := range s {
                if v == s[i] {
                    return i
                }
            }
            return -1
        }

        func IndexFunc[S ~[]E, E any](s S, f func(E) bool) int {
            for i := range s {
                if f(s[i]) {
                    return i
                }
            }
            return -1
        }

        func Equal[S ~[]E, E comparable](s1, s2 S) bool {
            if len(s1) != len(s2) {
                return false
            }
            for i := range s1 {
                if s1[i] != s2[i] {
                    return false
                }
            }
            return true
        }

        func EqualFunc[S1 ~[]E1, S2 ~[]E2, E1, E2 any](s1 S1, s2 S2, eq func(E1, E2) bool) bool {
            if len(s1) != len(s2) {
                return false
            }
            for i, v1 := range s1 {
                v2 := s2[i]
                if !eq(v1, v2) {
                    return false
                }
            }
            return true
        }

        func Compare[S ~[]E, E cmp.Ordered](s1, s2 S) int {
            for i, v1 := range s1 {
                if i >= len(s2) {
                    return +1
                }
                v2 := s2[i]
                if c := cmp.Compare(v1, v2); c != 0 {
                    return c
                }
            }
            if len(s1) < len(s2) {
                return -1
            }
            return 0
        }

        func Reverse[S ~[]E, E any](s S) {
            for i, j := 0, len(s)-1; i < j; i, j = i+1, j-1 {
                s[i], s[j] = s[j], s[i]
            }
        }

        func Max[S ~[]E, E cmp.Ordered](x S) E {
            if len(x) < 1 {
                panic("slices.Max: empty list")
            }
            m := x[0]
            for i := 1; i < len(x); i++ {
                m = max(m, x[i])
            }
            return m
        }

        func MaxFunc[S ~[]E, E any](x S, cmp func(a, b E) int) E {
            if len(x) < 1 {
                panic("slices.MaxFunc: empty list")
            }
            m := x[0]
            for i := 1; i < len(x); i++ {
                if cmp(x[i], m) > 0 {
                    m = x[i]
                }
            }
            return m
        }

        func Min[S ~[]E, E cmp.Ordered](x S) E {
            if len(x) < 1 {
                panic("slices.Min: empty list")
            }
            m := x[0]
            for i := 1; i < len(x); i++ {
                m = min(m, x[i])
            }
            return m
        }

        func MinFunc[S ~[]E, E any](x S, cmp func(a, b E) int) E {
            if len(x) < 1 {
                panic("slices.MinFunc: empty list")
            }
            m := x[0]
            for i := 1; i < len(x); i++ {
                if cmp(x[i], m) < 0 {
                    m = x[i]
                }
            }
            return m
        }

        func Insert[S ~[]E, E any](s S, i int, v ...E) S {
            _ = s[i:]
            m := len(v)
            if m == 0 {
                return s
            }
            n := len(s)
            if i == n {
                return append(s, v...)
            }
            if n+m > cap(s) {
                s2 := append(s[:i], make(S, n+m-i)...)
                copy(s2[i:], v)
                copy(s2[i+m:], s[i:])
                return s2
            }
            s = s[:n+m]
            copy(s[i+m:], s[i:n])
            copy(s[i:], v)
            return s
        }

        func Delete[S ~[]E, E any](s S, i, j int) S {
            _ = s[i:j:len(s)]
            if i == j {
                return s
            }
            oldlen := len(s)
            s = append(s[:i], s[j:]...)
            clear(s[len(s):oldlen])
            return s
        }

        func DeleteFunc[S ~[]E, E any](s S, del func(E) bool) S {
            i := IndexFunc(s, del)
            if i == -1 {
                return s
            }
            for j := i + 1; j < len(s); j++ {
                if v := s[j]; !del(v) {
                    s[i] = v
                    i++
                }
            }
            clear(s[i:])
            return s[:i]
        }

        func Replace[S ~[]E, E any](s S, i, j int, v ...E) S {
            tail := Clone(s[j:])
            s2 := append(s[:i], v...)
            s2 = append(s2, tail...)
            return s2
        }

        func Clone[S ~[]E, E any](s S) S {
            if s == nil {
                return nil
            }
            return append(S([]E{}), s...)
        }

        func Compact[S ~[]E, E comparable](s S) S {
            if len(s) < 2 {
                return s
            }
            i := 1
            for k := 1; k < len(s); k++ {
                if s[k] != s[k-1] {
                    if i != k {
                        s[i] = s[k]
                    }
                    i++
                }
            }
            clear(s[i:])
            return s[:i]
        }

        func CompactFunc[S ~[]E, E any](s S, eq func(E, E) bool) S {
            if len(s) < 2 {
                return s
            }
            i := 1
            for k := 1; k < len(s); k++ {
                if !eq(s[k], s[k-1]) {
                    if i != k {
                        s[i] = s[k]
                    }
                    i++
                }
            }
            clear(s[i:])
            return s[:i]
        }

        func Grow[S ~[]E, E any](s S, n int) S {
            if n < 0 {
                panic("cannot be negative")
            }
            if n -= cap(s) - len(s); n > 0 {
                s = append(s[:cap(s)], make([]E, n)...)[:len(s)]
            }
            return s
        }

        func Clip[S ~[]E, E any](s S) S {
            return s[:len(s):len(s)]
        }

        func Concat[S ~[]E, E any](slices ...S) S {
            size := 0
            for _, s := range slices {
                size += len(s)
            }
            newslice := Grow[S](nil, size)
            for _, s := range slices {
                newslice = append(newslice, s...)
            }
            return newslice
        }

        func Repeat[S ~[]E, E any](x S, count int) S {
            if count < 0 {
                panic("cannot be negative")
            }
            newslice := make(S, 0, len(x)*count)
            for i := 0; i < count; i++ {
                newslice = append(newslice, x...)
            }
            return newslice
        }
        """;

    private static final String MAPS = """
        package maps

        func Keys[M ~map[K]V, K comparable, V any](m M) []K {
            r := make([]K, 0, len(m))
            for k := range m {
                r = append(r, k)
            }
            return r
        }

        func Values[M ~map[K]V, K comparable, V any](m M) []V {
            r := make([]V, 0, len(m))
            for _, v := range m {
                r = append(r, v)
            }
            return r
        }

        func Equal[M1, M2 ~map[K]V, K, V comparable](m1 M1, m2 M2) bool {
            if len(m1) != len(m2) {
                return false
            }
            for k, v1 := range m1 {
                if v2, ok := m2[k]; !ok || v1 != v2 {
                    return false
                }
            }
            return true
        }

        func EqualFunc[M1 ~map[K]V1, M2 ~map[K]V2, K comparable, V1, V2 any](m1 M1, m2 M2, eq func(V1, V2) bool) bool {
            if len(m1) != len(m2) {
                return false
            }
            for k, v1 := range m1 {
                if v2, ok := m2[k]; !ok || !eq(v1, v2) {
                    return false
                }
            }
            return true
        }

        func Clone[M ~map[K]V, K comparable, V any](m M) M {
            if m == nil {
                return nil
            }
            r := make(M, len(m))
            for k, v := range m {
                r[k] = v
            }
            return r
        }

        func Copy[M1 ~map[K]V, M2 ~map[K]V, K comparable, V any](dst M1, src M2) {
            for k, v := range src {
                dst[k] = v
            }
        }

        func DeleteFunc[M ~map[K]V, K comparable, V any](m M, del func(K, V) bool) {
            for k, v := range m {
                if del(k, v) {
                    delete(m, k)
                }
            }
        }
        """;

    private static final String HEAP = """
        package heap

        import "sort"

        type Interface interface {
            sort.Interface
            Push(x any)
            Pop() any
        }

        func Init(h Interface) {
            n := h.Len()
            for i := n/2 - 1; i >= 0; i-- {
                down(h, i, n)
            }
        }

        func Push(h Interface, x any) {
            h.Push(x)
            up(h, h.Len()-1)
        }

        func Pop(h Interface) any {
            n := h.Len() - 1
            h.Swap(0, n)
            down(h, 0, n)
            return h.Pop()
        }

        func Remove(h Interface, i int) any {
            n := h.Len() - 1
            if n != i {
                h.Swap(i, n)
                if !down(h, i, n) {
                    up(h, i)
                }
            }
            return h.Pop()
        }

        func Fix(h Interface, i int) {
            if !down(h, i, h.Len()) {
                up(h, i)
            }
        }

        func up(h Interface, j int) {
            for {
                i := (j - 1) / 2
                if i == j || !h.Less(j, i) {
                    break
                }
                h.Swap(i, j)
                j = i
            }
        }

        func down(h Interface, i0, n int) bool {
            i := i0
            for {
                j1 := 2*i + 1
                if j1 >= n || j1 < 0 {
                    break
                }
                j := j1
                if j2 := j1 + 1; j2 < n && h.Less(j2, j1) {
                    j = j2
                }
                if !h.Less(j, i) {
                    break
                }
                h.Swap(i, j)
                i = j
            }
            return i > i0
        }
        """;

    private static final String LIST = """
        package list

        type Element struct {
            next, prev *Element
            list       *List
            Value      any
        }

        func (e *Element) Next() *Element {
            if p := e.next; e.list != nil && p != &e.list.root {
                return p
            }
            return nil
        }

        func (e *Element) Prev() *Element {
            if p := e.prev; e.list != nil && p != &e.list.root {
                return p
            }
            return nil
        }

        type List struct {
            root Element
            len  int
        }

        func (l *List) Init() *List {
            l.root.next = &l.root
            l.root.prev = &l.root
            l.len = 0
            return l
        }

        func New() *List { return new(List).Init() }

        func (l *List) Len() int { return l.len }

        func (l *List) Front() *Element {
            if l.len == 0 {
                return nil
            }
            return l.root.next
        }

        func (l *List) Back() *Element {
            if l.len == 0 {
                return nil
            }
            return l.root.prev
        }

        func (l *List) lazyInit() {
            if l.root.next == nil {
                l.Init()
            }
        }

        func (l *List) insert(e, at *Element) *Element {
            e.prev = at
            e.next = at.next
            e.prev.next = e
            e.next.prev = e
            e.list = l
            l.len++
            return e
        }

        func (l *List) insertValue(v any, at *Element) *Element {
            return l.insert(&Element{Value: v}, at)
        }

        func (l *List) remove(e *Element) {
            e.prev.next = e.next
            e.next.prev = e.prev
            e.next = nil
            e.prev = nil
            e.list = nil
            l.len--
        }

        func (l *List) move(e, at *Element) {
            if e == at {
                return
            }
            e.prev.next = e.next
            e.next.prev = e.prev

            e.prev = at
            e.next = at.next
            e.prev.next = e
            e.next.prev = e
        }

        func (l *List) Remove(e *Element) any {
            if e.list == l {
                l.remove(e)
            }
            return e.Value
        }

        func (l *List) PushFront(v any) *Element {
            l.lazyInit()
            return l.insertValue(v, &l.root)
        }

        func (l *List) PushBack(v any) *Element {
            l.lazyInit()
            return l.insertValue(v, l.root.prev)
        }

        func (l *List) InsertBefore(v any, mark *Element) *Element {
            if mark.list != l {
                return nil
            }
            return l.insertValue(v, mark.prev)
        }

        func (l *List) InsertAfter(v any, mark *Element) *Element {
            if mark.list != l {
                return nil
            }
            return l.insertValue(v, mark)
        }

        func (l *List) MoveToFront(e *Element) {
            if e.list != l || l.root.next == e {
                return
            }
            l.move(e, &l.root)
        }

        func (l *List) MoveToBack(e *Element) {
            if e.list != l || l.root.prev == e {
                return
            }
            l.move(e, l.root.prev)
        }

        func (l *List) MoveBefore(e, mark *Element) {
            if e.list != l || e == mark || mark.list != l {
                return
            }
            l.move(e, mark.prev)
        }

        func (l *List) MoveAfter(e, mark *Element) {
            if e.list != l || e == mark || mark.list != l {
                return
            }
            l.move(e, mark)
        }

        func (l *List) PushBackList(other *List) {
            l.lazyInit()
            for i, e := other.Len(), other.Front(); i > 0; i, e = i-1, e.Next() {
                l.insertValue(e.Value, l.root.prev)
            }
        }

        func (l *List) PushFrontList(other *List) {
            l.lazyInit()
            for i, e := other.Len(), other.Back(); i > 0; i, e = i-1, e.Prev() {
                l.insertValue(e.Value, &l.root)
            }
        }
        """;

    private static final String RING = """
        package ring

        type Ring struct {
            next, prev *Ring
            Value      any
        }

        func (r *Ring) init() *Ring {
            r.next = r
            r.prev = r
            return r
        }

        func (r *Ring) Next() *Ring {
            if r.next == nil {
                return r.init()
            }
            return r.next
        }

        func (r *Ring) Prev() *Ring {
            if r.next == nil {
                return r.init()
            }
            return r.prev
        }

        func (r *Ring) Move(n int) *Ring {
            if r.next == nil {
                return r.init()
            }
            switch {
            case n < 0:
                for ; n < 0; n++ {
                    r = r.prev
                }
            case n > 0:
                for ; n > 0; n-- {
                    r = r.next
                }
            }
            return r
        }

        func New(n int) *Ring {
            if n <= 0 {
                return nil
            }
            r := new(Ring)
            p := r
            for i := 1; i < n; i++ {
                p.next = &Ring{prev: p}
                p = p.next
            }
            p.next = r
            r.prev = p
            return r
        }

        func (r *Ring) Link(s *Ring) *Ring {
            n := r.Next()
            if s != nil {
                p := s.Prev()
                r.next = s
                s.prev = r
                n.prev = p
                p.next = n
            }
            return n
        }

        func (r *Ring) Unlink(n int) *Ring {
            if n <= 0 {
                return nil
            }
            return r.Link(r.Move(n + 1))
        }

        func (r *Ring) Len() int {
            n := 0
            if r != nil {
                n = 1
                for p := r.Next(); p != r; p = p.next {
                    n++
                }
            }
            return n
        }

        func (r *Ring) Do(f func(any)) {
            if r != nil {
                f(r.Value)
                for p := r.Next(); p != r; p = p.next {
                    f(p.Value)
                }
            }
        }
        """;
}
