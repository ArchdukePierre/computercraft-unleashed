package main

import (
	"fmt"
	"strings"
)

func main() {
	s := "héllo, 世界"
	fmt.Println(len(s), s[0], s[1], string(s[0]))
	for i, r := range "aé世" {
		fmt.Println(i, r, string(r))
	}
	fmt.Println(s[1:3] == "é", s[:5])
	b := []byte("abc")
	b[0] = 'X'
	fmt.Println(string(b), b)
	r := []rune(s)
	fmt.Println(len(r), string(r[1]), string(r[7:]))
	fmt.Println(string(rune(65)), string(rune(0x4e16)))
	t := "a" + "b"
	t += "c"
	fmt.Println(t, t < "abd", "Z" < "a", strings.Repeat("ab", 3))
	fmt.Println(strings.ToUpper(s), strings.Contains(s, "llo"), strings.Index(s, "世"))
	fmt.Println(strings.Split("a,b,,c", ","), len(strings.Split("a,b,,c", ",")))
	fmt.Println(strings.Fields("  foo bar  baz  "), strings.TrimSpace("  x  "), strings.Join([]string{"x", "y", "z"}, "-"))
	fmt.Printf("%q %v %d\n", "tab\there", 'x', 'x')
}
