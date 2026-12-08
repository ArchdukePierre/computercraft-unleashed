package main

import "fmt"

type Animal interface {
	Name() string
	Sound() string
}

type Base struct{ name string }

func (b *Base) Name() string    { return b.name }
func (b *Base) Sound() string   { return "..." }
func (b *Base) Rename(n string) { b.name = n }
func (b Base) Describe() string { return "I am " + b.name }

type Dog struct {
	*Base
	tricks []string
}

func (d Dog) Sound() string { return "woof" }

type Puppy struct {
	Dog
	age int
}

func (p Puppy) Describe() string { return "puppy " + p.Dog.Describe() }

type Logger struct{ prefix string }

func (l Logger) Log(s string) string { return l.prefix + s }

type Service struct {
	Logger
	Name string
}

func main() {
	d := Dog{&Base{"rex"}, nil}
	var a Animal = d
	fmt.Println(a.Name(), a.Sound(), d.Describe())
	d.Rename("max")
	fmt.Println(a.Name(), d.name, d.Base.Sound())
	p := Puppy{Dog{&Base{"bit"}, []string{"sit"}}, 1}
	a = p
	fmt.Println(a.Name(), a.Sound(), p.Describe(), p.tricks, p.Dog.Base.name)
	s := Service{Logger{"[svc] "}, "api"}
	fmt.Printf("%s|%s|%q\n", s.Log("start"), s.Name, s.prefix)
	logf := s.Log
	s.prefix = "[changed] "
	fmt.Println(logf("x"), s.Log("y"))
	animals := []Animal{d, p, &Base{"generic"}}
	for _, an := range animals {
		switch v := an.(type) {
		case Puppy:
			fmt.Println("puppy", v.age)
		case Dog:
			fmt.Println("dog", v.Name())
		default:
			fmt.Printf("%T %s\n", v, v.Sound())
		}
	}
}
