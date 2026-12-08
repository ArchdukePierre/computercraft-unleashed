package main

import "fmt"

func sieve(n int) []bool {
	composite := make([]bool, n+1)
	composite[0], composite[1] = true, true
	for i := 2; i*i <= n; i++ {
		if !composite[i] {
			for j := i * i; j <= n; j += i {
				composite[j] = true
			}
		}
	}
	return composite
}

func main() {
	const n = 100000
	comp := sieve(n)
	count, sum := 0, 0
	var last [5]int
	twins := 0
	for i := 2; i <= n; i++ {
		if !comp[i] {
			count++
			sum += i
			copy(last[:], last[1:])
			last[4] = i
			if i >= 5 && !comp[i-2] {
				twins++
			}
		}
	}
	fmt.Println(count, sum, last, twins)
	gaps := map[int]int{}
	prev := 2
	for i := 3; i <= n; i++ {
		if !comp[i] {
			gaps[i-prev]++
			prev = i
		}
	}
	fmt.Println(len(gaps), gaps[2], gaps[6], gaps[72])
}
