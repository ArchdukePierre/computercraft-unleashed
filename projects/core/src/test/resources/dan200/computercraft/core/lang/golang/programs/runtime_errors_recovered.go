package main

import (
	"fmt"
	"runtime"
)

type T struct{ x int }

func try(name string, f func()) {
	defer func() {
		r := recover()
		_, isRT := r.(runtime.Error)
		fmt.Printf("%-11s %v (runtime.Error: %v)\n", name+":", r, isRT)
	}()
	f()
}

func main() {
	zero, n, lo, hi := 0, -1, 2, 1
	var m map[string]int
	var s []int
	arr := [3]int{}
	idx := 5
	str := "abc"
	var p *T
	var fn func()
	var i any = "s"
	var nilch chan int
	try("nilmap", func() { m["a"] = 1 })
	try("index", func() { _ = s[idx] })
	try("array", func() { _ = arr[idx%8] })
	try("string", func() { _ = str[idx*2] })
	try("slice", func() { _ = str[lo:hi] })
	try("slicecap", func() { s2 := []int{1, 2}; _ = s2[:idx] })
	try("divide", func() { _ = 1 / zero })
	try("nilptr", func() { _ = p.x })
	try("nilfunc", func() { fn() })
	try("assert", func() { _ = i.(int) })
	try("assert2", func() { _ = i.(fmt.Stringer) })
	try("closenil", func() { close(nilch) })
	try("closetwice", func() { c := make(chan int); close(c); close(c) })
	try("sendclosed", func() { c := make(chan int, 1); close(c); c <- 1 })
	try("makeslice", func() { _ = make([]int, n) })
	try("custom", func() { panic(fmt.Errorf("boom %d", 7)) })
	try("value", func() { panic(T{3}) })
	try("none", func() {})
}
