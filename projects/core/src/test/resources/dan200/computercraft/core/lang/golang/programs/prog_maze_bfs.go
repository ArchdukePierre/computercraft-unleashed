package main

import "fmt"

type P struct{ r, c int }

func main() {
	maze := []string{
		"S.#.......",
		".##.####.#",
		"......##..",
		"#.#..#.##.",
		"..#.##...#",
		".##....#.E",
	}
	h, w := len(maze), len(maze[0])
	var start, end P
	grid := make([][]byte, h)
	for r := range maze {
		grid[r] = []byte(maze[r])
		for c := 0; c < w; c++ {
			switch maze[r][c] {
			case 'S':
				start = P{r, c}
			case 'E':
				end = P{r, c}
			}
		}
	}
	prev := map[P]P{}
	seen := map[P]bool{start: true}
	queue := []P{start}
	dirs := []P{{0, 1}, {1, 0}, {0, -1}, {-1, 0}}
	for len(queue) > 0 {
		cur := queue[0]
		queue = queue[1:]
		if cur == end {
			break
		}
		for _, d := range dirs {
			n := P{cur.r + d.r, cur.c + d.c}
			if n.r < 0 || n.r >= h || n.c < 0 || n.c >= w || grid[n.r][n.c] == '#' || seen[n] {
				continue
			}
			seen[n] = true
			prev[n] = cur
			queue = append(queue, n)
		}
	}
	if !seen[end] {
		fmt.Println("no path")
		return
	}
	steps := 0
	for p := prev[end]; p != start; p = prev[p] {
		grid[p.r][p.c] = '*'
		steps++
	}
	fmt.Println("steps:", steps+1)
	for _, row := range grid {
		fmt.Println(string(row))
	}
}
