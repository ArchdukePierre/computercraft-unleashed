package main

import (
	"fmt"
	"sort"
	"strings"
)

type pos struct{ x, y int }

type Turtle struct {
	p     pos
	dir   int
	fuel  int
	dug   int
	world map[pos]rune
	trail map[pos]bool
}

var dirs = [4]pos{{0, -1}, {1, 0}, {0, 1}, {-1, 0}}

func (t *Turtle) Run(cmds string) error {
	for i, c := range cmds {
		switch c {
		case 'F':
			if t.fuel == 0 {
				return fmt.Errorf("out of fuel at command %d", i)
			}
			next := pos{t.p.x + dirs[t.dir].x, t.p.y + dirs[t.dir].y}
			if t.world[next] == '#' {
				t.world[next] = '.'
				t.dug++
			}
			t.p = next
			t.fuel--
			t.trail[next] = true
		case 'L':
			t.dir = (t.dir + 3) % 4
		case 'R':
			t.dir = (t.dir + 1) % 4
		default:
			return fmt.Errorf("unknown command %q", c)
		}
	}
	return nil
}

func main() {
	rows := []string{
		"#####",
		"#...#",
		"#.#.#",
		"#...#",
		"#####",
	}
	world := map[pos]rune{}
	for y, r := range rows {
		for x, c := range r {
			world[pos{x, y}] = c
		}
	}
	t := &Turtle{p: pos{1, 1}, dir: 1, fuel: 20, world: world, trail: map[pos]bool{{1, 1}: true}}
	err := t.Run("FFRFFRFFRFRFFFLFX")
	fmt.Println("error:", err)
	fmt.Println("at", t.p, "facing", t.dir, "fuel", t.fuel, "dug", t.dug)
	for y := range rows {
		var b strings.Builder
		for x := range rows[y] {
			p := pos{x, y}
			switch {
			case p == t.p:
				b.WriteRune('T')
			case t.trail[p]:
				b.WriteRune('*')
			default:
				b.WriteRune(world[p])
			}
		}
		fmt.Println(b.String())
	}
	var visited []string
	for p := range t.trail {
		visited = append(visited, fmt.Sprintf("%d,%d", p.x, p.y))
	}
	sort.Strings(visited)
	fmt.Println(len(visited), visited[:3])
}
