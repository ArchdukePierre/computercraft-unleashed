package main

import (
	"errors"
	"fmt"
)

func deferArgs() {
	x := 1
	defer fmt.Println("deferred x =", x)
	x = 2
	defer func() { fmt.Println("closure x =", x) }()
	x = 3
}

func loopDefers() {
	for i := 0; i < 3; i++ {
		defer fmt.Print(i, " ")
	}
}

func triple(n int) (r int) {
	defer func() { r *= 3 }()
	return n + 1
}

func safeDiv(a, b int) (q int, err error) {
	defer func() {
		if e := recover(); e != nil {
			err = fmt.Errorf("recovered: %v", e)
		}
	}()
	q = a / b
	return
}

type MyErr struct{ Code int }

func (e *MyErr) Error() string { return fmt.Sprintf("code %d", e.Code) }

func rethrow() (err error) {
	defer func() {
		r := recover()
		if e, ok := r.(error); ok {
			err = fmt.Errorf("wrapped: %w", e)
		}
	}()
	defer func() {
		if r := recover(); r != nil {
			panic(&MyErr{r.(int) * 2})
		}
	}()
	panic(21)
}

func deferMethod() {
	type logger struct{ name string }
	l := logger{"first"}
	print := func(lg logger) { fmt.Println("logger", lg.name) }
	defer print(l)
	l.name = "second"
}

func main() {
	deferArgs()
	loopDefers()
	fmt.Println()
	fmt.Println(triple(4))
	fmt.Println(safeDiv(7, 2))
	fmt.Println(safeDiv(1, 0))
	err := rethrow()
	var me *MyErr
	fmt.Println(err, errors.As(err, &me), me.Code)
	deferMethod()
	func() {
		defer func() {
			fmt.Println("recover returns", recover())
		}()
		fmt.Println("no panic here")
	}()
	fmt.Println(recover())
}
