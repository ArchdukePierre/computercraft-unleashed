package main

import "fmt"

type ByteSize float64

const (
	_           = iota
	KB ByteSize = 1 << (10 * iota)
	MB
	GB
)

func (b ByteSize) String() string {
	switch {
	case b >= GB:
		return fmt.Sprintf("%.2fGB", b/GB)
	case b >= MB:
		return fmt.Sprintf("%.2fMB", b/MB)
	case b >= KB:
		return fmt.Sprintf("%.2fKB", b/KB)
	}
	return fmt.Sprintf("%.2fB", b)
}

type Direction int

const (
	North Direction = iota
	East
	South
	West
)

var names = [...]string{North: "N", East: "E", South: "S", West: "W"}

func (d Direction) String() string { return names[d] }
func (d Direction) Turn() Direction { return (d + 1) % 4 }

const (
	a = iota * 2
	b
	c = "str"
	d
	e = iota
)

func main() {
	fmt.Println(ByteSize(1500), ByteSize(3e9), ByteSize(12))
	d0 := West
	fmt.Println(d0, d0.Turn(), d0.Turn().Turn())
	fmt.Println(a, b, c, d, e)
	const big = 1 << 70
	fmt.Println(big/(1<<68), float64(big))
}
