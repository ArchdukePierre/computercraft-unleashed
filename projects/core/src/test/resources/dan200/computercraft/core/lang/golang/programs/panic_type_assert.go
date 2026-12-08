package main

import "fmt"

func main() {
	var i interface{} = "str"
	fmt.Println(i.(int))
}
