package main

import "fmt"

var x = "package"

func f() string { return x }

func main() {
	fmt.Println(x)
	x := "main"
	fmt.Println(x, f())
	{
		x := "block"
		fmt.Println(x)
	}
	if x := 5; x > 3 {
		fmt.Println("if", x)
	} else {
		fmt.Println("else", x)
	}
	fmt.Println(x)
	for x := 0; x < 2; x++ {
		fmt.Print(x)
	}
	fmt.Println()
	switch x := 3.5; {
	case x > 3:
		fmt.Println("switch", x)
	}
	err := fmt.Errorf("outer")
	if true {
		_, err := fmt.Println("inner print")
		_ = err
	}
	fmt.Println(err)
	a, b := 1, 2
	b, c := 3, 4
	fmt.Println(a, b, c)
	len := 3
	fmt.Println(len)
}
