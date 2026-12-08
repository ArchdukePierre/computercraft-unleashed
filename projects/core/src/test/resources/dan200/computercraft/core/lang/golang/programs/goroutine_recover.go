package main

import (
	"fmt"
	"runtime"
	"sync"
)

func safe(id int, wg *sync.WaitGroup, out chan<- string) {
	defer wg.Done()
	defer func() {
		if r := recover(); r != nil {
			out <- fmt.Sprintf("worker %d recovered: %v", id, r)
		}
	}()
	if id%2 == 0 {
		var m map[int]int
		m[id] = id
	}
	out <- fmt.Sprintf("worker %d ok", id)
}

func main() {
	out := make(chan string, 4)
	var wg sync.WaitGroup
	for i := 1; i <= 4; i++ {
		wg.Add(1)
		go safe(i, &wg, out)
	}
	wg.Wait()
	close(out)
	n := 0
	for range out {
		n++
	}
	fmt.Println(n, "messages")
	fmt.Println(runtime.NumGoroutine())
	done := make(chan bool)
	go func() {
		runtime.Gosched()
		done <- true
	}()
	<-done
	fmt.Println(runtime.NumGoroutine(), runtime.GOOS != "")
}
