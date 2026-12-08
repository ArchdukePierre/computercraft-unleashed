package main

import "fmt"

func grade(score int) string {
	switch {
	case score >= 90:
		return "A"
	case score >= 80:
		return "B"
	case score >= 70:
		return "C"
	}
	return "F"
}

func kind(c rune) string {
	switch c {
	case 'a', 'e', 'i', 'o', 'u':
		return "vowel"
	case ' ':
		return "space"
	default:
		if c >= '0' && c <= '9' {
			return "digit"
		}
		return "consonant"
	}
}

func main() {
	for _, s := range []int{95, 85, 72, 10} {
		fmt.Print(grade(s), " ")
	}
	fmt.Println()
	for _, c := range "ab 1" {
		fmt.Print(kind(c), ",")
	}
	fmt.Println()
	x := 2
	switch x {
	case 1:
		fmt.Println("one")
	case 2:
		fmt.Println("two")
		fallthrough
	case 3:
		fmt.Println("three (fallthrough)")
		fallthrough
	default:
		fmt.Println("default (fallthrough)")
	}
	switch y := x * 10; {
	case y > 10 && y < 30:
		fmt.Println("between", y)
	}
	f := func() int { fmt.Println("evaluated"); return 1 }
	switch f() {
	case 0:
	case 1:
		fmt.Println("matched 1")
	}
	var i any = 3
	switch v := i.(type) {
	case string, int:
		fmt.Printf("%T %v\n", v, v)
	}
	switch {
	}
	fmt.Println("done")
}
