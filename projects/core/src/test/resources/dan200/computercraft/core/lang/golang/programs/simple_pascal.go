package main

import (
	"fmt"
	"strings"
)

func main() {
	rows := 6
	row := []int{1}
	for i := 0; i < rows; i++ {
		parts := make([]string, len(row))
		for j, v := range row {
			parts[j] = fmt.Sprint(v)
		}
		fmt.Printf("%*s%s\n", (rows-i-1)*2, "", strings.Join(parts, "   "))
		next := make([]int, len(row)+1)
		next[0], next[len(row)] = 1, 1
		for j := 1; j < len(row); j++ {
			next[j] = row[j-1] + row[j]
		}
		row = next
	}
}
