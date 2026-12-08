package main

import (
	"fmt"
	"time"
)

type T struct{ v []int }

func (t *T) get(i int) int {
	return t.v[i]
}

func worker(t *T) {
	fmt.Println(t.get(3))
}

func main() {
	t := &T{[]int{1, 2}}
	go worker(t)
	time.Sleep(time.Second)
	fmt.Println("unreachable")
}
