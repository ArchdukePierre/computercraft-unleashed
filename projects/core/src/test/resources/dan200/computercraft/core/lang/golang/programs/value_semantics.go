package main

import "fmt"

type Point struct{ X, Y int }

type Shape struct {
	Name   string
	Pts    [3]Point
	Tags   []string
	Center *Point
}

func moveVal(p Point)         { p.X += 100 }
func movePtr(p *Point)        { p.X += 100 }
func (p Point) Moved() Point  { p.X++; return p }
func (p *Point) Move()        { p.X++ }

func main() {
	a := Point{1, 2}
	b := a
	b.X = 10
	moveVal(a)
	movePtr(&b)
	fmt.Println(a, b, a.Moved(), a)
	a.Move()
	(&a).Move()
	fmt.Println(a)

	s1 := Shape{Name: "tri", Pts: [3]Point{{0, 0}, {1, 0}, {0, 1}}, Tags: []string{"x"}, Center: &Point{5, 5}}
	s2 := s1
	s2.Name = "copy"
	s2.Pts[0].X = 9
	s2.Tags[0] = "shared"
	s2.Center.Y = 6
	fmt.Println(s1.Name, s1.Pts[0], s1.Tags, *s1.Center)
	fmt.Println(s2.Name, s2.Pts[0], s2.Tags, *s2.Center)

	pts := []Point{{1, 1}, {2, 2}}
	for _, p := range pts {
		p.X = 99
	}
	for i := range pts {
		pts[i].Y *= 10
	}
	fmt.Println(pts)

	m := map[string]Point{"a": {1, 1}}
	p := m["a"]
	p.X = 7
	fmt.Println(m, p)
	m["a"] = p
	fmt.Println(m)

	arr := [2][2]int{{1, 2}, {3, 4}}
	arr2 := arr
	arr2[1][0] = 30
	row := arr[0]
	row[1] = 20
	fmt.Println(arr, arr2, row, arr == [2][2]int{{1, 2}, {3, 4}}, arr != arr2)

	ptrs := []*Point{}
	for i := 0; i < 3; i++ {
		ptrs = append(ptrs, &Point{i, i * i})
	}
	for _, q := range ptrs {
		q.Move()
	}
	fmt.Println(*ptrs[0], *ptrs[1], *ptrs[2])

	type pair struct {
		a [2]int
		s string
	}
	x := pair{[2]int{1, 2}, "x"}
	y := x
	y.a[0] = 5
	fmt.Println(x == y, x, y, x == pair{[2]int{1, 2}, "x"})

	grid := [3][3]rune{}
	for i := range grid {
		for j := range grid[i] {
			grid[i][j] = '.'
		}
	}
	g2 := grid
	g2[1][1] = 'X'
	inner := &grid[2]
	inner[0] = 'O'
	for i := 0; i < 3; i++ {
		fmt.Println(string(grid[i][:]), string(g2[i][:]))
	}
}
