package main

import "fmt"

func main() {
	var s []int
	fmt.Println(s, len(s), cap(s), s == nil)
	for i := 0; i < 10; i++ {
		s = append(s, i)
		fmt.Print(cap(s), " ")
	}
	fmt.Println()
	t := s[2:5]
	fmt.Println(t, len(t), cap(t))
	t[0] = 100
	fmt.Println(s[2])
	u := s[2:4:5]
	fmt.Println(u, len(u), cap(u))
	u = append(u, 200)
	fmt.Println(s[4])
	u = append(u, 300)
	u[0] = -1
	fmt.Println(s[2], u)
	e := []int{}
	fmt.Println(e == nil, len(e))
	c := make([]int, 3, 10)
	n := copy(c, []int{1, 2, 3, 4})
	fmt.Println(n, c)
	b := []byte("hello")
	copy(b[1:], "EL")
	fmt.Println(string(b))
	m2 := [][]int{{1, 2}, {3}}
	m2[1] = append(m2[1], 4)
	fmt.Println(m2, len(m2[1]))
	arr := [5]int{1, 2, 3}
	sl := arr[1:3]
	sl[0] = 20
	fmt.Println(arr, sl)
	brr := arr
	brr[0] = 99
	fmt.Println(arr[0], brr[0])
	fmt.Println(s[len(s)-1], s[:0], s[8:])
	strs := make([]string, 2)
	fmt.Printf("%q %d\n", strs, len(strs))
	var grid [2][3]int
	grid[1][2] = 5
	fmt.Println(grid)
}
