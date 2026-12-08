package main

import "fmt"

func spiral(m [][]int) []int {
	var out []int
	if len(m) == 0 {
		return out
	}
	top, bottom, left, right := 0, len(m)-1, 0, len(m[0])-1
	for top <= bottom && left <= right {
		for c := left; c <= right; c++ {
			out = append(out, m[top][c])
		}
		top++
		for r := top; r <= bottom; r++ {
			out = append(out, m[r][right])
		}
		right--
		if top <= bottom {
			for c := right; c >= left; c-- {
				out = append(out, m[bottom][c])
			}
			bottom--
		}
		if left <= right {
			for r := bottom; r >= top; r-- {
				out = append(out, m[r][left])
			}
			left++
		}
	}
	return out
}

func rotate(m [][]int) [][]int {
	n, k := len(m), len(m[0])
	out := make([][]int, k)
	for i := range out {
		out[i] = make([]int, n)
		for j := range out[i] {
			out[i][j] = m[n-1-j][i]
		}
	}
	return out
}

func main() {
	m := [][]int{{1, 2, 3, 4}, {5, 6, 7, 8}, {9, 10, 11, 12}}
	fmt.Println(spiral(m))
	r := rotate(m)
	fmt.Println(r, len(r), len(r[0]))
	fmt.Println(spiral(r))
	fmt.Println(spiral([][]int{{7}}), spiral(nil), len(spiral([][]int{{1, 2}, {3, 4}})))
	var id [4][4]int
	for i := range id {
		id[i][i] = 1
		id[i][3-i] += 2
	}
	fmt.Println(id)
}
