package main

import "fmt"

func main() {
	var a int8 = 127
	a++
	var b uint8 = 0
	b--
	var c int16 = -32768
	c = -c
	var d uint16 = 65535
	d += 2
	var e int32 = 1 << 30
	e *= 4
	var f uint32 = 1
	f <<= 31
	f *= 2
	fmt.Println(a, b, c, d, e, f)

	x, y := int8(-128), int8(-1)
	fmt.Println(x/y, x%y, -x, x*y)

	for _, p := range [][2]int{{7, 2}, {-7, 2}, {7, -2}, {-7, -2}} {
		fmt.Print(p[0]/p[1], " ", p[0]%p[1], " | ")
	}
	fmt.Println()

	var u uint = 3
	fmt.Println(1<<u, -1>>1, -8>>u, 255&^0x0f, 6^3, ^5, uint8(^uint8(5)))

	var s uint8 = 200
	fmt.Println(s+100, s*2, s<<1, s>>3, int(s)+100)

	var i32 int32 = 2147483647
	var i64 int64 = int64(i32) + 1
	fmt.Println(i32+1, i64, int32(i64), uint16(i64>>16))

	h := uint32(0)
	for _, ch := range "overflow" {
		h = h*31 + uint32(ch)
	}
	fmt.Println(h, int32(h), h%1000)
	var sh int64 = 1
	fmt.Println(sh<<62, sh<<63, sh<<64, uint64(1)<<63)
	var minI64 int64 = -1 << 63
	var neg1 int64 = -1
	fmt.Println(minI64/neg1, minI64%neg1, -minI64, minI64-1)
}
