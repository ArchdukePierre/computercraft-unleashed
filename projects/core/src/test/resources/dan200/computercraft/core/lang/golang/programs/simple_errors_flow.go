package main

import (
	"errors"
	"fmt"
	"strconv"
)

var ErrNegative = errors.New("negative value")

func parseAge(s string) (int, error) {
	n, err := strconv.Atoi(s)
	if err != nil {
		return 0, fmt.Errorf("parseAge(%q): %w", s, err)
	}
	if n < 0 {
		return 0, fmt.Errorf("parseAge(%q): %w", s, ErrNegative)
	}
	return n, nil
}

func main() {
	for _, in := range []string{"42", "-1", "old", ""} {
		age, err := parseAge(in)
		switch {
		case err == nil:
			fmt.Println("age", age)
		case errors.Is(err, ErrNegative):
			fmt.Println("negative:", err)
		default:
			var numErr *strconv.NumError
			if errors.As(err, &numErr) {
				fmt.Println("not a number:", numErr.Num)
			} else {
				fmt.Println("other:", err)
			}
		}
	}
}
