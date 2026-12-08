package main

import "fmt"

type T struct{}

func main() {
	var s fmt.Stringer = T{}
	fmt.Println(s)
}
