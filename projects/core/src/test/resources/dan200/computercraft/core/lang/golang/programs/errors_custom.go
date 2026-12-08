package main

import (
	"errors"
	"fmt"
	"os"
	"strconv"
)

type ValidationError struct {
	Field string
	Value any
}

func (e ValidationError) Error() string {
	return fmt.Sprintf("invalid %s: %v", e.Field, e.Value)
}

type NotFound struct{ Key string }

func (e *NotFound) Error() string { return e.Key + " not found" }
func (e *NotFound) Is(target error) bool {
	t, ok := target.(*NotFound)
	return ok && (t.Key == "" || t.Key == e.Key)
}

func validate(age int) error {
	if age < 0 {
		return ValidationError{"age", age}
	}
	return nil
}

func lookup(k string) (int, error) {
	if k == "" {
		return 0, &NotFound{"(empty)"}
	}
	n, err := strconv.Atoi(k)
	if err != nil {
		return 0, fmt.Errorf("lookup %q: %w", k, err)
	}
	return n, nil
}

func main() {
	err := validate(-3)
	var ve ValidationError
	fmt.Println(err, errors.As(err, &ve), ve.Field)
	_, err = lookup("")
	fmt.Println(err, errors.Is(err, &NotFound{}), errors.Is(err, &NotFound{"x"}))
	_, err = lookup("x1")
	fmt.Println(err)
	var ne *strconv.NumError
	if errors.As(err, &ne) {
		fmt.Println("num error on", ne.Num, ne.Err == strconv.ErrSyntax)
	}
	_, err = os.Open("/definitely/not/here.txt")
	fmt.Println(err != nil, errors.Is(err, os.ErrNotExist))
	wrapped := fmt.Errorf("a: %w; b: %w", errors.New("first"), errors.New("second"))
	fmt.Println(wrapped)
	var target interface{ Unwrap() []error }
	fmt.Println(errors.As(wrapped, &target), len(target.Unwrap()))
	fmt.Println(errors.Unwrap(errors.New("plain")) == nil)
}
