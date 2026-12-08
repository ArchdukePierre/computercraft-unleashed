package main

import (
	"fmt"
	"strings"
)

type Number interface {
	~int | ~int8 | ~int16 | ~int32 | ~int64 | ~float32 | ~float64
}

func SumOf[T Number](xs ...T) T {
	var s T
	for _, x := range xs {
		s += x
	}
	return s
}

func Scale[S ~[]E, E Number](s S, c E) S {
	out := make(S, len(s))
	for i, v := range s {
		out[i] = v * c
	}
	return out
}

type Celsius float64
type Temps []Celsius

func (t Temps) Max() Celsius {
	m := t[0]
	for _, v := range t[1:] {
		if v > m {
			m = v
		}
	}
	return m
}

type Shower interface {
	Show() string
}

type Box[T any] struct{ v T }

func (b Box[T]) Show() string { return fmt.Sprintf("Box(%v)", b.v) }

func ShowAll[T Shower](xs []T) string {
	parts := make([]string, len(xs))
	for i, x := range xs {
		parts[i] = x.Show()
	}
	return strings.Join(parts, " ")
}

type StringerNumber interface {
	Number
	String() string
}

type Meters int

func (m Meters) String() string { return fmt.Sprintf("%dm", int(m)) }

func Total[T StringerNumber](xs []T) string {
	var t T
	for _, x := range xs {
		t += x
	}
	return t.String()
}

func Zero[T any]() T {
	var z T
	return z
}

func Swap[A, B any](a A, b B) (B, A) { return b, a }

func main() {
	fmt.Println(SumOf(1, 2, 3), SumOf(1.5, 2.25), SumOf[int8](100, 27))
	t := Scale(Temps{10, 20.5}, 2)
	fmt.Println(t, t.Max())
	fmt.Println(ShowAll([]Box[int]{{1}, {2}}), ShowAll([]Box[string]{{"a"}}))
	fmt.Println(Total([]Meters{5, 10}))
	fmt.Printf("%q %v %v\n", Zero[string](), Zero[*int]() == nil, Zero[[2]bool]())
	s, n := Swap(1, "one")
	fmt.Println(s, n)
}
