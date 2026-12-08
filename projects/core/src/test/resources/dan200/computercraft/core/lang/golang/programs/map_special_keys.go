package main

import (
	"fmt"
	"math"
	"sort"
)

type key struct {
	name string
	pos  [2]int
}

func main() {
	m := map[any]int{}
	m[1] = 1
	m[int64(1)] = 2
	m[1.0] = 3
	m["1"] = 4
	m[true] = 5
	m[key{"a", [2]int{1, 2}}] = 6
	fmt.Println(len(m), m[1], m[int64(1)], m[float64(1)], m["1"], m[key{"a", [2]int{1, 2}}], m[key{"a", [2]int{2, 1}}])
	var ip *int
	m[ip] = 7
	x := 5
	m[&x] = 8
	fmt.Println(len(m), m[(*int)(nil)], m[&x])

	f := map[float64]string{}
	nan := math.NaN()
	f[nan] = "a"
	f[nan] = "b"
	f[0.0] = "zero"
	f[math.Copysign(0, -1)] = "negzero"
	_, found := f[nan]
	fmt.Println(len(f), found, f[0])
	delete(f, nan)
	fmt.Println(len(f))
	clear(f)
	fmt.Println(len(f))

	grid := map[key]bool{}
	grid[key{"x", [2]int{0, 0}}] = true
	k := key{"x", [2]int{0, 0}}
	fmt.Println(grid[k], grid[key{"x", [2]int{0, 1}}])
	k.pos[1] = 1
	grid[k] = true
	keys := make([]string, 0)
	for kk := range grid {
		keys = append(keys, fmt.Sprint(kk))
	}
	sort.Strings(keys)
	fmt.Println(keys)

	counts := map[rune]int{}
	for _, r := range "hello, wörld" {
		counts[r]++
	}
	fmt.Println(counts['l'], counts['ö'], counts['z'], len(counts))
	byLen := map[int][]string{}
	for _, w := range []string{"go", "lua", "c", "rust", "zig", "js"} {
		byLen[len(w)] = append(byLen[len(w)], w)
	}
	fmt.Println(byLen)
	nested := map[string]map[string]int{}
	add := func(a, b string) {
		if nested[a] == nil {
			nested[a] = map[string]int{}
		}
		nested[a][b]++
	}
	add("x", "y")
	add("x", "y")
	add("x", "z")
	add("w", "y")
	fmt.Println(nested, len(nested["x"]), nested["q"]["r"])
}
