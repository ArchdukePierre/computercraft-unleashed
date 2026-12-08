package main

import "fmt"

type Color int

const (
	Red Color = iota
	Green
	Blue
)

func (c Color) String() string {
	switch c {
	case Red:
		return "Red"
	case Green:
		return "Green"
	}
	return fmt.Sprintf("Color(%d)", int(c))
}

type Point struct{ X, Y int }

func (p Point) String() string { return fmt.Sprintf("(%d,%d)", p.X, p.Y) }

type Secret string

func (s Secret) GoString() string { return `Secret("***")` }

type Temp float64

func (t Temp) Format(f fmt.State, verb rune) {
	fmt.Fprintf(f, "%.1f°", float64(t))
}

type E struct{ msg string }

func (e *E) Error() string { return "E:" + e.msg }

func main() {
	fmt.Println(Red, Blue, Color(7))
	fmt.Printf("%v %d %s %q\n", Green, Green, Green, Green)
	pts := []Point{{1, 2}, {3, 4}}
	fmt.Println(pts, pts[0])
	fmt.Printf("%v %+v %#v\n", pts[1], pts[1], pts[1])
	m := map[Point]Color{{0, 0}: Red}
	fmt.Println(m)
	fmt.Printf("%#v %v\n", Secret("x"), Secret("x"))
	fmt.Println(Temp(21.55), []Temp{1, 2})
	var err error = &E{"oops"}
	fmt.Println(err)
	fmt.Printf("%v|%s|%q\n", err, err, err)
	var pp *Point
	fmt.Println(pp == nil)
	fmt.Printf("%v %s\n", []any{Red, Point{5, 6}}, []fmt.Stringer{Blue, Point{7, 8}})
}
