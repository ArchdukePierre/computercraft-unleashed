package main

import (
	"fmt"
	"maps"
	"slices"
	"strings"
)

type person struct {
	name string
	age  int
}

func main() {
	xs := []int{5, 2, 8, 2, 9, 1}
	slices.Sort(xs)
	fmt.Println(xs, slices.Index(xs, 8), slices.Contains(xs, 7))
	i, found := slices.BinarySearch(xs, 5)
	j, found2 := slices.BinarySearch(xs, 6)
	fmt.Println(i, found, j, found2)
	xs = slices.Insert(xs, 2, 100, 101)
	fmt.Println(xs)
	xs = slices.Delete(xs, 1, 3)
	fmt.Println(xs, len(xs))
	ys := slices.Compact([]int{1, 1, 2, 2, 2, 3, 1})
	fmt.Println(ys, slices.Max(ys), slices.Min(ys))
	zs := slices.Clone(ys)
	slices.Reverse(zs)
	fmt.Println(zs, ys, slices.Equal(ys, zs), slices.Equal(ys, slices.Clone(ys)))
	people := []person{{"ann", 30}, {"bob", 25}, {"cy", 30}, {"dee", 25}}
	slices.SortStableFunc(people, func(a, b person) int { return a.age - b.age })
	fmt.Println(people)
	idx := slices.IndexFunc(people, func(p person) bool { return strings.HasPrefix(p.name, "c") })
	fmt.Println(idx, slices.ContainsFunc(people, func(p person) bool { return p.age > 40 }))
	m := map[string]int{"a": 1, "b": 2, "c": 3}
	m2 := maps.Clone(m)
	m2["d"] = 4
	fmt.Println(len(m), len(m2), maps.Equal(m, m2))
	maps.DeleteFunc(m2, func(k string, v int) bool { return v%2 == 0 })
	fmt.Println(m2)
	maps.Copy(m2, map[string]int{"a": 10, "z": 26})
	fmt.Println(m2)
	keys := make([]string, 0)
	for k := range m2 {
		keys = append(keys, k)
	}
	slices.Sort(keys)
	fmt.Println(keys, slices.IndexFunc(keys, func(s string) bool { return s > "b" }))
	grow := slices.Grow([]int{1}, 10)
	fmt.Println(len(grow), cap(grow) >= 11)
	fmt.Println(slices.Concat([]int{1}, []int{2, 3}, nil, []int{4}))
}
