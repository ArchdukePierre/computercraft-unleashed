package main

import (
	"fmt"
	"sort"
)

func topo(deps map[string][]string) ([]string, error) {
	indeg := map[string]int{}
	users := map[string][]string{}
	for n, ds := range deps {
		if _, ok := indeg[n]; !ok {
			indeg[n] = 0
		}
		for _, d := range ds {
			if _, ok := indeg[d]; !ok {
				indeg[d] = 0
			}
			indeg[n]++
			users[d] = append(users[d], n)
		}
	}
	var ready []string
	for n, k := range indeg {
		if k == 0 {
			ready = append(ready, n)
		}
	}
	var order []string
	for len(ready) > 0 {
		sort.Strings(ready)
		n := ready[0]
		ready = ready[1:]
		order = append(order, n)
		for _, u := range users[n] {
			indeg[u]--
			if indeg[u] == 0 {
				ready = append(ready, u)
			}
		}
	}
	if len(order) != len(indeg) {
		return order, fmt.Errorf("cycle among %d items", len(indeg)-len(order))
	}
	return order, nil
}

func main() {
	deps := map[string][]string{
		"app":   {"lib", "ui", "net"},
		"ui":    {"lib", "gfx"},
		"net":   {"lib"},
		"gfx":   {"math"},
		"lib":   {"math"},
		"tests": {"app"},
	}
	order, err := topo(deps)
	fmt.Println(order, err)
	deps["math"] = []string{"tests"}
	order, err = topo(deps)
	fmt.Println(order, err, order == nil)
}
