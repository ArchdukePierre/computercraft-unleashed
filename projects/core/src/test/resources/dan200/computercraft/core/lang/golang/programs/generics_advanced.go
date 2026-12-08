package main

import (
	"errors"
	"fmt"
	"sort"
	"strconv"
)

type Stringer interface{ String() string }

type Ordered interface {
	~int | ~int64 | ~float64 | ~string
}

func Reduce[T, A any](xs []T, init A, f func(A, T) A) A {
	acc := init
	for _, x := range xs {
		acc = f(acc, x)
	}
	return acc
}

func Keys[K comparable, V any](m map[K]V) []K {
	out := make([]K, 0, len(m))
	for k := range m {
		out = append(out, k)
	}
	return out
}

func SortedKeys[K Ordered, V any](m map[K]V) []K {
	ks := Keys(m)
	sort.Slice(ks, func(i, j int) bool { return ks[i] < ks[j] })
	return ks
}

type Set[T comparable] struct {
	m map[T]struct{}
}

func NewSet[T comparable](items ...T) *Set[T] {
	s := &Set[T]{m: make(map[T]struct{})}
	for _, it := range items {
		s.Add(it)
	}
	return s
}

func (s *Set[T]) Add(v T)           { s.m[v] = struct{}{} }
func (s *Set[T]) Has(v T) bool      { _, ok := s.m[v]; return ok }
func (s *Set[T]) Len() int          { return len(s.m) }
func (s *Set[T]) Union(o *Set[T]) *Set[T] {
	r := NewSet[T]()
	for k := range s.m {
		r.Add(k)
	}
	for k := range o.m {
		r.Add(k)
	}
	return r
}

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

type ID int

func (i ID) String() string { return "#" + strconv.Itoa(int(i)) }

func Join[T Stringer](xs []T, sep string) string {
	out := ""
	for i, x := range xs {
		if i > 0 {
			out += sep
		}
		out += x.String()
	}
	return out
}

type Result[T any] struct {
	Val T
	Err error
}

func Try[T any](f func() (T, error)) Result[T] {
	v, err := f()
	return Result[T]{v, err}
}

func Ptr[T any](v T) *T { return &v }

func main() {
	nums := []int{1, 2, 3, 4}
	fmt.Println(Reduce(nums, 0, func(a, x int) int { return a + x }))
	fmt.Println(Reduce(nums, "", func(a string, x int) string { return a + strconv.Itoa(x) }))
	fmt.Println(SortedKeys(map[string]int{"b": 1, "a": 2, "c": 3}))
	fmt.Println(SortedKeys(map[float64]bool{2.5: true, -1: false}))
	s := NewSet(1, 2, 3)
	t := NewSet(3, 4)
	u := s.Union(t)
	fmt.Println(u.Len(), u.Has(4), u.Has(5))
	var l List[string]
	l.Push("a")
	l.Push("b")
	l.Each(func(v string) { fmt.Print(v, " ") })
	fmt.Println(l.size)
	fmt.Println(Join([]ID{1, 2, 3}, ", "))
	r := Try(func() (int, error) { return strconv.Atoi("42") })
	fmt.Println(r.Val, r.Err)
	r2 := Try(func() (float64, error) { return 0, errors.New("nope") })
	fmt.Println(r2)
	p := Ptr(3.5)
	*p += 1
	fmt.Println(*p, *Ptr("x"))
	fmt.Printf("%T %T\n", u, l)
}
