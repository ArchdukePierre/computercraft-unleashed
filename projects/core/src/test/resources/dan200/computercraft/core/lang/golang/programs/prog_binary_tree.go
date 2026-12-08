package main

import (
	"fmt"
	"strings"
)

type Tree struct {
	Left, Right *Tree
	Val         int
}

func (t *Tree) Insert(v int) *Tree {
	if t == nil {
		return &Tree{Val: v}
	}
	if v < t.Val {
		t.Left = t.Left.Insert(v)
	} else {
		t.Right = t.Right.Insert(v)
	}
	return t
}

func (t *Tree) InOrder(visit func(int)) {
	if t == nil {
		return
	}
	t.Left.InOrder(visit)
	visit(t.Val)
	t.Right.InOrder(visit)
}

func (t *Tree) Height() int {
	if t == nil {
		return 0
	}
	return 1 + max(t.Left.Height(), t.Right.Height())
}

func (t *Tree) String() string {
	var sb strings.Builder
	t.InOrder(func(v int) {
		if sb.Len() > 0 {
			sb.WriteString(" ")
		}
		fmt.Fprint(&sb, v)
	})
	return "[" + sb.String() + "]"
}

func main() {
	var root *Tree
	for _, v := range []int{50, 30, 70, 20, 40, 60, 80, 35} {
		root = root.Insert(v)
	}
	fmt.Println(root)
	fmt.Println("height:", root.Height())
	sum := 0
	root.InOrder(func(v int) { sum += v })
	fmt.Println("sum:", sum)
}
