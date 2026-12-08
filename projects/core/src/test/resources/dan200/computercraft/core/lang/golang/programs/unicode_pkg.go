package main

import (
	"fmt"
	"unicode"
	"unicode/utf8"
)

func main() {
	fmt.Println(unicode.IsUpper('A'), unicode.IsLower('A'), unicode.IsDigit('5'), unicode.IsLetter('é'), unicode.IsSpace('\t'))
	fmt.Println(string(unicode.ToUpper('ß')), string(unicode.ToLower('Ä')), unicode.IsPunct('!'), unicode.Is(unicode.Han, '世'))
	s := "héllo, 世界"
	fmt.Println(len(s), utf8.RuneCountInString(s), utf8.ValidString(s), utf8.ValidString("\xff"))
	r, size := utf8.DecodeRuneInString("世界")
	fmt.Println(string(r), size, utf8.RuneLen('é'))
	buf := make([]byte, 4)
	n := utf8.EncodeRune(buf, '€')
	fmt.Println(buf[:n], n)
	r, size = utf8.DecodeLastRuneInString("ab€")
	fmt.Printf("%c %d\n", r, size)
	for _, c := range "\xffA" {
		fmt.Printf("%U ", c)
	}
	fmt.Println()
}
