package main

import (
	"fmt"
	"strings"
)

func add(a, b string) string {
	var out []byte
	carry := 0
	for i, j := len(a)-1, len(b)-1; i >= 0 || j >= 0 || carry > 0; i, j = i-1, j-1 {
		s := carry
		if i >= 0 {
			s += int(a[i] - '0')
		}
		if j >= 0 {
			s += int(b[j] - '0')
		}
		out = append(out, byte('0'+s%10))
		carry = s / 10
	}
	for l, r := 0, len(out)-1; l < r; l, r = l+1, r-1 {
		out[l], out[r] = out[r], out[l]
	}
	return string(out)
}

func mul(a, b string) string {
	res := make([]int, len(a)+len(b))
	for i := len(a) - 1; i >= 0; i-- {
		for j := len(b) - 1; j >= 0; j-- {
			res[i+j+1] += int(a[i]-'0') * int(b[j]-'0')
		}
	}
	for k := len(res) - 1; k > 0; k-- {
		res[k-1] += res[k] / 10
		res[k] %= 10
	}
	var sb strings.Builder
	for _, d := range res {
		if sb.Len() == 0 && d == 0 {
			continue
		}
		sb.WriteByte(byte('0' + d))
	}
	if sb.Len() == 0 {
		return "0"
	}
	return sb.String()
}

func factorial(n int) string {
	r := "1"
	for i := 2; i <= n; i++ {
		r = mul(r, fmt.Sprint(i))
	}
	return r
}

func fib(n int) string {
	a, b := "0", "1"
	for i := 0; i < n; i++ {
		a, b = b, add(a, b)
	}
	return a
}

func main() {
	fmt.Println(add("999999999999999999", "1"))
	fmt.Println(mul("123456789", "987654321"))
	fmt.Println(factorial(30))
	fmt.Println(fib(100))
	f := factorial(50)
	sum := 0
	for _, c := range f {
		sum += int(c - '0')
	}
	fmt.Println(len(f), sum, mul("0", "12345"))
}
