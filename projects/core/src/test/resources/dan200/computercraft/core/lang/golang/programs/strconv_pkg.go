package main

import (
	"fmt"
	"strconv"
)

func main() {
	fmt.Println(strconv.Itoa(-45), strconv.Quote("hi\n\"there\""), strconv.FormatInt(255, 2), strconv.FormatInt(-255, 16))
	n, err := strconv.Atoi("1234")
	fmt.Println(n, err)
	f, err := strconv.ParseFloat("3.25", 64)
	fmt.Println(f, err)
	b, err := strconv.ParseBool("true")
	fmt.Println(b, err)
	i, err := strconv.ParseInt("-ff", 16, 64)
	fmt.Println(i, err)
	u, err := strconv.ParseUint("0x1F", 0, 64)
	fmt.Println(u, err)
	_, err = strconv.ParseInt("300", 10, 8)
	fmt.Println(err)
	v, err := strconv.ParseInt("300", 10, 8)
	fmt.Println(v)
	fmt.Println(strconv.FormatFloat(3.14159, 'f', 2, 64), strconv.FormatFloat(1.5e10, 'e', -1, 64), strconv.FormatFloat(0.1, 'g', -1, 32))
	s, err := strconv.Unquote(`"a\tb"`)
	fmt.Printf("%q %v\n", s, err)
	_, err = strconv.Unquote("noquotes")
	fmt.Println(err)
	fmt.Println(strconv.QuoteRune('☺'), strconv.QuoteToASCII("☺ ok"), strconv.AppendInt([]byte("x="), 42, 10))
	fmt.Println(strconv.FormatBool(false), strconv.IntSize)
	x, err := strconv.ParseFloat("1e400", 64)
	fmt.Println(x, err)
	y, err := strconv.ParseFloat("inf", 64)
	fmt.Println(y, err)
	z, err := strconv.Atoi("")
	fmt.Println(z, err)
}
