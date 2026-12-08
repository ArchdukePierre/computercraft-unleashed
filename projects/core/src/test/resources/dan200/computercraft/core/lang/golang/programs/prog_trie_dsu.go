package main

import (
	"fmt"
	"sort"
)

type Trie struct {
	children map[rune]*Trie
	end      bool
}

func NewTrie() *Trie { return &Trie{children: map[rune]*Trie{}} }

func (t *Trie) Insert(w string) {
	n := t
	for _, r := range w {
		c, ok := n.children[r]
		if !ok {
			c = NewTrie()
			n.children[r] = c
		}
		n = c
	}
	n.end = true
}

func (t *Trie) collect(prefix string, out *[]string) {
	if t.end {
		*out = append(*out, prefix)
	}
	keys := make([]rune, 0, len(t.children))
	for r := range t.children {
		keys = append(keys, r)
	}
	sort.Slice(keys, func(i, j int) bool { return keys[i] < keys[j] })
	for _, r := range keys {
		t.children[r].collect(prefix+string(r), out)
	}
}

func (t *Trie) WithPrefix(p string) []string {
	n := t
	for _, r := range p {
		n = n.children[r]
		if n == nil {
			return nil
		}
	}
	var out []string
	n.collect(p, &out)
	return out
}

type DSU struct{ parent, size []int }

func NewDSU(n int) *DSU {
	d := &DSU{make([]int, n), make([]int, n)}
	for i := range d.parent {
		d.parent[i], d.size[i] = i, 1
	}
	return d
}

func (d *DSU) Find(x int) int {
	for d.parent[x] != x {
		d.parent[x] = d.parent[d.parent[x]]
		x = d.parent[x]
	}
	return x
}

func (d *DSU) Union(a, b int) bool {
	ra, rb := d.Find(a), d.Find(b)
	if ra == rb {
		return false
	}
	if d.size[ra] < d.size[rb] {
		ra, rb = rb, ra
	}
	d.parent[rb] = ra
	d.size[ra] += d.size[rb]
	return true
}

func main() {
	t := NewTrie()
	for _, w := range []string{"car", "card", "care", "cat", "dog", "dot", "zebra", "café"} {
		t.Insert(w)
	}
	fmt.Println(t.WithPrefix("ca"))
	fmt.Println(t.WithPrefix("do"), t.WithPrefix("x"), len(t.WithPrefix("")))
	d := NewDSU(8)
	fmt.Println(d.Union(0, 1), d.Union(2, 3), d.Union(1, 3), d.Union(0, 2), d.Union(5, 6))
	groups := map[int][]int{}
	for i := 0; i < 8; i++ {
		r := d.Find(i)
		groups[r] = append(groups[r], i)
	}
	var sizes []int
	for _, g := range groups {
		sizes = append(sizes, len(g))
	}
	sort.Ints(sizes)
	fmt.Println(len(groups), sizes, d.Find(3) == d.Find(0), d.Find(4) == d.Find(5))
}
