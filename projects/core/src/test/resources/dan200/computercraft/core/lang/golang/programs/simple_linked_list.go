package main

import "fmt"

type Node struct {
	Val  int
	Next *Node
}

func fromSlice(xs []int) *Node {
	var head *Node
	for i := len(xs) - 1; i >= 0; i-- {
		head = &Node{xs[i], head}
	}
	return head
}

func (n *Node) String() string {
	s := "["
	for c := n; c != nil; c = c.Next {
		if c != n {
			s += " -> "
		}
		s += fmt.Sprint(c.Val)
	}
	return s + "]"
}

func reverse(head *Node) *Node {
	var prev *Node
	for head != nil {
		head, head.Next, prev = head.Next, prev, head
	}
	return prev
}

func length(n *Node) int {
	if n == nil {
		return 0
	}
	return 1 + length(n.Next)
}

func main() {
	l := fromSlice([]int{1, 2, 3, 4})
	fmt.Println(l, length(l))
	r := reverse(l)
	fmt.Println(r)
	var empty *Node
	fmt.Println(empty, length(empty), reverse(empty) == nil)
}
