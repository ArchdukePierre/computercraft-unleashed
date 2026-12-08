package main

import (
	"fmt"
	"strings"
	"unicode"
	"unicode/utf8"
)

func main() {
	s := "Hé, 世界! 🎉"
	fmt.Println(len(s), utf8.RuneCountInString(s), []byte(s)[1:3])
	for i, r := range s {
		fmt.Printf("%d:%c(%U,%d) ", i, r, r, utf8.RuneLen(r))
	}
	fmt.Println()
	bad := "a\xffb\xe4\xb8"
	for i, r := range bad {
		fmt.Printf("%d:%q ", i, r)
	}
	fmt.Println(utf8.ValidString(bad), utf8.ValidString(s))
	r, size := utf8.DecodeRuneInString("世界")
	lr, lsize := utf8.DecodeLastRuneInString("世界")
	fmt.Println(string(r), size, string(lr), lsize)
	buf := make([]byte, 0, 8)
	buf = utf8.AppendRune(buf, '€')
	buf = utf8.AppendRune(buf, 'A')
	fmt.Println(buf, string(buf), utf8.FullRune(buf[:2]))
	up := strings.Map(func(r rune) rune {
		if unicode.IsLetter(r) {
			return unicode.ToUpper(r)
		}
		if unicode.IsSpace(r) {
			return -1
		}
		return r
	}, "héllo wörld ß")
	fmt.Println(up)
	rs := []rune(s)
	for i, j := 0, len(rs)-1; i < j; i, j = i+1, j-1 {
		rs[i], rs[j] = rs[j], rs[i]
	}
	fmt.Println(string(rs))
	fmt.Println(strings.ToTitle("ǆ"), unicode.IsTitle('ǅ'), strings.EqualFold("Straße", "STRASSE"), strings.EqualFold("Gö", "GÖ"))
	fmt.Printf("%q %+q %x % x\n", "日本", "日本", "日本", "日本")
}
