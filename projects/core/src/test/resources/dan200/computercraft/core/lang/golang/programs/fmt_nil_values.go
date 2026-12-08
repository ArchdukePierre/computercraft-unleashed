package main

import (
	"errors"
	"fmt"
)

type S struct {
	P *int
	M map[string]int
	L []int
	E error
	F func()
	C chan int
	I any
}

func main() {
	var s S
	fmt.Printf("%v\n", s)
	fmt.Printf("%+v\n", s)
	var sl []int
	var mp map[string]int
	fmt.Printf("%v %v %d %d\n", sl, mp, len(sl), len(mp))
	fmt.Printf("%#v %#v\n", sl, mp)
	fmt.Printf("%#v %#v\n", []int{}, map[string]int{})
	var err error
	fmt.Println(err, err == nil)
	err = errors.New("x")
	fmt.Printf("%v %s\n", err, err)
	var ip *int
	fmt.Println(ip == nil, s.F == nil, s.C == nil)
	var iface any = ip
	fmt.Println(iface == nil, iface)
}
