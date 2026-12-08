package main

import (
	"errors"
	"fmt"
	"sort"
	"strconv"
	"strings"
)

type List[T any] struct {
	head *node[T]
	size int
}

type node[T any] struct {
	val  T
	next *node[T]
}

func (l *List[T]) Push(v T) {
	l.head = &node[T]{v, l.head}
	l.size++
}

func (l *List[T]) Each(f func(T)) {
	for n := l.head; n != nil; n = n.next {
		f(n.val)
	}
}

func (l *List[T]) Slice() []T {
	out := make([]T, 0, l.size)
	l.Each(func(v T) { out = append(out, v) })
	return out
}

type Getter[T any] interface {
	Get() T
}

type constant[T any] struct{ v T }

func (c constant[T]) Get() T { return c.v }

func GetAll[T any](gs ...Getter[T]) []T {
	var out []T
	for _, g := range gs {
		out = append(out, g.Get())
	}
	return out
}

type Stringish interface {
	~int | ~string
	String() string
}

type ID int

func (i ID) String() string { return "#" + strconv.Itoa(int(i)) }

type Name string

func (n Name) String() string { return strings.ToUpper(string(n)) }

func Describe[T Stringish](xs []T) string {
	parts := make([]string, len(xs))
	for i, x := range xs {
		parts[i] = x.String()
	}
	return strings.Join(parts, ",")
}

func Convert[To, From interface{ ~int | ~float64 }](xs []From) []To {
	out := make([]To, len(xs))
	for i, x := range xs {
		out[i] = To(x)
	}
	return out
}

func Keys[M ~map[K]V, K comparable, V any](m M) []K {
	keys := make([]K, 0, len(m))
	for k := range m {
		keys = append(keys, k)
	}
	return keys
}

func Must[T any](v T, err error) T {
	if err != nil {
		panic(err)
	}
	return v
}

func Find[T comparable](xs []T, x T) (int, bool) {
	for i, v := range xs {
		if v == x {
			return i, true
		}
	}
	return -1, false
}

type Number interface{ ~int | ~float64 }

func SumBy[T any, N Number](xs []T, f func(T) N) N {
	var total N
	for _, x := range xs {
		total += f(x)
	}
	return total
}

type Pair[A, B any] struct {
	First  A
	Second B
}

func Zip[A, B any](as []A, bs []B) []Pair[A, B] {
	n := min(len(as), len(bs))
	out := make([]Pair[A, B], n)
	for i := range n {
		out[i] = Pair[A, B]{as[i], bs[i]}
	}
	return out
}

type Scores map[string]int

func main() {
	var l List[string]
	for _, w := range []string{"a", "b", "c"} {
		l.Push(w)
	}
	fmt.Println(l.Slice(), l.size)
	var li List[[2]int]
	li.Push([2]int{1, 2})
	fmt.Println(li.Slice())

	fmt.Println(GetAll[int](constant[int]{1}, constant[int]{2}))
	fmt.Println(Describe([]ID{1, 22}), Describe([]Name{"ab", "cd"}))
	fmt.Println(Convert[float64]([]int{1, 2}), Convert[int]([]float64{1.9, -2.7}))
	ks := Keys(Scores{"x": 1, "y": 2})
	sort.Strings(ks)
	fmt.Println(ks)
	fmt.Println(Must(strconv.Atoi("42")))
	func() {
		defer func() { fmt.Println("recovered:", recover()) }()
		Must(strconv.ParseBool("maybe"))
	}()
	i, ok := Find([]string{"x", "y"}, "y")
	j, ok2 := Find([]float64{1.5}, 2.5)
	fmt.Println(i, ok, j, ok2)
	type item struct {
		name  string
		price float64
	}
	items := []item{{"a", 1.25}, {"b", 2.5}}
	fmt.Println(SumBy(items, func(it item) float64 { return it.price }), SumBy(items, func(it item) int { return len(it.name) }))
	fmt.Printf("%v %+v\n", Zip([]int{1, 2, 3}, []string{"one", "two"}), Zip([]bool{true}, []error{errors.New("e")}))
	p := Pair[string, Pair[int, bool]]{"nested", Pair[int, bool]{7, true}}
	fmt.Printf("%v %T\n", p, p.Second)
}
