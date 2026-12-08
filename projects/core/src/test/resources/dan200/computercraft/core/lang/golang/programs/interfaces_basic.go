package main

import (
	"fmt"
	"math"
)

type Shape interface {
	Area() float64
	Perimeter() float64
}

type Circle struct{ R float64 }
type Square struct{ S float64 }

func (c Circle) Area() float64      { return math.Pi * c.R * c.R }
func (c Circle) Perimeter() float64 { return 2 * math.Pi * c.R }
func (s Square) Area() float64      { return s.S * s.S }
func (s Square) Perimeter() float64 { return 4 * s.S }
func (s Square) String() string     { return fmt.Sprintf("Square(%g)", s.S) }

type Stringer interface{ String() string }

func describe(s Shape) {
	fmt.Printf("%T %.2f %.2f\n", s, s.Area(), s.Perimeter())
}

func main() {
	shapes := []Shape{Circle{1}, Square{2}}
	for _, s := range shapes {
		describe(s)
	}
	fmt.Println(shapes[1])
	var st Stringer = Square{3}
	fmt.Println(st.String())
	if sq, ok := shapes[1].(Square); ok {
		fmt.Println("square side", sq.S)
	}
	_, ok := shapes[0].(Square)
	fmt.Println(ok)
	if s, ok := shapes[1].(Stringer); ok {
		fmt.Println("stringer:", s)
	}
	var e interface{} = 42
	n := e.(int)
	fmt.Println(n + 1)
	var empty Shape
	fmt.Println(empty == nil)
	var anyv any = Circle{2}
	fmt.Println(anyv)
}
