package main

import (
	"fmt"
	"sync"
	"time"
)

func worker(id int, jobs <-chan int, results chan<- [2]int, wg *sync.WaitGroup) {
	defer wg.Done()
	for j := range jobs {
		time.Sleep(time.Duration(j) * time.Millisecond)
		results <- [2]int{j, j * 2}
	}
}

func main() {
	jobs := make(chan int, 10)
	results := make(chan [2]int, 10)
	var wg sync.WaitGroup
	for w := 1; w <= 3; w++ {
		wg.Add(1)
		go worker(w, jobs, results, &wg)
	}
	for j := 1; j <= 6; j++ {
		jobs <- j
	}
	close(jobs)
	wg.Wait()
	close(results)
	sum := 0
	for r := range results {
		sum += r[1]
	}
	fmt.Println("sum", sum)

	var mu sync.Mutex
	cond := sync.NewCond(&mu)
	ready := false
	done := make(chan bool)
	for i := 0; i < 3; i++ {
		go func() {
			mu.Lock()
			for !ready {
				cond.Wait()
			}
			mu.Unlock()
			done <- true
		}()
	}
	time.Sleep(10 * time.Millisecond)
	mu.Lock()
	ready = true
	cond.Broadcast()
	mu.Unlock()
	for i := 0; i < 3; i++ {
		<-done
	}
	fmt.Println("all woke")

	sem := make(chan struct{}, 2)
	var active, peak int
	var amu sync.Mutex
	var wg2 sync.WaitGroup
	for i := 0; i < 6; i++ {
		wg2.Add(1)
		go func() {
			defer wg2.Done()
			sem <- struct{}{}
			amu.Lock()
			active++
			if active > peak {
				peak = active
			}
			amu.Unlock()
			time.Sleep(5 * time.Millisecond)
			amu.Lock()
			active--
			amu.Unlock()
			<-sem
		}()
	}
	wg2.Wait()
	fmt.Println("peak", peak)

	timeout := time.After(30 * time.Millisecond)
	tick := time.Tick(10 * time.Millisecond)
	n := 0
	for {
		select {
		case <-tick:
			n++
			continue
		case <-timeout:
		}
		break
	}
	fmt.Println("ticks", n)
}
