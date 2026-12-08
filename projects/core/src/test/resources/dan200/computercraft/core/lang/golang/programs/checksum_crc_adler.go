package main

import "fmt"

var table [256]uint32

func init() {
	for i := range table {
		c := uint32(i)
		for k := 0; k < 8; k++ {
			if c&1 == 1 {
				c = 0xEDB88320 ^ (c >> 1)
			} else {
				c >>= 1
			}
		}
		table[i] = c
	}
}

func crc32(data []byte) uint32 {
	c := ^uint32(0)
	for _, b := range data {
		c = table[byte(c)^b] ^ (c >> 8)
	}
	return ^c
}

func adler32(data []byte) uint32 {
	a, b := uint32(1), uint32(0)
	for _, x := range data {
		a = (a + uint32(x)) % 65521
		b = (b + a) % 65521
	}
	return b<<16 | a
}

func main() {
	for _, s := range []string{"", "a", "hello world", "The quick brown fox jumps over the lazy dog"} {
		fmt.Printf("%08x %08x %q\n", crc32([]byte(s)), adler32([]byte(s)), s)
	}
	fmt.Println(table[1], table[255])
}
