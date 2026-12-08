package main

import "fmt"

func main() {
	const size = 11
	var grid [size][size]bool
	x, y, dir := size/2, size/2, 0
	dx := [4]int{0, 1, 0, -1}
	dy := [4]int{-1, 0, 1, 0}
	steps := 0
	for ; steps < 500; steps++ {
		if grid[y][x] {
			dir = (dir + 3) % 4
		} else {
			dir = (dir + 1) % 4
		}
		grid[y][x] = !grid[y][x]
		x += dx[dir]
		y += dy[dir]
		if x < 0 || x >= size || y < 0 || y >= size {
			break
		}
	}
	black := 0
	for _, row := range grid {
		line := make([]byte, 0, size)
		for _, c := range row {
			if c {
				line = append(line, '#')
				black++
			} else {
				line = append(line, '.')
			}
		}
		fmt.Println(string(line))
	}
	fmt.Println("steps", steps, "black", black, "ant", x, y, dir)
}
