package main

import (
	"errors"
	"fmt"
	"io"
	"os"
)

var ErrA = errors.New("a failed")
var ErrB = errors.New("b failed")

type TempErr struct{ op string }

func (e TempErr) Error() string   { return e.op + ": temporary" }
func (e TempErr) Is(t error) bool { return t == ErrB }

func main() {
	j := errors.Join(ErrA, nil, TempErr{"read"})
	fmt.Println(j)
	fmt.Println(errors.Is(j, ErrA), errors.Is(j, ErrB), errors.Is(j, io.EOF))
	var te TempErr
	fmt.Println(errors.As(j, &te), te.op)
	fmt.Println(errors.Join(nil, nil) == nil)
	w := fmt.Errorf("ctx: %w and %w", ErrA, io.EOF)
	fmt.Println(w, errors.Is(w, io.EOF), errors.Unwrap(w) == nil)
	if u, ok := w.(interface{ Unwrap() []error }); ok {
		fmt.Println(len(u.Unwrap()), u.Unwrap()[1] == io.EOF)
	}
	single := fmt.Errorf("wrap: %w", os.ErrNotExist)
	fmt.Println(errors.Unwrap(single) == os.ErrNotExist, errors.Is(single, os.ErrNotExist))
	fmt.Printf("%v|%s|%q\n", ErrA, ErrB, ErrA)
	var nilErr error
	fmt.Println(errors.Is(nilErr, nil), errors.Is(ErrA, nil), nilErr == nil)
}
