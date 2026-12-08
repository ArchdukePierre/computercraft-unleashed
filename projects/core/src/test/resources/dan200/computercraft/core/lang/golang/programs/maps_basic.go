package main

import "fmt"

func main() {
	m := map[string]int{"one": 1, "two": 2}
	m["three"] = 3
	fmt.Println(m, len(m))
	v, ok := m["two"]
	fmt.Println(v, ok)
	v, ok = m["four"]
	fmt.Println(v, ok)
	delete(m, "one")
	delete(m, "nope")
	fmt.Println(m)
	var nm map[string]bool
	fmt.Println(nm == nil, len(nm), nm["x"])
	counts := map[rune]int{}
	for _, r := range "hello world" {
		counts[r]++
	}
	fmt.Println(counts['l'], counts['o'], counts['z'])
	type key struct{ a, b int }
	km := map[key]string{{1, 2}: "x", {3, 4}: "y"}
	fmt.Println(km[key{1, 2}], km[key{3, 4}], km)
	mm := map[int][]string{}
	mm[1] = append(mm[1], "a")
	mm[1] = append(mm[1], "b")
	fmt.Println(mm)
	fm := map[float64]string{2.5: "a", -1: "b"}
	fmt.Println(fm)
	bm := map[bool]int{true: 1, false: 0}
	fmt.Println(bm)
	clear(m)
	fmt.Println(m, len(m))
	im := map[interface{}]int{1: 1, "a": 2, 2.5: 3}
	fmt.Println(len(im), im[1], im["a"], im[2.5])
}
