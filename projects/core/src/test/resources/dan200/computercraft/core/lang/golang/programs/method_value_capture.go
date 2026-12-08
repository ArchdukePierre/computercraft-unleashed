package main

import "fmt"

type Counter struct{ n int }

func (c Counter) Value() int { return c.n }
func (c *Counter) Inc()     { c.n++ }

type Valuer interface{ Value() int }

func main() {
	c := Counter{1}
	v := c.Value
	inc := c.Inc
	inc()
	inc()
	fmt.Println(c.n, v(), c.Value())
	var vi Valuer = c
	c.n = 100
	fmt.Println(vi.Value(), c.Value())
	pc := &c
	pv := pc.Value
	pc.n = 200
	fmt.Println(pv(), pc.Value())
	fs := []func(){}
	cs := []Counter{{1}, {2}}
	for i := range cs {
		fs = append(fs, cs[i].Inc)
	}
	for _, f := range fs {
		f()
	}
	fmt.Println(cs)
	g := (*Counter).Inc
	g(&cs[0])
	h := Counter.Value
	fmt.Println(h(cs[0]), cs[0].n)
	var iv Valuer = &cs[1]
	cs[1].n = 50
	fmt.Println(iv.Value())
	m := map[string]Counter{"a": {5}}
	mv := m["a"].Value
	m["a"] = Counter{6}
	fmt.Println(mv(), m["a"].Value())
}
