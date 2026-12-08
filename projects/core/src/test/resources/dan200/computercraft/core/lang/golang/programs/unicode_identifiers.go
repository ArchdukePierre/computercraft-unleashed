package main

import "fmt"

type Größe struct {
	Breite, Höhe float64
}

func (g Größe) Fläche() float64 { return g.Breite * g.Höhe }

func main() {
	π := 3.14159
	日本 := "Japan"
	r := 2.0
	ünder_score := 1
	ünder_score++
	g := Größe{Breite: 2, Höhe: 3.5}
	fmt.Println(π*r*r, 日本, ünder_score, g.Fläche(), g)
	fmt.Printf("%+v %T\n", g, g)
	var αβγ = map[string]int{"α": 1}
	αβγ["β"] = 2
	fmt.Println(len(αβγ), αβγ)
}
