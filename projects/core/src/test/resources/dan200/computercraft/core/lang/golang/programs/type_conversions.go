package main

import "fmt"

type Celsius float64
type Fahrenheit float64

func CToF(c Celsius) Fahrenheit { return Fahrenheit(c*9/5 + 32) }

type MyString string

func main() {
	fmt.Println(CToF(100), CToF(-40))
	var i int = 65
	var f float64 = float64(i) / 2
	var u uint = uint(f)
	fmt.Println(f, u, string(rune(i)), int8(i*3))
	a := 3.99
	fmt.Println(int(a), int(-a), int64(1e18), uint8(258%256))
	x := 300
	y := 70000
	var one int64 = 1
	fmt.Println(byte(x), int16(y), uint16(y), int32(one<<40))
	ms := MyString("hey")
	fmt.Println(string(ms)+"!", len(ms), []byte(ms), []rune("añb"))
	fmt.Println(string([]byte{72, 105}), string([]rune{0x4e16, 0x754c}))
	var big uint64 = 1<<64 - 1
	fmt.Println(big, int64(big), float64(big))
	neg := -1
	fmt.Println(uint32(neg), uint64(neg))
	fl := 1e20
	fmt.Println(int64(fl/1e10), float32(1)/3)
}
