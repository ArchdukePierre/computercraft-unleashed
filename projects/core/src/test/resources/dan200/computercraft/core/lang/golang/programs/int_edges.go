package main

import (
	"fmt"
	"math"
)

func main() {
	var a int32 = math.MaxInt32
	var b int32 = 2
	fmt.Println(a*b, a+a, -a-2)
	var c int64 = math.MinInt64
	fmt.Println(c-1, -c, c/(-1) == c)
	var u uint = 3
	var v uint = 5
	fmt.Println(u-v, (u-v)/2)
	x := -7
	fmt.Println(x/2, x%2, x>>1, uint8(x), x&0xff)
	var s8 int8 = -128
	fmt.Println(-s8, s8/-1, s8*s8)
	var sh uint = 70
	one := int64(1)
	fmt.Println(1<<sh, one<<63, uint64(1)<<63>>3)
	y := 1
	fmt.Println(y<<64, y<<63, -1>>10, ^0, ^uint8(0))
	fmt.Println(7&^5, 0x0f|0xf0, 6^3)
	var big uint64 = 0xFFFFFFFFFFFFFFFF
	fmt.Println(big/3, big%7, big>>1, big*big)
	fmt.Println(math.MaxInt64/7, math.MaxInt64%1000)
}
