package main

import (
	"fmt"
	"sort"
	"sync"
)

func main() {
	var wg sync.WaitGroup
	var mu sync.Mutex
	var seen []int
	for i := 0; i < 5; i++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			mu.Lock()
			seen = append(seen, i*i)
			mu.Unlock()
		}()
	}
	wg.Wait()
	sort.Ints(seen)
	fmt.Println(seen)

	var funcs []func() string
	for _, name := range []string{"a", "b", "c"} {
		funcs = append(funcs, func() string { return name + name })
	}
	for _, f := range funcs {
		fmt.Print(f(), " ")
	}
	fmt.Println()

	results := make(chan string, 3)
	for i, w := range []string{"x", "y", "z"} {
		go func() { results <- fmt.Sprint(i, w) }()
	}
	got := []string{<-results, <-results, <-results}
	sort.Strings(got)
	fmt.Println(got)

	counter := 0
	inc := func() int {
		counter++
		return counter
	}
	for i := range 3 {
		defer func() { fmt.Println("deferred", i, inc()) }()
	}
	acc := make([]func() int, 0)
	for i := 0; i < 3; i++ {
		acc = append(acc, func() int { i += 10; return i })
	}
	fmt.Println(acc[0](), acc[0](), acc[1](), acc[2]())
}
