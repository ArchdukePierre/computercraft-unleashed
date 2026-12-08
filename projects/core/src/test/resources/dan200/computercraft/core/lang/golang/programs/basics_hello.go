package main

import "fmt"

func main() {
	fmt.Println("Hello, 世界")
	fmt.Println("a", "b", 1, 2, true, nil)
	fmt.Print("x", "y", 1, 2, "z", 3.5, "\n")
	fmt.Print(1, 2, "\n")
	fmt.Println()
	fmt.Println(1e6, 1e21, 123456.0, 0.000012, 100.0, 3.0/2)
	var f32 float32 = 0.1
	fmt.Println(f32, float64(f32))
	fmt.Println(-7/2, -7%2, 7/-2, 7%-2)
}
