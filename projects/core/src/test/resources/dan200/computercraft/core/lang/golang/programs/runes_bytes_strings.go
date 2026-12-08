package main

import (
	"fmt"
	"strings"
	"unicode/utf8"
)

func main() {
	s := "Go 语言 ✓"
	fmt.Println(len(s), utf8.RuneCountInString(s), strings.Count(s, ""), []byte(s)[3])
	for i := 0; i < len(s); {
		r, size := utf8.DecodeRuneInString(s[i:])
		fmt.Printf("%d:%c(%d) ", i, r, size)
		i += size
	}
	fmt.Println()
	b := []byte("hello")
	for i, c := range b {
		b[i] = c - 32
	}
	fmt.Println(string(b), b[0], string(b[1:3]))
	rs := []rune(s)
	rs[0] = 'g'
	fmt.Println(string(rs), len(rs))
	var sb strings.Builder
	for _, r := range "abc" {
		sb.WriteRune(r + 1)
		sb.WriteByte('-')
	}
	fmt.Println(sb.String())
	bad := string([]byte{0xff, 'a', 0xc3})
	for i, r := range bad {
		fmt.Print(i, ":", r, " ")
	}
	fmt.Println(utf8.ValidString(bad), len([]rune(bad)))
	fmt.Println(strings.ToUpper("straße"), strings.ToLower("ÀÉÎ"), strings.EqualFold("Straße", "STRASSE"))
	fmt.Println(string(rune(0x1F600)), len(string(rune(0x1F600))), string(rune(0xD800)) == "\uFFFD")
}
