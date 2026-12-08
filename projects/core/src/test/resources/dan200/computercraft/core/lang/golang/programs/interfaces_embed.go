package main

import "fmt"

type Reader interface{ Read() string }
type Writer interface{ Write(s string) }
type ReadWriter interface {
	Reader
	Writer
}

type File struct{ data []string }

func (f *File) Read() string {
	if len(f.data) == 0 {
		return ""
	}
	s := f.data[0]
	f.data = f.data[1:]
	return s
}
func (f *File) Write(s string) { f.data = append(f.data, s) }

type Celsius float64

func (c Celsius) String() string { return fmt.Sprintf("%.1f°C", float64(c)) }

type Node struct {
	val  int
	next *Node
}

func (n *Node) String() string {
	if n == nil {
		return "nil"
	}
	return fmt.Sprintf("%d->%v", n.val, n.next)
}

func main() {
	var rw ReadWriter = &File{}
	rw.Write("a")
	rw.Write("b")
	fmt.Println(rw.Read(), rw.Read(), rw.Read() == "")
	var r Reader = rw
	_, isW := r.(Writer)
	fmt.Println(isW)
	temps := []Celsius{20, 37.5}
	fmt.Println(temps, temps[0])
	fmt.Printf("%v %s %.2f\n", temps[1], temps[1], float64(temps[1]))
	list := &Node{1, &Node{2, &Node{3, nil}}}
	fmt.Println(list)
	var empty *Node
	fmt.Println(empty.String())
	fmt.Printf("%v\n", Node{5, nil})
}
