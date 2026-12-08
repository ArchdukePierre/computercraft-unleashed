package main

import "fmt"

func classify(x any) string {
	switch v := x.(type) {
	case nil:
		return "nil"
	case int, int64:
		return fmt.Sprintf("integer %v (%T)", v, v)
	case string:
		if v == "" {
			return "empty string"
		}
		return "string " + v
	case error:
		return "error " + v.Error()
	case fmt.Stringer:
		return "stringer " + v.String()
	case []int:
		return fmt.Sprint("slice of ", len(v))
	default:
		return fmt.Sprintf("other %T", v)
	}
}

type T struct{}

func (T) String() string { return "T!" }

func grade(n int) string {
	switch {
	case n >= 90:
		return "A"
	case n >= 80:
		fallthrough
	case n >= 75:
		return "B"
	default:
		return "C"
	}
}

func main() {
	for _, x := range []any{nil, 3, int64(4), "", "go", fmt.Errorf("bad"), T{}, []int{1, 2}, 2.5, struct{}{}} {
		fmt.Println(classify(x))
	}
	fmt.Println(grade(95), grade(85), grade(77), grade(10))
	var v any = 2
	switch v {
	case 1, "two":
		fmt.Println("one or two")
	case 2.0:
		fmt.Println("float two")
	case 2:
		fmt.Println("int two")
	}
	x := 5
	switch y := x * 2; {
	case y > 5:
		fmt.Println("big", y)
		fallthrough
	case y > 100:
		fmt.Println("fell through")
	case y > 1:
		fmt.Println("not reached")
	}
	switch x {
	}
	n := 0
loop:
	for {
		switch {
		case n > 3:
			break loop
		case n%2 == 0:
			n += 3
			continue
		}
		n++
	}
	fmt.Println("n =", n)
}
