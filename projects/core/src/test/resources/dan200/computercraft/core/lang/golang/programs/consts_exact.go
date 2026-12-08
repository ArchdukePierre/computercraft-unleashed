package main

import (
	"fmt"
	"math"
)

const (
	Big   = 1 << 100
	Small = Big >> 98
	Pi2   = math.Pi * 2
	third = 1.0 / 3
)

type Weekday int

const (
	Sunday Weekday = iota
	Monday
	Tuesday
	_
	Thursday
)

func (d Weekday) String() string {
	return [...]string{"Sun", "Mon", "Tue", "Wed", "Thu"}[d]
}

type Size uint8

const (
	KB = 1 << (10 * (iota + 1))
	MB
	GB
	TB
)

func main() {
	fmt.Println(Small, Big/Big, float64(Big) > 1e30)
	fmt.Printf("%.10f %.20f\n", Pi2, third)
	fmt.Println(third*3 == 1, 0.1+0.2 == 0.3)
	x, y := 0.1, 0.2
	fmt.Println(x+y == 0.3, x+y)
	fmt.Println(Sunday, Tuesday, Thursday, Weekday(1), int(Thursday))
	fmt.Printf("%v %d %s|%5s|%-5v|\n", Monday, Monday, Monday, Tuesday, Sunday)
	fmt.Println(KB, MB, GB, TB/GB)
	const huge = 1e300 * 1e300 / 1e300
	fmt.Println(huge, math.MaxInt64, uint64(math.MaxUint64))
	var s Size = 255
	s++
	fmt.Println(s, Size(7)<<5, ^Size(0))
	const c = 'a' + 1
	fmt.Println(c, string(rune(c)), 'x'-'a', "go"+"lang")
	fmt.Printf("%T %T %T %T\n", c, third, Big>>99, 'a')
}
