package main

import "fmt"

type Counter struct{ n int }

func (c *Counter) Inc()    { c.n++ }
func (c Counter) Get() int { return c.n }

type Op func(int, int) int

func (o Op) apply(a, b int) int { return o(a, b) }

func main() {
	c := &Counter{}
	inc := c.Inc
	inc()
	inc()
	fmt.Println(c.Get())
	get := Counter.Get
	fmt.Println(get(*c))
	pinc := (*Counter).Inc
	pinc(c)
	fmt.Println(c.n)
	g := c.Get
	c.Inc()
	fmt.Println(g(), c.Get())
	add := Op(func(a, b int) int { return a + b })
	fmt.Println(add.apply(3, 4))
	fs := map[string]func(float64) float64{
		"double": func(x float64) float64 { return x * 2 },
		"half":   func(x float64) float64 { return x / 2 },
	}
	fmt.Println(fs["double"](3), fs["half"](3))
	var nilf func()
	fmt.Println(nilf == nil)
}
