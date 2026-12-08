package main

import (
	"bufio"
	"errors"
	"fmt"
	"math"
	"os"
	"strconv"
	"strings"
)

var errStack = errors.New("stack underflow")

func eval(line string) (float64, error) {
	var st []float64
	pop := func() (float64, error) {
		if len(st) == 0 {
			return 0, errStack
		}
		v := st[len(st)-1]
		st = st[:len(st)-1]
		return v, nil
	}
	for _, tok := range strings.Fields(line) {
		switch tok {
		case "+", "-", "*", "/", "^":
			b, err := pop()
			if err != nil {
				return 0, err
			}
			a, err := pop()
			if err != nil {
				return 0, err
			}
			switch tok {
			case "+":
				st = append(st, a+b)
			case "-":
				st = append(st, a-b)
			case "*":
				st = append(st, a*b)
			case "/":
				if b == 0 {
					return 0, fmt.Errorf("division by zero")
				}
				st = append(st, a/b)
			case "^":
				st = append(st, math.Pow(a, b))
			}
		case "sqrt":
			a, err := pop()
			if err != nil {
				return 0, err
			}
			st = append(st, math.Sqrt(a))
		default:
			v, err := strconv.ParseFloat(tok, 64)
			if err != nil {
				return 0, fmt.Errorf("bad token %q", tok)
			}
			st = append(st, v)
		}
	}
	if len(st) != 1 {
		return 0, fmt.Errorf("%d values left", len(st))
	}
	return st[0], nil
}

func main() {
	sc := bufio.NewScanner(os.Stdin)
	n := 0
	for sc.Scan() {
		line := strings.TrimSpace(sc.Text())
		if line == "" || strings.HasPrefix(line, "#") {
			continue
		}
		n++
		v, err := eval(line)
		if errors.Is(err, errStack) {
			fmt.Printf("%d: underflow\n", n)
		} else if err != nil {
			fmt.Printf("%d: error: %v\n", n, err)
		} else {
			fmt.Printf("%d: %g\n", n, v)
		}
	}
}
