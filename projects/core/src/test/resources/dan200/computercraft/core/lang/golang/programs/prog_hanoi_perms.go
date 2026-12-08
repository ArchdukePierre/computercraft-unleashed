package main

import (
	"fmt"
	"sort"
	"strings"
)

func hanoi(n int, from, to, via string, moves *[]string) {
	if n == 0 {
		return
	}
	hanoi(n-1, from, via, to, moves)
	*moves = append(*moves, fmt.Sprintf("%d:%s->%s", n, from, to))
	hanoi(n-1, via, to, from, moves)
}

func nextPerm(a []byte) bool {
	i := len(a) - 2
	for i >= 0 && a[i] >= a[i+1] {
		i--
	}
	if i < 0 {
		return false
	}
	j := len(a) - 1
	for a[j] <= a[i] {
		j--
	}
	a[i], a[j] = a[j], a[i]
	for l, r := i+1, len(a)-1; l < r; l, r = l+1, r-1 {
		a[l], a[r] = a[r], a[l]
	}
	return true
}

func combos(items []string, k int) [][]string {
	var out [][]string
	var cur []string
	var rec func(start int)
	rec = func(start int) {
		if len(cur) == k {
			out = append(out, append([]string(nil), cur...))
			return
		}
		for i := start; i < len(items); i++ {
			cur = append(cur, items[i])
			rec(i + 1)
			cur = cur[:len(cur)-1]
		}
	}
	rec(0)
	return out
}

func main() {
	var moves []string
	hanoi(3, "A", "C", "B", &moves)
	fmt.Println(len(moves), strings.Join(moves, " "))
	var m10 []string
	hanoi(10, "A", "C", "B", &m10)
	fmt.Println(len(m10), m10[511], m10[len(m10)-1])
	a := []byte("bca")
	sort.Slice(a, func(i, j int) bool { return a[i] < a[j] })
	var perms []string
	for {
		perms = append(perms, string(a))
		if !nextPerm(a) {
			break
		}
	}
	fmt.Println(perms)
	fmt.Println(combos([]string{"w", "x", "y", "z"}, 2))
	n := 0
	b := []byte("aabb")
	for ok := true; ok; ok = nextPerm(b) {
		n++
	}
	fmt.Println(n, string(b))
}
