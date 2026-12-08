package main

import (
	"cmp"
	"fmt"
	"maps"
	"slices"
	"strings"
)

type P struct {
	Name string
	Age  int
}

func main() {
	people := []P{{"Ann", 30}, {"Bob", 25}, {"Cy", 30}, {"Al", 25}}
	slices.SortStableFunc(people, func(a, b P) int { return cmp.Compare(a.Age, b.Age) })
	fmt.Println(people)
	slices.SortFunc(people, func(a, b P) int {
		return cmp.Or(cmp.Compare(b.Age, a.Age), strings.Compare(a.Name, b.Name))
	})
	fmt.Println(people)
	i, found := slices.BinarySearchFunc(people, 25, func(p P, age int) int { return cmp.Compare(age, p.Age) })
	fmt.Println(i, found)
	fmt.Println(slices.MaxFunc(people, func(a, b P) int { return cmp.Compare(len(a.Name), len(b.Name)) }))
	fmt.Println(slices.ContainsFunc(people, func(p P) bool { return p.Age > 29 }))
	fmt.Println(slices.Concat([]int{1}, []int{2, 3}, nil, []int{4}))
	idx := slices.IndexFunc(people, func(p P) bool { return p.Name == "Cy" })
	fmt.Println(idx, slices.Equal([]string{"a"}, []string{"a"}))
	m := map[string]int{"a": 1, "b": 2, "c": 3}
	maps.DeleteFunc(m, func(k string, v int) bool { return v%2 == 1 })
	fmt.Println(m)
	dst := map[string]int{"x": 9}
	maps.Copy(dst, map[string]int{"y": 8, "x": 7})
	fmt.Println(dst)
	fmt.Println(cmp.Compare("a", "b"), cmp.Less(2, 1), cmp.Or(0, 0, 5, 6), cmp.Or("", "z"))
	nums := []int{5, 2, 8, 2}
	sorted := slices.Clone(nums)
	slices.Sort(sorted)
	fmt.Println(slices.Index(nums, 2), slices.Compact(sorted))
}
