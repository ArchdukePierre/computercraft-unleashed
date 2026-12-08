package main

import "fmt"

func reverse(s string) string {
	r := []rune(s)
	for i, j := 0, len(r)-1; i < j; i, j = i+1, j-1 {
		r[i], r[j] = r[j], r[i]
	}
	return string(r)
}

func isPalindrome(s string) bool {
	return s == reverse(s)
}

func main() {
	fmt.Println(reverse("Hello, 世界"), isPalindrome("racecar"), isPalindrome("go"))
	s := "abc"
	fmt.Println(s[0], s[1:], s[:2], s[1:2], len(s[3:]))
	words := []string{"banana", "Apple", "cherry"}
	fmt.Println(words[0] < words[1], "a" < "b", "abc" < "abd", "Z" < "a", "" < "a")
	b := []byte(s)
	b = append(b, "def"...)
	fmt.Println(string(b), len(b))
	var r rune = 'é'
	fmt.Println(r, string(r), len(string(r)), fmt.Sprintf("%c|%q|%U", r, r, r))
	str := "x"
	for i := 0; i < 3; i++ {
		str += str
	}
	fmt.Println(str, len(str))
	fmt.Println(string(rune(65)), string(rune(-1)) == "\uFFFD")
}
