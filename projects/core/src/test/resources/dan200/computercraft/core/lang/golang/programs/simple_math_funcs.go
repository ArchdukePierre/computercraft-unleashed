package main

import "fmt"

func gcd(a, b int) int {
	for b != 0 {
		a, b = b, a%b
	}
	return a
}

func lcm(a, b int) int { return a / gcd(a, b) * b }

func factors(n int) []int {
	var out []int
	for d := 2; d*d <= n; d++ {
		for n%d == 0 {
			out = append(out, d)
			n /= d
		}
	}
	if n > 1 {
		out = append(out, n)
	}
	return out
}

func collatz(n int) int {
	steps := 0
	for n != 1 {
		if n%2 == 0 {
			n /= 2
		} else {
			n = 3*n + 1
		}
		steps++
	}
	return steps
}

func isPalindrome(n int) bool {
	r, m := 0, n
	for m > 0 {
		r = r*10 + m%10
		m /= 10
	}
	return r == n
}

func factorial(n uint64) uint64 {
	if n <= 1 {
		return 1
	}
	return n * factorial(n-1)
}

func main() {
	fmt.Println(gcd(48, 18), lcm(4, 6), gcd(17, 5))
	fmt.Println(factors(360), factors(97), factors(1001))
	fmt.Println(collatz(27), collatz(1))
	fmt.Println(isPalindrome(12321), isPalindrome(1232))
	fmt.Println(factorial(20), factorial(21))
	sum := 0
	for i := 1; i < 1000; i++ {
		if i%3 == 0 || i%5 == 0 {
			sum += i
		}
	}
	fmt.Println(sum)
}
