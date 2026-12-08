package main

import (
	"fmt"
	"math"
)

type Vec struct{ X, Y float64 }

func (v Vec) Add(o Vec) Vec        { return Vec{v.X + o.X, v.Y + o.Y} }
func (v Vec) Scale(k float64) Vec  { return Vec{v.X * k, v.Y * k} }
func (v Vec) Len() float64         { return math.Hypot(v.X, v.Y) }
func (v *Vec) Normalize()          { l := v.Len(); v.X /= l; v.Y /= l }
func (v Vec) String() string       { return fmt.Sprintf("(%.2f, %.2f)", v.X, v.Y) }

type Rect struct {
	Pos, Size Vec
}

func (r Rect) Contains(p Vec) bool {
	return p.X >= r.Pos.X && p.X <= r.Pos.X+r.Size.X && p.Y >= r.Pos.Y && p.Y <= r.Pos.Y+r.Size.Y
}

func main() {
	a := Vec{3, 4}
	b := Vec{1, -1}
	fmt.Println(a.Add(b), a.Scale(0.5), a.Len())
	a.Normalize()
	fmt.Println(a, a.Len())
	r := Rect{Vec{0, 0}, Vec{10, 5}}
	fmt.Println(r.Contains(Vec{5, 5}), r.Contains(Vec{11, 1}))
	fmt.Println(r)
}
