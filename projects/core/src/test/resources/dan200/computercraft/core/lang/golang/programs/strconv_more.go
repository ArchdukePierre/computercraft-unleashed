package main

import (
	"fmt"
	"strconv"
)

func main() {
	for _, s := range []string{"42", "-7", "0x1f", "1_000", "abc", "9223372036854775808", " 5"} {
		n, err := strconv.ParseInt(s, 0, 64)
		fmt.Println(n, err)
	}
	fmt.Println(strconv.FormatFloat(1234.5678, 'e', 3, 64), strconv.FormatFloat(0.000012, 'g', -1, 64), strconv.FormatFloat(100, 'f', -1, 64))
	fmt.Println(strconv.Quote("tab\tnew\nline"), strconv.QuoteRuneToASCII('→'), strconv.Itoa(1<<40))
	b, err := strconv.ParseBool("maybe")
	fmt.Println(b, err)
	f, err := strconv.ParseFloat("1e-3", 64)
	fmt.Println(f, err)
	u, err := strconv.ParseUint("-1", 10, 64)
	fmt.Println(u, err)
	v, err := strconv.ParseInt("777", 8, 16)
	fmt.Println(v, err)
	w, err := strconv.ParseInt("z", 36, 64)
	fmt.Println(w, err)
	s, err := strconv.Unquote("'x'")
	fmt.Println(s, err)
	s, err = strconv.Unquote("`raw\\n`")
	fmt.Println(s, err)
}
