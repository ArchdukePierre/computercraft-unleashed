package main

import (
	"fmt"
	"sync"
	"time"
)

func worker(id int, jobs <-chan int, results chan<- int, wg *sync.WaitGroup) {
	defer wg.Done()
	for j := range jobs {
		results <- j * j
	}
	_ = id
}

func main() {
	ch := make(chan string)
	go func() {
		ch <- "hello from goroutine"
	}()
	fmt.Println(<-ch)

	jobs := make(chan int, 10)
	results := make(chan int, 10)
	var wg sync.WaitGroup
	for w := 1; w <= 3; w++ {
		wg.Add(1)
		go worker(w, jobs, results, &wg)
	}
	for i := 1; i <= 5; i++ {
		jobs <- i
	}
	close(jobs)
	wg.Wait()
	close(results)
	sum := 0
	for r := range results {
		sum += r
	}
	fmt.Println("sum of squares:", sum)

	done := make(chan bool)
	data := make(chan int)
	go func() {
		for i := 0; i < 3; i++ {
			data <- i
		}
		close(data)
	}()
	go func() {
		for v := range data {
			fmt.Println("got", v)
		}
		done <- true
	}()
	<-done

	timeout := time.After(50 * time.Millisecond)
	tick := time.NewTicker(20 * time.Millisecond)
	defer tick.Stop()
	ticks := 0
loop:
	for {
		select {
		case <-tick.C:
			ticks++
		case <-timeout:
			break loop
		}
	}
	fmt.Println("ticks:", ticks)

	buf := make(chan int, 2)
	buf <- 1
	buf <- 2
	fmt.Println(len(buf), cap(buf))
	select {
	case buf <- 3:
		fmt.Println("sent")
	default:
		fmt.Println("full")
	}
	v, ok := <-buf
	fmt.Println(v, ok)
	close(buf)
	v, ok = <-buf
	fmt.Println(v, ok)
	v, ok = <-buf
	fmt.Println(v, ok)
}
