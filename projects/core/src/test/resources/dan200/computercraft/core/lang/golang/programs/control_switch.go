package main

import "fmt"

func classify(n int) string {
	switch {
	case n < 0:
		return "negative"
	case n == 0:
		return "zero"
	case n < 10:
		return "small"
	default:
		return "large"
	}
}

func main() {
	for _, n := range []int{-5, 0, 3, 42} {
		fmt.Println(n, classify(n))
	}
	switch x := 5; x {
	case 1, 2, 3:
		fmt.Println("low")
	case 4, 5, 6:
		fmt.Println("mid")
		fallthrough
	case 7:
		fmt.Println("fell into 7")
	case 8:
		fmt.Println("eight")
	default:
		fmt.Println("other")
	}
	switch c := 'b'; c {
	case 'a':
		fmt.Println("a")
	case 'b':
		fmt.Println("b")
		break
		fmt.Println("unreachable")
	}
	day := "sat"
	switch day {
	case "sat", "sun":
		fmt.Println("weekend")
	default:
		fmt.Println("weekday")
	}
	switch {
	default:
		fmt.Println("default first")
	case false:
		fmt.Println("never")
	}
	var v interface{} = 3.5
	switch t := v.(type) {
	case int:
		fmt.Println("int", t)
	case float64, float32:
		fmt.Println("float", t)
	case nil:
		fmt.Println("nil")
	}
	switch v.(type) {
	case string:
		fmt.Println("string")
	default:
		fmt.Println("not a string")
	}
}
