package main

import (
	"fmt"
	"sort"
	"strings"
)

type Temp float64

func (t Temp) F() float64     { return float64(t)*9/5 + 32 }
func (t *Temp) Inc(d float64) { *t += Temp(d) }

type Op func(int, int) int

func (o Op) Apply(a, b int) int { return o(a, b) }

type Handler interface{ Handle(string) string }
type HandlerFunc func(string) string

func (f HandlerFunc) Handle(s string) string { return f(s) }

func chain(hs ...Handler) Handler {
	return HandlerFunc(func(s string) string {
		for _, h := range hs {
			s = h.Handle(s)
		}
		return s
	})
}

type byLen []string

func (b byLen) Len() int           { return len(b) }
func (b byLen) Less(i, j int) bool { return len(b[i]) < len(b[j]) }
func (b byLen) Swap(i, j int)      { b[i], b[j] = b[j], b[i] }

func main() {
	f := Temp.F
	inc := (*Temp).Inc
	t := Temp(100)
	inc(&t, 5)
	fmt.Println(f(t), f(0))
	g := t.F
	t = 0
	fmt.Println(g(), t.F())

	ops := map[string]Op{
		"add": func(a, b int) int { return a + b },
		"sub": func(a, b int) int { return a - b },
		"pow": func(a, b int) int {
			r := 1
			for ; b > 0; b-- {
				r *= a
			}
			return r
		},
	}
	names := make([]string, 0, len(ops))
	for k := range ops {
		names = append(names, k)
	}
	sort.Strings(names)
	for _, n := range names {
		fmt.Print(n, "=", ops[n].Apply(2, 10), " ")
	}
	fmt.Println()

	h := chain(HandlerFunc(strings.ToUpper), HandlerFunc(strings.TrimSpace), HandlerFunc(func(s string) string { return "<" + s + ">" }))
	fmt.Println(h.Handle("  hello  "))

	words := byLen{"banana", "kiwi", "apple", "fig"}
	sort.Sort(words)
	fmt.Println(words, sort.IsSorted(words))
	sort.Sort(sort.Reverse(words))
	fmt.Println(words)

	var fn func() int
	fmt.Println(fn == nil)
	counter := func() func() int {
		c := 0
		return func() int { c++; return c }
	}()
	counter()
	fmt.Println(counter(), counter())
}
