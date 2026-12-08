package main

import "fmt"

type Point struct {
	X, Y int
}

type Rect struct {
	Min, Max Point
	Name     string
}

func (p Point) Add(q Point) Point { return Point{p.X + q.X, p.Y + q.Y} }
func (p *Point) Scale(k int)      { p.X *= k; p.Y *= k }
func (r Rect) Area() int          { return (r.Max.X - r.Min.X) * (r.Max.Y - r.Min.Y) }

func main() {
	p := Point{1, 2}
	q := Point{X: 10}
	fmt.Println(p, q, p.Add(q))
	p.Scale(3)
	fmt.Println(p)
	pp := &p
	pp.Scale(2)
	fmt.Println(p, *pp, pp.X)
	r := Rect{Point{0, 0}, Point{4, 5}, "box"}
	fmt.Println(r, r.Area())
	fmt.Printf("%v %+v %#v\n", p, p, p)
	fmt.Printf("%+v\n", r)
	c := r
	c.Min.X = 1
	fmt.Println(r.Min.X, c.Min.X)
	fmt.Println(p == Point{6, 12}, p != q)
	anon := struct {
		A int
		B string
	}{1, "z"}
	fmt.Println(anon)
	fmt.Printf("%T %T %T\n", p, pp, anon)
	var zero Rect
	fmt.Printf("%v|%+v\n", zero, zero)
	arr := []Point{{1, 1}, {2, 2}}
	arr[0].X = 9
	fmt.Println(arr)
	m := map[string]Point{"a": {1, 2}}
	fmt.Println(m["a"].X, m)
}
