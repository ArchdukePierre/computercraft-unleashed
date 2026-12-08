package main

import (
	"fmt"
	"time"
)

func main() {
	a := make(chan string)
	b := make(chan string)
	go func() {
		time.Sleep(20 * time.Millisecond)
		a <- "from a"
	}()
	go func() {
		time.Sleep(10 * time.Millisecond)
		b <- "from b"
	}()
	for i := 0; i < 2; i++ {
		select {
		case m := <-a:
			fmt.Println(m)
		case m := <-b:
			fmt.Println(m)
		}
	}
	results := make(chan int, 3)
	for i := 1; i <= 3; i++ {
		select {
		case results <- i * 10:
		default:
			fmt.Println("dropped", i)
		}
	}
	close(results)
	for v := range results {
		fmt.Print(v, " ")
	}
	fmt.Println()
	done := make(chan struct{})
	data := make(chan int)
	go func() {
		defer close(done)
		for {
			select {
			case v, ok := <-data:
				if !ok {
					fmt.Println("data closed")
					return
				}
				fmt.Println("got", v)
			case <-time.After(time.Second):
				fmt.Println("timeout")
				return
			}
		}
	}()
	data <- 1
	data <- 2
	close(data)
	<-done
	var nilCh chan int
	select {
	case nilCh <- 1:
		fmt.Println("impossible")
	case <-time.After(5 * time.Millisecond):
		fmt.Println("nil send blocks")
	}
}
