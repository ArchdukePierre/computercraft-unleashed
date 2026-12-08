package main

import (
	"fmt"
	"time"
)

func producer(n int) <-chan int {
	ch := make(chan int)
	go func() {
		defer close(ch)
		for i := 0; i < n; i++ {
			ch <- i
		}
	}()
	return ch
}

func fanIn(chs ...<-chan int) <-chan int {
	out := make(chan int)
	done := make(chan bool)
	for _, c := range chs {
		go func(c <-chan int) {
			for v := range c {
				out <- v
			}
			done <- true
		}(c)
	}
	go func() {
		for range chs {
			<-done
		}
		close(out)
	}()
	return out
}

func main() {
	sum, count := 0, 0
	for v := range fanIn(producer(5), producer(10), producer(3)) {
		sum += v
		count++
	}
	fmt.Println(sum, count)

	buf := make(chan string, 3)
	buf <- "a"
	buf <- "b"
	fmt.Println(len(buf), cap(buf))
	close(buf)
	for s := range buf {
		fmt.Print(s)
	}
	v, ok := <-buf
	fmt.Printf(" %q %v\n", v, ok)

	var nilch chan int
	select {
	case v := <-nilch:
		fmt.Println("impossible", v)
	default:
		fmt.Println("nil channel never ready")
	}

	results := make(chan string)
	go func() {
		time.Sleep(20 * time.Millisecond)
		results <- "slow"
	}()
	select {
	case r := <-results:
		fmt.Println(r)
	case <-time.After(10 * time.Millisecond):
		fmt.Println("timed out")
	}
	fmt.Println(<-results)

	done := make(chan struct{})
	data := make(chan int)
	go func() {
		defer close(data)
		for i := 1; ; i++ {
			select {
			case data <- i * i:
			case <-done:
				return
			}
		}
	}()
	got := []int{}
	for v := range data {
		got = append(got, v)
		if len(got) == 4 {
			close(done)
			break
		}
	}
	fmt.Println(got)

	ch := make(chan int, 1)
	for i := 0; i < 4; i++ {
		select {
		case ch <- i:
			fmt.Print("sent ", i, "; ")
		case x := <-ch:
			fmt.Print("got ", x, "; ")
		}
	}
	fmt.Println()
}
