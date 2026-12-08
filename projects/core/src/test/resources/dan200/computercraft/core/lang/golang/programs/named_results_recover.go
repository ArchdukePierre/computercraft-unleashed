package main

import (
	"errors"
	"fmt"
)

func parse(s string) (n int, err error) {
	defer func() {
		if r := recover(); r != nil {
			err = fmt.Errorf("parse %q: %v", s, r)
			n = -1
		}
	}()
	if s == "" {
		panic("empty input")
	}
	if s == "bad" {
		panic(errors.New("bad input"))
	}
	return len(s), nil
}

func counter() (count int) {
	defer func() { count *= 10 }()
	for i := 0; i < 3; i++ {
		count++
	}
	return
}

func rethrow() (err error) {
	defer func() {
		if r := recover(); r != nil {
			err = fmt.Errorf("wrapped: %v", r)
		}
	}()
	func() {
		defer func() {
			r := recover()
			panic(fmt.Sprint("again: ", r))
		}()
		panic("first")
	}()
	return nil
}

func main() {
	fmt.Println(parse("hello"))
	fmt.Println(parse(""))
	fmt.Println(parse("bad"))
	fmt.Println(counter())
	fmt.Println(rethrow())
}
