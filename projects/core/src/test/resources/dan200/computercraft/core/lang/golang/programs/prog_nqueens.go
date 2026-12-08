package main

import (
	"fmt"
	"strings"
)

func solve(n, row int, cols, d1, d2 []bool, pos []int, count *int, first *[]int) {
	if row == n {
		*count++
		if *first == nil {
			*first = append([]int(nil), pos...)
		}
		return
	}
	for c := 0; c < n; c++ {
		if cols[c] || d1[row+c] || d2[row-c+n-1] {
			continue
		}
		cols[c], d1[row+c], d2[row-c+n-1] = true, true, true
		pos[row] = c
		solve(n, row+1, cols, d1, d2, pos, count, first)
		cols[c], d1[row+c], d2[row-c+n-1] = false, false, false
	}
}

func queens(n int) (int, []int) {
	count := 0
	var first []int
	solve(n, 0, make([]bool, n), make([]bool, 2*n), make([]bool, 2*n), make([]int, n), &count, &first)
	return count, first
}

func main() {
	for n := 1; n <= 8; n++ {
		c, _ := queens(n)
		fmt.Printf("%d:%d ", n, c)
	}
	fmt.Println()
	_, sol := queens(6)
	for _, c := range sol {
		fmt.Println(strings.Repeat(". ", c) + "Q" + strings.Repeat(" .", 6-c-1))
	}
}
