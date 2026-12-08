package main

import (
	"errors"
	"fmt"
)

type Stack struct{ data []int }

func (s *Stack) Push(v int) { s.data = append(s.data, v) }
func (s *Stack) Pop() (int, error) {
	if len(s.data) == 0 {
		return 0, errors.New("stack empty")
	}
	v := s.data[len(s.data)-1]
	s.data = s.data[:len(s.data)-1]
	return v, nil
}

func balanced(s string) bool {
	pairs := map[rune]rune{')': '(', ']': '[', '}': '{'}
	var st []rune
	for _, r := range s {
		switch r {
		case '(', '[', '{':
			st = append(st, r)
		case ')', ']', '}':
			if len(st) == 0 || st[len(st)-1] != pairs[r] {
				return false
			}
			st = st[:len(st)-1]
		}
	}
	return len(st) == 0
}

func main() {
	var s Stack
	for i := 1; i <= 3; i++ {
		s.Push(i * i)
	}
	for {
		v, err := s.Pop()
		if err != nil {
			fmt.Println(err)
			break
		}
		fmt.Print(v, " ")
	}
	for _, t := range []string{"([]{})", "([)]", "((", ""} {
		fmt.Printf("%q:%v ", t, balanced(t))
	}
	fmt.Println()
	queue := []string{"a", "b"}
	queue = append(queue, "c")
	head := queue[0]
	queue = queue[1:]
	fmt.Println(head, queue, len(queue))
}
