package main

import (
	"fmt"
	"sort"
	"strings"
)

type Student struct {
	Name   string
	Scores []int
}

func (s Student) Average() float64 {
	if len(s.Scores) == 0 {
		return 0
	}
	sum := 0
	for _, v := range s.Scores {
		sum += v
	}
	return float64(sum) / float64(len(s.Scores))
}

func letter(avg float64) string {
	switch {
	case avg >= 90:
		return "A"
	case avg >= 80:
		return "B"
	case avg >= 70:
		return "C"
	default:
		return "F"
	}
}

func main() {
	class := []Student{
		{"Mia", []int{95, 88, 92}},
		{"Leo", []int{72, 65, 80}},
		{"Ava", []int{85, 91, 78}},
		{"Max", nil},
	}
	sort.Slice(class, func(i, j int) bool { return class[i].Average() > class[j].Average() })
	fmt.Println(strings.Repeat("=", 24))
	for i, s := range class {
		fmt.Printf("%d. %-4s %6.2f %s\n", i+1, s.Name, s.Average(), letter(s.Average()))
	}
	fmt.Println(strings.Repeat("=", 24))
}
