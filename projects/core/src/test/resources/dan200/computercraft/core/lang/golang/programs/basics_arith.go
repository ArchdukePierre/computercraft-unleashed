package main

import (
	"fmt"
	"math"
)

func main() {
	var a int8 = 127
	a++
	fmt.Println(a)
	var b uint8 = 0
	b--
	fmt.Println(b)
	var c int32 = math.MaxInt32
	c += 1
	fmt.Println(c)
	var d int64 = math.MaxInt64
	d++
	fmt.Println(d)
	var e uint64 = 0
	e--
	fmt.Println(e)
	x := 1 << 62
	fmt.Println(x, x*2, x*4)
	f := 20
	fact := 1
	for i := 1; i <= f; i++ {
		fact *= i
	}
	fmt.Println(fact)
	fact *= 21
	fmt.Println(fact)
	fmt.Println(17/5, 17%5, -17/5, -17%5, 17&5, 17|5, 17^5, 17&^5, 1<<10, 1024>>3, -8>>1)
	var u uint32 = 0xFFFFFFFF
	fmt.Println(u, u+1, u*u, ^u)
	h := uint32(2166136261)
	for _, ch := range []byte("hello") {
		h ^= uint32(ch)
		h *= 16777619
	}
	fmt.Println(h)
	var h64 uint64 = 14695981039346656037
	for _, ch := range []byte("hello") {
		h64 ^= uint64(ch)
		h64 *= 1099511628211
	}
	fmt.Println(h64)
	fmt.Println(math.MinInt64, -math.MaxInt64)
	n := math.MinInt64
	fmt.Println(n/-1, n%-1, -n)
	g := 7.0
	fmt.Println(g/2, math.Sqrt(2), math.Floor(-2.5), math.Ceil(2.1), math.Abs(-3))
}
