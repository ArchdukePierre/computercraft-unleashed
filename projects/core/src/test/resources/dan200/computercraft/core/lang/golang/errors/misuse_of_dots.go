package main

func f(xs ...int) {}

func main() {
	f(1, []int{2}...)
}
