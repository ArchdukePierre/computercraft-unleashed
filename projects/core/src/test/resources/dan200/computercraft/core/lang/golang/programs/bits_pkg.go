package main

import (
	"fmt"
	"math/bits"
)

func main() {
	fmt.Println(bits.OnesCount8(0xff), bits.OnesCount64(1<<63|1), bits.LeadingZeros32(1), bits.TrailingZeros16(8))
	fmt.Println(bits.Len8(0), bits.Len64(1<<40), bits.Reverse8(1), bits.ReverseBytes32(0x01020304) == 0x04030201)
	fmt.Println(bits.RotateLeft8(0x81, 1), bits.RotateLeft64(1, -1) == 1<<63, bits.UintSize)
	sum, carry := bits.Add64(1<<63, 1<<63, 1)
	fmt.Println(sum, carry)
	diff, borrow := bits.Sub64(0, 1, 0)
	fmt.Println(diff, borrow)
	hi, lo := bits.Mul64(0xFFFFFFFFFFFFFFFF, 2)
	fmt.Println(hi, lo)
}
