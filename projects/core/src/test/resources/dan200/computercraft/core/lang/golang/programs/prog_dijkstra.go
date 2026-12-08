package main

import (
	"container/heap"
	"fmt"
)

type Edge struct{ to, w int }

type Item struct{ node, dist int }
type PQ []Item

func (p PQ) Len() int { return len(p) }
func (p PQ) Less(i, j int) bool {
	return p[i].dist < p[j].dist || (p[i].dist == p[j].dist && p[i].node < p[j].node)
}
func (p PQ) Swap(i, j int) { p[i], p[j] = p[j], p[i] }
func (p *PQ) Push(x any)   { *p = append(*p, x.(Item)) }
func (p *PQ) Pop() any {
	old := *p
	n := len(old)
	it := old[n-1]
	*p = old[:n-1]
	return it
}

func dijkstra(g map[int][]Edge, src, n int) ([]int, []int) {
	const inf = 1 << 60
	dist := make([]int, n)
	prev := make([]int, n)
	for i := range dist {
		dist[i] = inf
		prev[i] = -1
	}
	dist[src] = 0
	pq := &PQ{{src, 0}}
	for pq.Len() > 0 {
		it := heap.Pop(pq).(Item)
		if it.dist > dist[it.node] {
			continue
		}
		for _, e := range g[it.node] {
			nd := it.dist + e.w
			if nd < dist[e.to] {
				dist[e.to] = nd
				prev[e.to] = it.node
				heap.Push(pq, Item{e.to, nd})
			}
		}
	}
	return dist, prev
}

func path(prev []int, to int) []int {
	var p []int
	for v := to; v != -1; v = prev[v] {
		p = append([]int{v}, p...)
	}
	return p
}

func main() {
	g := map[int][]Edge{}
	add := func(a, b, w int) {
		g[a] = append(g[a], Edge{b, w})
		g[b] = append(g[b], Edge{a, w})
	}
	add(0, 1, 7)
	add(0, 2, 9)
	add(0, 5, 14)
	add(1, 2, 10)
	add(1, 3, 15)
	add(2, 3, 11)
	add(2, 5, 2)
	add(3, 4, 6)
	add(4, 5, 9)
	dist, prev := dijkstra(g, 0, 7)
	for v := 0; v < 6; v++ {
		fmt.Println(v, dist[v], path(prev, v))
	}
	fmt.Println(dist[6] == 1<<60, dist[6], len(path(prev, 6)))
}
