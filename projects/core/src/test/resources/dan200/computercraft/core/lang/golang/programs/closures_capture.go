package main

import "fmt"

func makeAdders() []func(int) int {
	var fs []func(int) int
	for _, n := range []int{1, 10, 100} {
		fs = append(fs, func(x int) int { return x + n })
	}
	return fs
}

func memoize(f func(int) int) func(int) int {
	cache := map[int]int{}
	calls := 0
	return func(n int) int {
		if v, ok := cache[n]; ok {
			return v
		}
		calls++
		v := f(n)
		cache[n] = v
		fmt.Println("computed", n, "calls", calls)
		return v
	}
}

func main() {
	for _, f := range makeAdders() {
		fmt.Print(f(1), " ")
	}
	fmt.Println()
	sq := memoize(func(n int) int { return n * n })
	fmt.Println(sq(4), sq(4), sq(5))
	x := 0
	incr := func() int { x++; return x }
	a, b, c := incr(), incr(), incr()
	fmt.Println(a, b, c, x)
	var wrappers []func()
	for i := range 3 {
		defer func() { fmt.Println("deferred i =", i) }()
		wrappers = append(wrappers, func() { fmt.Print(i * i, ";") })
	}
	for _, w := range wrappers {
		w()
	}
	fmt.Println()
	counter := func() func() int {
		c := 0
		return func() int { c += 2; return c }
	}()
	counter()
	fmt.Println(counter(), counter())
}
