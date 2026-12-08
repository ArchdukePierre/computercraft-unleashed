package main

import (
	"fmt"
	"strconv"
	"unicode/utf8"
)

func main() {
	fmt.Printf("%q %q %q %q\n", string(rune(-1)), string(rune(0x110000)), string(rune(0xD800)), string(rune(65)))
	fmt.Println([]byte("é"), []rune("é"), string([]rune{0x1F600, 'x'}), string([]byte{0xe2, 0x82, 0xac}))
	fmt.Println(strconv.Quote("tab\there\n"), strconv.Quote("\xff\x00é"), strconv.QuoteToASCII("é😀"), strconv.QuoteRune('\''), strconv.QuoteRuneToASCII('☺'))
	for _, s := range []string{`"a\tb"`, "`raw\\n`", `'x'`, `"\u00e9"`, `"bad`, `'ab'`, `"\x41\101"`} {
		u, err := strconv.Unquote(s)
		fmt.Printf("%q %v\n", u, err)
	}
	b := []byte("hello")
	s := string(b)
	b[0] = 'j'
	fmt.Println(s, string(b))
	r := []rune("héllo")
	r[1] = 'e'
	fmt.Println(string(r), len(string(r)), utf8.RuneLen('é'), utf8.RuneLen(-1))
	fmt.Println(strconv.FormatFloat(1.0/3, 'f', -1, 32), strconv.FormatFloat(1e21, 'g', -1, 64), strconv.FormatFloat(255, 'x', -1, 64), strconv.FormatFloat(-0.000123, 'e', 3, 64))
	fmt.Println(strconv.AppendInt([]byte("n="), -42, 10), string(strconv.AppendQuote(nil, "q")), strconv.Itoa(-0))
	var sb []byte
	sb = strconv.AppendBool(sb, true)
	sb = append(sb, ' ')
	sb = strconv.AppendFloat(sb, 2.5, 'f', 2, 64)
	fmt.Println(string(sb))
}
