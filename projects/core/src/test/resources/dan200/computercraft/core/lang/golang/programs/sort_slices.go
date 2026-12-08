package main

import (
	"fmt"
	"maps"
	"slices"
	"sort"
	"strings"
)

type byLen []string

func (b byLen) Len() int           { return len(b) }
func (b byLen) Less(i, j int) bool { return len(b[i]) < len(b[j]) }
func (b byLen) Swap(i, j int)      { b[i], b[j] = b[j], b[i] }

func main() {
	words := []string{"banana", "kiwi", "apple", "fig", "cherry"}
	sort.Sort(byLen(words))
	fmt.Println(words)
	sort.Strings(words)
	fmt.Println(words, sort.StringsAreSorted(words))
	sort.Sort(sort.Reverse(sort.StringSlice(words)))
	fmt.Println(words)
	nums := []int{5, 1, 4, 2, 3}
	sort.Sort(sort.Reverse(sort.IntSlice(nums)))
	fmt.Println(nums)
	idx := sort.SearchInts([]int{1, 3, 5, 7}, 5)
	fmt.Println(idx, sort.Search(100, func(i int) bool { return i*i >= 50 }))
	s := []int{3, 1, 2}
	slices.Sort(s)
	fmt.Println(s, slices.Max(s), slices.Min(s), slices.Index(s, 2), slices.Contains(s, 9))
	s2 := slices.Clone(s)
	s2[0] = 100
	fmt.Println(s, s2, slices.Equal(s, s2))
	s = slices.Insert(s, 1, 10, 11)
	fmt.Println(s)
	s = slices.Delete(s, 0, 2)
	fmt.Println(s)
	slices.Reverse(s)
	fmt.Println(s, slices.Compact([]int{1, 1, 2, 2, 2, 3, 1}))
	i, found := slices.BinarySearch([]string{"a", "c", "e"}, "d")
	fmt.Println(i, found)
	m := map[string]int{"x": 1, "y": 2, "z": 3}
	m2 := maps.Clone(m)
	delete(m2, "x")
	fmt.Println(len(m), len(m2), maps.Equal(m, m2))
	fmt.Println(slices.IndexFunc(words, func(w string) bool { return strings.HasPrefix(w, "c") }))
}
