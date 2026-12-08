package main

import (
	"fmt"
	"os"
)

func main() {
	_, err := os.ReadFile("missing.txt")
	fmt.Println(err != nil, os.IsNotExist(err))
	fmt.Println(len(os.Args) >= 1)
	f := os.Stdout
	n, err := f.WriteString("direct write\n")
	fmt.Println(n, err)
	fmt.Fprintln(os.Stderr, "to stderr")
	fmt.Fprint(os.Stdout, "a", 1, "\n")
	fmt.Println(os.Getenv("NOT_SET") == "")
}
