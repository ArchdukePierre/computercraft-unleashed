package main

import (
	"fmt"
	"sync"
)

func sumPart(nums []int, out chan<- int) {
	s := 0
	for _, n := range nums {
		s += n
	}
	out <- s
}

func main() {
	nums := make([]int, 1000)
	for i := range nums {
		nums[i] = i + 1
	}
	out := make(chan int)
	parts := 4
	size := len(nums) / parts
	for p := 0; p < parts; p++ {
		go sumPart(nums[p*size:(p+1)*size], out)
	}
	total := 0
	for p := 0; p < parts; p++ {
		total += <-out
	}
	fmt.Println(total)
	var mu sync.Mutex
	var wg sync.WaitGroup
	squares := map[int]int{}
	for i := 1; i <= 5; i++ {
		wg.Add(1)
		go func(n int) {
			defer wg.Done()
			mu.Lock()
			squares[n] = n * n
			mu.Unlock()
		}(i)
	}
	wg.Wait()
	fmt.Println(squares)
}
