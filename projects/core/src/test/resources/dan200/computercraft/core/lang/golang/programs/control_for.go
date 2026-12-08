package main

import "fmt"

func main() {
	for i := 0; i < 3; i++ {
		fmt.Print(i, " ")
	}
	fmt.Println()
	j := 10
	for j > 7 {
		j--
	}
	fmt.Println(j)
	k := 0
	for {
		k++
		if k == 5 {
			break
		}
		if k%2 == 0 {
			continue
		}
		fmt.Print("odd", k, ";")
	}
	fmt.Println()
	for i := range 4 {
		fmt.Print(i)
	}
	fmt.Println()
	for range 3 {
		fmt.Print("x")
	}
	fmt.Println()
	s := []string{"a", "b", "c"}
	for i, v := range s {
		fmt.Print(i, v, " ")
	}
	fmt.Println()
	for i := range s {
		fmt.Print(i)
	}
	fmt.Println()
	m := map[string]int{"b": 2, "a": 1, "c": 3}
	sum := 0
	for _, v := range m {
		sum += v
	}
	fmt.Println(sum, len(m))
	for i, c := range "héllo" {
		fmt.Print(i, ":", string(c), " ")
	}
	fmt.Println()
	arr := [3]int{7, 8, 9}
	for i, v := range arr {
		arr[i] = v * 2
	}
	fmt.Println(arr)
	for i := 10; i > 0; i -= 3 {
		fmt.Print(i, ",")
	}
	fmt.Println()
outer:
	for i := 0; i < 3; i++ {
		for j := 0; j < 3; j++ {
			if j == 2 {
				continue outer
			}
			if i == 2 {
				break outer
			}
			fmt.Print(i, j, " ")
		}
	}
	fmt.Println()
}
