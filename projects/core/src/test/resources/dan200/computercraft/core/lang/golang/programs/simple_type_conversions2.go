package main

import (
	"fmt"
	"strconv"
)

func main() {
	var i int = 42
	var f float64 = float64(i) * 1.5
	var u uint8 = uint8(i)
	s := strconv.Itoa(i)
	s2 := fmt.Sprint(f)
	b := []byte("hi")
	r := []rune("héllo")
	fmt.Println(f, u, s+"!", s2, b, len(r))
	n, _ := strconv.Atoi("123")
	g, _ := strconv.ParseFloat("2.5", 64)
	fmt.Println(n+1, g*2, int(g), int(-g))
	fmt.Println(string(rune(97)), strconv.Itoa(97), fmt.Sprintf("%c", 97))
	var big int64 = 1 << 40
	fmt.Println(int32(big), int16(big+5), uint32(big-1))
	x := 255
	fmt.Println(strconv.FormatInt(int64(x), 2), strconv.FormatInt(int64(x), 16), fmt.Sprintf("%08b", x))
}
