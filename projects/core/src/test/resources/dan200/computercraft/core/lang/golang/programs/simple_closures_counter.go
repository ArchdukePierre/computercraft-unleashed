package main

import "fmt"

type Counter struct {
	counts map[string]int
	order  []string
}

func NewCounter() *Counter { return &Counter{counts: map[string]int{}} }

func (c *Counter) Add(key string) func() int {
	if _, ok := c.counts[key]; !ok {
		c.order = append(c.order, key)
	}
	return func() int {
		c.counts[key]++
		return c.counts[key]
	}
}

func main() {
	c := NewCounter()
	apple := c.Add("apple")
	pear := c.Add("pear")
	apple()
	apple()
	pear()
	fmt.Println(apple(), pear())
	for _, k := range c.order {
		fmt.Printf("%s=%d ", k, c.counts[k])
	}
	fmt.Println()
	makeMultiplier := func(m int) func(int) int {
		return func(x int) int { return x * m }
	}
	double, triple := makeMultiplier(2), makeMultiplier(3)
	fmt.Println(double(5), triple(5), double(triple(2)))
}
