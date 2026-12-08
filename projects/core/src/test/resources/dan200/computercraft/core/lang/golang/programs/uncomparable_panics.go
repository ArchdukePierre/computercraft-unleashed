package main

import "fmt"

func try(name string, f func()) {
	defer func() {
		fmt.Println(name, "->", recover())
	}()
	f()
}

type S struct {
	tags []string
}

func main() {
	var a, b any = []int{1}, []int{1}
	try("compare slices in interfaces", func() { fmt.Println(a == b) })
	var c, d any = 1, "1"
	try("different types", func() { fmt.Println(c == d) })
	try("map key slice", func() {
		m := map[any]bool{}
		m[[]int{1}] = true
	})
	try("map key func", func() {
		m := map[any]int{}
		m[func() {}] = 1
	})
	try("struct with slice", func() {
		var x, y any = S{}, S{}
		fmt.Println(x == y)
	})
	try("map value lookup", func() {
		m := map[any]int{1: 1}
		fmt.Println(m[[]string{"a"}])
	})
	var e1, e2 any = [2]any{1, 2}, [2]any{1, 2}
	try("arrays of any", func() { fmt.Println(e1 == e2) })
	var e3, e4 any = [1]any{[]int{}}, [1]any{[]int{}}
	try("array holding slice", func() { fmt.Println(e3 == e4) })
}
