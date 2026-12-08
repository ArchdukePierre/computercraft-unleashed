package main

import (
	"fmt"
	"sync"
	"time"
)

func producer(id int, ch chan<- string, n int, wg *sync.WaitGroup) {
	defer wg.Done()
	for i := 0; i < n; i++ {
		ch <- fmt.Sprintf("p%d-%d", id, i)
	}
}

func main() {
	ch := make(chan string)
	var wg sync.WaitGroup
	wg.Add(2)
	go producer(1, ch, 2, &wg)
	go producer(2, ch, 2, &wg)
	go func() {
		wg.Wait()
		close(ch)
	}()
	count := 0
	for range ch {
		count++
	}
	fmt.Println("received", count)

	var once sync.Once
	for i := 0; i < 3; i++ {
		once.Do(func() { fmt.Println("once", i) })
	}

	var mu sync.RWMutex
	shared := map[string]int{}
	var wg2 sync.WaitGroup
	for i := 0; i < 5; i++ {
		wg2.Add(1)
		go func(n int) {
			defer wg2.Done()
			mu.Lock()
			shared[fmt.Sprint(n%2)]++
			mu.Unlock()
		}(i)
	}
	wg2.Wait()
	mu.RLock()
	fmt.Println(shared)
	mu.RUnlock()

	quit := make(chan struct{})
	results := make(chan int)
	go func() {
		defer close(results)
		for i := 0; ; i++ {
			select {
			case results <- i:
			case <-quit:
				return
			}
		}
	}()
	for v := range results {
		if v == 3 {
			close(quit)
			break
		}
	}
	fmt.Println("stopped")

	timer := time.NewTimer(time.Hour)
	fmt.Println(timer.Stop())
	select {
	case <-time.After(10 * time.Millisecond):
		fmt.Println("timeout")
	case <-timer.C:
		fmt.Println("timer fired")
	}
	var nilch chan int
	select {
	case v := <-nilch:
		fmt.Println("impossible", v)
	default:
		fmt.Println("nil channel blocks")
	}
}
