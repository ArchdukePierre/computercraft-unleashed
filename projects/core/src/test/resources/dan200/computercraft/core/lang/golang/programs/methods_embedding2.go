package main

import "fmt"

type Logger interface {
	Log(string)
}

type ConsoleLogger struct{ prefix string }

func (c ConsoleLogger) Log(s string) { fmt.Println(c.prefix + s) }

type Service struct {
	Logger
	name  string
	calls int
}

func (s *Service) Do() {
	s.calls++
	s.Log(fmt.Sprintf("%s call %d", s.name, s.calls))
}

type Base struct{ id int }

func (b *Base) ID() int     { return b.id }
func (b *Base) SetID(i int) { b.id = i }
func (b Base) Describe() string { return fmt.Sprintf("base %d", b.id) }

type Derived struct {
	Base
	extra string
}

func (d Derived) Describe() string { return "derived " + d.Base.Describe() + " " + d.extra }

type Describer interface{ Describe() string }

func main() {
	svc := &Service{Logger: ConsoleLogger{"[log] "}, name: "api"}
	svc.Do()
	svc.Do()
	var l Logger = svc
	l.Log("direct")
	d := Derived{Base{1}, "x"}
	d.SetID(7)
	fmt.Println(d.ID(), d.id, d.Describe())
	var ds []Describer = []Describer{d, d.Base, &d}
	for _, x := range ds {
		fmt.Println(x.Describe())
	}
	type idSetter interface{ SetID(int) }
	var s idSetter = &d
	s.SetID(9)
	fmt.Println(d.ID())
}
