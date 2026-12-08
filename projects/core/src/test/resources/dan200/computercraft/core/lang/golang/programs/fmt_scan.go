package main

import "fmt"

func main() {
	var name string
	var age int
	fmt.Print("Name: ")
	fmt.Scan(&name)
	fmt.Print("Age: ")
	fmt.Scan(&age)
	fmt.Printf("%s is %d\n", name, age)
	var a, b int
	n, err := fmt.Scan(&a, &b)
	fmt.Println(n, err, a+b)
	var w1, w2 string
	n, err = fmt.Scanln(&w1, &w2)
	fmt.Println(n, err, w1, w2)
	n, err = fmt.Scan(&a)
	fmt.Println(n, err)
}
