package main

import "fmt"

func appendTo(s []int, v int) []int { return append(s, v) }

func main() {
	a := make([]int, 3, 4)
	b := appendTo(a, 1)
	c := appendTo(a, 2)
	fmt.Println(a, b, c, b[3] == c[3])
	d := []int{1, 2, 3}
	e := appendTo(d, 4)
	e[0] = 100
	fmt.Println(d, e)
	f := d[:2]
	f = append(f, 99)
	fmt.Println(d, f)
	g := d[:2:2]
	g = append(g, 77)
	fmt.Println(d, g)
	var s []string
	s = append(s, "a", "b")
	s = append(s, s...)
	fmt.Println(s, len(s), cap(s))
	m := map[string][]int{}
	m["k"] = append(m["k"], 1)
	m["k"] = append(m["k"], 2)
	fmt.Println(m)
	matrix := make([][]int, 2)
	row := []int{0, 0}
	matrix[0] = row
	matrix[1] = row
	matrix[0][0] = 5
	fmt.Println(matrix)
	copy(d, []int{7, 8, 9, 10})
	fmt.Println(d)
	x := []int{1, 2, 3, 4, 5}
	x = append(x[:1], x[2:]...)
	fmt.Println(x, len(x), cap(x))
}
