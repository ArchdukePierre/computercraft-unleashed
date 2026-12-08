package main

import (
	"fmt"
	"math"
)

func main() {
	fmt.Println(min(3, 1, 2), max(3, 1, 2), min(2.5, 1), max("b", "a", "c"))
	x, y := 7, -2
	fmt.Println(min(x, y), max(x, y, 10))
	fmt.Println(math.IsNaN(min(math.NaN(), 1)), max(-0.0, 0.0))
	s := []int{1, 2, 3}
	clear(s)
	fmt.Println(s, len(s))
	m := map[string]int{"a": 1, "b": 2}
	clear(m)
	fmt.Println(m, len(m))
	c := complex(3, 4)
	fmt.Println(real(c), imag(c), c*c, c/complex(0, 1))
	var f32 float32 = 1.1
	fmt.Println(f32*f32, float64(f32))
	n := copy(s, []int{9, 8})
	fmt.Println(n, s)
	p := new(int)
	*p = 5
	q := new(struct{ a, b string })
	q.a = "x"
	fmt.Println(*p, *q)
	arr := make([]string, 2, 5)
	fmt.Println(len(arr), cap(arr), arr)
	ch := make(chan int, 3)
	ch <- 1
	fmt.Println(len(ch), cap(ch))
	print("")
}
