package main

import "fmt"

func main() {
	s := make([]int, 2, 3)
	n := 5
	fmt.Println(s[:n])
}
