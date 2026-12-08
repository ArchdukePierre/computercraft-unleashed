package main

import (
	"container/list"
	"container/ring"
	"fmt"
)

func main() {
	r := ring.New(4)
	for i := 0; i < r.Len(); i++ {
		r.Value = i
		r = r.Next()
	}
	r.Do(func(v any) { fmt.Print(v, " ") })
	fmt.Println()
	r = r.Move(2)
	fmt.Println(r.Value, r.Prev().Value)
	l := list.New()
	for _, s := range []string{"b", "c"} {
		l.PushBack(s)
	}
	l.PushFront("a")
	l.MoveToBack(l.Front())
	for e := l.Front(); e != nil; e = e.Next() {
		fmt.Print(e.Value)
	}
	fmt.Println(l.Len(), l.Back().Value)
}
