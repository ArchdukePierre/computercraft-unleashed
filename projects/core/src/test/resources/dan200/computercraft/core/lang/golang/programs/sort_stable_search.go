package main

import (
	"fmt"
	"sort"
	"strings"
)

type rec struct {
	name  string
	score int
}

type byScore []rec

func (b byScore) Len() int           { return len(b) }
func (b byScore) Less(i, j int) bool { return b[i].score > b[j].score }
func (b byScore) Swap(i, j int)      { b[i], b[j] = b[j], b[i] }

func main() {
	rs := []rec{{"a", 3}, {"b", 1}, {"c", 3}, {"d", 2}, {"e", 1}, {"f", 3}}
	st := append([]rec(nil), rs...)
	sort.Stable(byScore(st))
	fmt.Println(st)
	sort.SliceStable(rs, func(i, j int) bool { return rs[i].score < rs[j].score })
	fmt.Println(rs)
	xs := []int{1, 3, 5, 7, 9, 11}
	fmt.Println(sort.SearchInts(xs, 7), sort.SearchInts(xs, 8), sort.SearchInts(xs, 100))
	i := sort.Search(len(xs), func(i int) bool { return xs[i]*xs[i] > 30 })
	fmt.Println(i, xs[i])
	words := strings.Fields("pear Apple fig banana apple Fig")
	sort.Strings(words)
	fmt.Println(words, sort.StringsAreSorted(words))
	sort.Slice(words, func(i, j int) bool {
		a, b := strings.ToLower(words[i]), strings.ToLower(words[j])
		if a != b {
			return a < b
		}
		return words[i] < words[j]
	})
	fmt.Println(words)
	fl := []float64{2.5, -1, 3.75, 0}
	sort.Float64s(fl)
	fmt.Println(fl, sort.SearchFloat64s(fl, 3))
	sort.Sort(sort.Reverse(sort.IntSlice(xs)))
	fmt.Println(xs)
	idx, found := sort.Find(len(words), func(i int) int { return strings.Compare("fig", strings.ToLower(words[i])) })
	fmt.Println(idx, found)
}
