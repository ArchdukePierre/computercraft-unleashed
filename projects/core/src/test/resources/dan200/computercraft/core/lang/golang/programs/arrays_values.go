package main

import "fmt"

type P struct{ X, Y int }

func modify(a [3]int)   { a[0] = 100 }
func modifyP(a *[3]int) { a[0] = 100 }

func main() {
	a := [3]int{1, 2, 3}
	modify(a)
	fmt.Println(a)
	modifyP(&a)
	fmt.Println(a)
	b := a
	b[1] = 200
	fmt.Println(a == b, a, b)
	grid := map[[2]int]string{{0, 0}: "origin", {1, 2}: "pt"}
	fmt.Println(grid[[2]int{1, 2}], len(grid))
	ps := map[P]int{{1, 2}: 3}
	ps[P{1, 2}]++
	fmt.Println(ps)
	arr2 := [...]string{2: "c", 0: "a"}
	fmt.Println(len(arr2), arr2)
	var m [2][2]P
	m[1][0].X = 5
	fmt.Println(m)
	s := a[:]
	s[2] = -1
	fmt.Println(a)
}
