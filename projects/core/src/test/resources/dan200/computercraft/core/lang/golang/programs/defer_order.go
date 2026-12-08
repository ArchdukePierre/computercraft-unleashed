package main

import "fmt"

func trace(s string) string {
	fmt.Println("enter", s)
	return s
}

func un(s string) {
	fmt.Println("leave", s)
}

func a() {
	defer un(trace("a"))
	fmt.Println("in a")
}

func deferArgs() {
	x := 1
	defer fmt.Println("deferred x =", x)
	x = 2
	defer func() { fmt.Println("closure x =", x) }()
	x = 3
}

func multiRet() (a, b int) {
	defer func() { a, b = b, a }()
	return 1, 2
}

func main() {
	a()
	deferArgs()
	fmt.Println(multiRet())
	for i := 0; i < 2; i++ {
		defer func() { fmt.Println("loop defer", i) }()
	}
	fmt.Println("end of main")
}
