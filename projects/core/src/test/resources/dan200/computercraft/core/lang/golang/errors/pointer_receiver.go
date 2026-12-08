package main

type I interface{ M() }

type T struct{}

func (t *T) M() {}

func main() {
	var t T
	var i I = t
	i.M()
}
