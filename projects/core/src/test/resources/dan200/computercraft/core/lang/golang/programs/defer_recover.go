package main

import (
	"errors"
	"fmt"
)

func a() {
	defer fmt.Println("deferred 1")
	defer fmt.Println("deferred 2")
	fmt.Println("in a")
}

func safeDiv(x, y int) (res int, err error) {
	defer func() {
		if r := recover(); r != nil {
			err = fmt.Errorf("recovered: %v", r)
		}
	}()
	return x / y, nil
}

func loop() {
	for i := 0; i < 3; i++ {
		defer fmt.Print(i, " ")
	}
}

func nested() (s string) {
	defer func() {
		r := recover()
		s = fmt.Sprint("got ", r)
	}()
	panic(errors.New("boom"))
}

func main() {
	a()
	fmt.Println(safeDiv(10, 2))
	fmt.Println(safeDiv(1, 0))
	loop()
	fmt.Println()
	fmt.Println(nested())
	func() {
		defer func() {
			fmt.Println("recover:", recover())
		}()
		var m map[string]int
		m["x"] = 1
	}()
	func() {
		defer func() {
			fmt.Println("recover:", recover())
		}()
		s := []int{1, 2, 3}
		i := 5
		fmt.Println(s[i])
	}()
	func() {
		defer func() {
			fmt.Println("recover:", recover())
		}()
		var p *struct{ x int }
		fmt.Println(p.x)
	}()
	func() {
		defer func() {
			fmt.Println("recover:", recover())
		}()
		var i interface{} = "str"
		fmt.Println(i.(int))
	}()
	fmt.Println(recover())
}
