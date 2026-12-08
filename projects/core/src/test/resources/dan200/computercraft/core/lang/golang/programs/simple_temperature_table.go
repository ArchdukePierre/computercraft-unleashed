package main

import "fmt"

func main() {
	fmt.Printf("%6s %8s\n", "F", "C")
	for f := 0.0; f <= 100; f += 25 {
		c := (f - 32) * 5 / 9
		fmt.Printf("%6.1f %8.2f\n", f, c)
	}
	temps := map[string]float64{"Oslo": -3.5, "Cairo": 31.25, "Lima": 19}
	for _, city := range []string{"Cairo", "Lima", "Oslo"} {
		fmt.Printf("%-6s|%7.2f|%5.0f|\n", city, temps[city], temps[city]*9/5+32)
	}
}
