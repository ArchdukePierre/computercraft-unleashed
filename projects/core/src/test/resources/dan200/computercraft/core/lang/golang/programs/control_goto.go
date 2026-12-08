package main

import "fmt"

func main() {
	i := 0
loop:
	if i < 3 {
		fmt.Println("i =", i)
		i++
		goto loop
	}
	n := 0
	for {
		n++
		if n > 3 {
			goto done
		}
	}
done:
	fmt.Println("done at", n)
}
