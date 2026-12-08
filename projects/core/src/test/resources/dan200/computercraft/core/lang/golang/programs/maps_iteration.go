package main

import (
	"fmt"
	"sort"
)

type Employee struct {
	Name string
	Dept string
	Pay  int
}

func main() {
	staff := []Employee{
		{"Ann", "eng", 120}, {"Bob", "ops", 90}, {"Cy", "eng", 100}, {"Di", "ops", 95}, {"Ed", "hr", 70},
	}
	byDept := map[string][]Employee{}
	totals := map[string]int{}
	for _, e := range staff {
		byDept[e.Dept] = append(byDept[e.Dept], e)
		totals[e.Dept] += e.Pay
	}
	depts := make([]string, 0, len(byDept))
	for d := range byDept {
		depts = append(depts, d)
	}
	sort.Strings(depts)
	for _, d := range depts {
		names := []string{}
		for _, e := range byDept[d] {
			names = append(names, e.Name)
		}
		fmt.Printf("%-4s %3d %v\n", d, totals[d], names)
	}
	fmt.Println(totals)
	ptrs := map[string]*Employee{}
	for i := range staff {
		ptrs[staff[i].Name] = &staff[i]
	}
	ptrs["Ann"].Pay += 5
	fmt.Println(staff[0].Pay)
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
	fmt.Println(nested, len(nested["x"]), nested["q"]["r"])
	m := map[int]string{3: "c", 1: "a", 2: "b"}
	for k := range m {
		if k%2 == 1 {
			delete(m, k)
		}
	}
	fmt.Println(m)
}
