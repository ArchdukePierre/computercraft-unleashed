package main

import (
	"errors"
	"fmt"
)

type Inner struct {
	A int
	b string
}

type Outer struct {
	Name string
	In   Inner
	P    *Inner
	L    []int
	M    map[string]int
	E    error
	Any  any
	F    func()
}

type Color int

const (
	Red Color = iota
	Green
)

func (c Color) String() string { return [...]string{"Red", "Green"}[c] }

func main() {
	in := Inner{1, "x"}
	o := Outer{Name: "o", In: in, P: &in, L: []int{1, 2}, M: map[string]int{"k": 1}, E: errors.New("bad"), Any: 3.5}
	fmt.Printf("%v\n", o.In)
	fmt.Printf("%+v\n", o.In)
	fmt.Printf("%#v\n", o.In)
	fmt.Printf("%v %+v\n", o.P, o.P)
	fmt.Printf("%v\n", o.L)
	fmt.Printf("%#v %#v %#v\n", o.L, o.M, o.Name)
	fmt.Printf("%v %v %v\n", o.E, o.Any, o.F == nil)
	var np *Inner
	var ne error
	fmt.Printf("%v %+v %v %d\n", np, ne, []string(nil), []int(nil))
	fmt.Printf("%#v %#v %#v %#v\n", 42, "s", 3.0, []string{"a"})
	fmt.Printf("%v %d %#v %x\n", Green, Green, Green, Green)
	fmt.Printf("%v %+v\n", []Color{Red, Green}, map[Color]int{Green: 2, Red: 1})
	fmt.Printf("%v %v\n", [2]bool{true}, struct {
		X, Y int
	}{1, 2})
	fmt.Printf("%T %T %T %T\n", o, o.P, o.M, o.F)
	fmt.Printf("%v|%6v|%-6v|%06d\n", true, 42, "ab", -42)
	fmt.Printf("%c %q %U %#U %x %X %o %O %b\n", 'G', 'G', 'G', 'G', 'G', 'G', 'G', 'G', 'G')
	fmt.Printf("%5.2s|%.1q|%x|%X|% X\n", "hello", "hello", "hi", []byte("hi"), "hi")
	fmt.Printf("%d %s\n", "str", 12)
	fmt.Printf("%d %d\n", 1)
	fmt.Printf("%d\n", 1, 2)
	fmt.Printf("%!\n")
	fmt.Printf("%z\n", 3)
}
