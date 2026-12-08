package main

import "fmt"

type Weekday int

const (
	Sunday Weekday = iota
	Monday
	Tuesday
)

func (d Weekday) String() string {
	return [...]string{"Sun", "Mon", "Tue"}[d]
}

const (
	_  = iota
	KB = 1 << (10 * iota)
	MB
	GB
)

const (
	A, B = iota, iota * 10
	C, D
)

type Flags uint8

const (
	F1 Flags = 1 << iota
	F2
	F3
)

const big = 1 << 100
const huge = big >> 98

func main() {
	fmt.Println(Sunday, Monday, Tuesday, Tuesday+0)
	fmt.Printf("%d %v\n", Monday, Monday)
	fmt.Println(KB, MB, GB)
	fmt.Println(A, B, C, D)
	fmt.Println(F1, F2, F3, F1|F3)
	fmt.Println(huge)
	const typed int32 = 7
	fmt.Printf("%T %v\n", typed, typed)
	const f = 1.0 / 3
	fmt.Println(f)
	const s = "con" + "cat"
	fmt.Println(s, len(s))
	var x uint8 = 255
	fmt.Println(x + 1 - 1)
	fmt.Println(1<<62, -1<<63)
	fmt.Println('a'+1, string(rune('a'+1)))
}
