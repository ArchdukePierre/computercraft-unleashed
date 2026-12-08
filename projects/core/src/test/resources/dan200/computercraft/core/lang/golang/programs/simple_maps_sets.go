package main

import (
	"fmt"
	"sort"
)

type Set map[string]struct{}

func (s Set) Add(v string)      { s[v] = struct{}{} }
func (s Set) Has(v string) bool { _, ok := s[v]; return ok }
func (s Set) Sorted() []string {
	out := make([]string, 0, len(s))
	for k := range s {
		out = append(out, k)
	}
	sort.Strings(out)
	return out
}

func intersect(a, b Set) Set {
	out := Set{}
	for k := range a {
		if b.Has(k) {
			out.Add(k)
		}
	}
	return out
}

func main() {
	a, b := Set{}, Set{}
	for _, v := range []string{"go", "lua", "rust"} {
		a.Add(v)
	}
	for _, v := range []string{"lua", "c", "go"} {
		b.Add(v)
	}
	fmt.Println(intersect(a, b).Sorted(), len(a), a.Has("c"))
	inv := map[int][]string{}
	ages := map[string]int{"ann": 30, "bob": 25, "cy": 30}
	for name, age := range ages {
		inv[age] = append(inv[age], name)
	}
	for _, names := range inv {
		sort.Strings(names)
	}
	fmt.Println(inv)
	grid := map[[2]int]bool{}
	grid[[2]int{1, 2}] = true
	fmt.Println(grid[[2]int{1, 2}], grid[[2]int{2, 1}])
}
