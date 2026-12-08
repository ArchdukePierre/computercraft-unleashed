package main

import "fmt"

type Key struct {
	A string
	B int
}

type Wrapper struct {
	K    Key
	Tags [2]string
}

func main() {
	k1 := Key{"x", 1}
	k2 := Key{"x", 1}
	k3 := Key{B: 2}
	fmt.Println(k1 == k2, k1 == k3, k3)
	w1 := Wrapper{k1, [2]string{"a", "b"}}
	w2 := w1
	w2.Tags[1] = "c"
	fmt.Println(w1 == w2, w1.Tags, w2.Tags)
	counts := map[Key]int{}
	counts[k1]++
	counts[k2]++
	counts[k3]++
	fmt.Println(counts[Key{"x", 1}], len(counts))
	var e1, e2 any = k1, k2
	fmt.Println(e1 == e2)
	type P struct{ x, y float64 }
	fmt.Println(P{0.1 + 0.2, 1} == P{0.3, 1}, P{1, 2} != P{1, 3})
	anon1 := struct{ n int }{1}
	anon2 := struct{ n int }{1}
	fmt.Println(anon1 == anon2)
}
