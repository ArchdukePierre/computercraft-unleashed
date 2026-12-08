package main

import "fmt"

type Getter[T any] interface{ Get() T }

type box[T any] struct{ v T }

func (b box[T]) Get() T { return b.v }

type named string

func (n named) Get() string { return string(n) + "!" }

func First[T any](g Getter[T]) T { return g.Get() }

func Both[K comparable, V any](m map[K]V, g Getter[K]) V { return m[g.Get()] }

func main() {
	fmt.Println(First(box[int]{7}), First(named("hi")), First[float64](box[float64]{2.5}))
	fmt.Printf("%T %T\n", First(box[[]string]{[]string{"a"}}), First(named("x")))
	fmt.Println(Both(map[string]int{"k!": 3}, named("k")))
}
