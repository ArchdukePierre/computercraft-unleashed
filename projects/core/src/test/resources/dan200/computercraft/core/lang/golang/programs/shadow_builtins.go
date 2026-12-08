package main

import (
	"fmt"
	"strings"
)

type int32x int32

func main() {
	len := func(s string) int { return strings.Count(s, "") - 1 }
	fmt.Println(len("héllo"))
	true := false
	fmt.Println(true, !true)
	{
		string := 5
		fmt.Println(string + 1)
	}
	nil := 3
	fmt.Println(nil * 2)
	copy := "copy"
	append := []string{copy}
	fmt.Println(append, cap(append))
	type float64 = int
	var f float64 = 3
	fmt.Println(f/2, fmt.Sprintf("%T", f))
	print := fmt.Sprintf
	fmt.Println(print("%03d", 7))
	var x int32x = 5
	fmt.Println(x * 2)
}
