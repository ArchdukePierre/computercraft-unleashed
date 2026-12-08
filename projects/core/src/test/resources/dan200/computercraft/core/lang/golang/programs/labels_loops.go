package main

import "fmt"

func find(grid [][]int, target int) (int, int) {
search:
	for i, row := range grid {
		for j, v := range row {
			if v == target {
				fmt.Println("found at", i, j)
				break search
			}
			if v > target {
				continue search
			}
		}
	}
	return -1, -1
}

func main() {
	grid := [][]int{{1, 2, 9}, {3, 4, 5}, {6, 7, 8}}
	find(grid, 5)
	count := 0
outer:
	for i := 0; i < 5; i++ {
		switch {
		case i == 1:
			continue outer
		case i == 3:
			break outer
		}
		count += 10
		select {
		default:
			if i == 2 {
				break
			}
			count++
		}
	}
	fmt.Println(count)
	i := 0
again:
	i++
	if i < 5 {
		goto again
	}
	fmt.Println(i)
}
