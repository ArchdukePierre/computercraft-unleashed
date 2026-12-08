package main

import "fmt"

func main() {
	var seed uint64 = 0x9E3779B97F4A7C15
	next := func() uint64 {
		seed ^= seed << 13
		seed ^= seed >> 7
		seed ^= seed << 17
		return seed
	}
	var acc uint64
	var sacc int64
	var facc float64
	for i := 0; i < 600; i++ {
		a, b := next(), next()
		s := uint(next() % 70)
		ia, ib := int64(a), int64(b)
		acc = acc*31 + (a + b) ^ (a - b) ^ (a * b)
		acc += a<<s | b>>s
		acc ^= a &^ b
		if b != 0 {
			acc += a/b + a%b
		}
		small := b % 1000003
		if small != 0 {
			acc += a/small + a%small
		}
		if ib != 0 && !(ia == -1<<63 && ib == -1) {
			sacc += ia/ib + ia%ib
		}
		if sm := ib % 100003; sm != 0 {
			sacc += ia/sm - ia%sm
		}
		sacc ^= ia>>(s%64) + ib<<(s%64)
		sacc += int64(int32(a)) + int64(int16(b)) + int64(int8(a>>8)) + int64(uint16(b>>3))
		if ia < ib {
			sacc++
		}
		if a > b {
			acc++
		}
		if ia <= ib && a >= b {
			sacc -= 2
		}
		f := float64(a)
		acc += uint64(f / 4)
		facc += float64(ia) / 1e18
		sacc += int64(float64(ib) / 8)
	}
	fmt.Println(acc, sacc)
	fmt.Printf("%.6f %x %X %o\n", facc, acc, uint64(sacc), acc>>40)
}
