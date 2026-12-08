package main

import (
	"fmt"
	"strings"
)

type Grid [][]bool

func parse(rows ...string) Grid {
	g := make(Grid, len(rows))
	for i, r := range rows {
		g[i] = make([]bool, len(r))
		for j, c := range r {
			g[i][j] = c == '#'
		}
	}
	return g
}

func (g Grid) alive(i, j int) bool {
	h, w := len(g), len(g[0])
	return g[(i+h)%h][(j+w)%w]
}

func (g Grid) Step() Grid {
	n := make(Grid, len(g))
	for i := range g {
		n[i] = make([]bool, len(g[i]))
		for j := range g[i] {
			count := 0
			for di := -1; di <= 1; di++ {
				for dj := -1; dj <= 1; dj++ {
					if (di != 0 || dj != 0) && g.alive(i+di, j+dj) {
						count++
					}
				}
			}
			n[i][j] = count == 3 || (count == 2 && g[i][j])
		}
	}
	return n
}

func (g Grid) String() string {
	var sb strings.Builder
	for _, row := range g {
		for _, c := range row {
			if c {
				sb.WriteByte('#')
			} else {
				sb.WriteByte('.')
			}
		}
		sb.WriteByte('\n')
	}
	return sb.String()
}

func main() {
	g := parse(
		".....",
		"..#..",
		"..#..",
		"..#..",
		".....",
	)
	fmt.Print(g)
	fmt.Println("--")
	g = g.Step()
	fmt.Print(g)
	fmt.Println("--")
	fmt.Print(g.Step())
}
