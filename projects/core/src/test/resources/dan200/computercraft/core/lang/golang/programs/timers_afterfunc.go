package main

import (
	"fmt"
	"sync"
	"time"
)

func main() {
	var wg sync.WaitGroup
	wg.Add(1)
	start := time.Now()
	time.AfterFunc(20*time.Millisecond, func() {
		fmt.Println("after func ran", time.Since(start) >= 20*time.Millisecond)
		wg.Done()
	})
	wg.Wait()
	t := time.NewTimer(50 * time.Millisecond)
	fmt.Println("stopped:", t.Stop())
	t.Reset(10 * time.Millisecond)
	<-t.C
	fmt.Println("reset timer fired")
	tk := time.NewTicker(5 * time.Millisecond)
	n := 0
	for range tk.C {
		n++
		if n == 3 {
			tk.Stop()
			break
		}
	}
	fmt.Println("ticks", n)
	d, _ := time.ParseDuration("1.5h")
	fmt.Println(d, d.Minutes(), time.Duration(90)*time.Second)
	deadline := time.Now().Add(time.Hour)
	fmt.Println(time.Until(deadline) > 59*time.Minute)
}
