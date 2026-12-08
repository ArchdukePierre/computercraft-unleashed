package main

import (
	"fmt"
	"sort"
	"strings"
)

func caesar(s string, shift int) string {
	var b strings.Builder
	for _, r := range s {
		switch {
		case r >= 'a' && r <= 'z':
			b.WriteRune('a' + (r-'a'+rune(shift)+26)%26)
		case r >= 'A' && r <= 'Z':
			b.WriteRune('A' + (r-'A'+rune(shift)+26)%26)
		default:
			b.WriteRune(r)
		}
	}
	return b.String()
}

func isAnagram(a, b string) bool {
	sa := strings.Split(strings.ToLower(a), "")
	sb := strings.Split(strings.ToLower(b), "")
	sort.Strings(sa)
	sort.Strings(sb)
	return strings.Join(sa, "") == strings.Join(sb, "")
}

func vowels(s string) int {
	n := 0
	for _, r := range strings.ToLower(s) {
		if strings.ContainsRune("aeiou", r) {
			n++
		}
	}
	return n
}

func roman(n int) string {
	vals := []int{1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1}
	syms := []string{"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"}
	var b strings.Builder
	for i, v := range vals {
		for n >= v {
			b.WriteString(syms[i])
			n -= v
		}
	}
	return b.String()
}

func main() {
	enc := caesar("Hello, World!", 3)
	fmt.Println(enc, caesar(enc, -3))
	fmt.Println(isAnagram("Listen", "Silent"), isAnagram("abc", "abd"))
	fmt.Println(vowels("The quick brown fox"))
	fmt.Println(roman(1994), roman(2024), roman(3999))
	words := strings.Fields("the cat the hat the bat")
	seen := map[string]bool{}
	var unique []string
	for _, w := range words {
		if !seen[w] {
			seen[w] = true
			unique = append(unique, w)
		}
	}
	fmt.Println(unique, strings.ToUpper(unique[1][:1])+unique[1][1:])
}
