package main

import (
	"fmt"
	"unicode"
)

func main() {
	for _, r := range "aZ5 !é世Ⅻ\t" {
		fmt.Printf("%q L%v U%v D%v N%v S%v P%v G%v\n", r, unicode.IsLetter(r), unicode.IsUpper(r), unicode.IsDigit(r),
			unicode.IsNumber(r), unicode.IsSpace(r), unicode.IsPunct(r), unicode.IsGraphic(r))
	}
	fmt.Println(string(unicode.ToTitle('ǆ')), string(unicode.ToUpper('ǆ')), unicode.IsTitle('ǅ'))
	fmt.Println(unicode.In('Ж', unicode.Cyrillic, unicode.Greek), unicode.Is(unicode.Latin, 'ж'))
	fmt.Println(string(unicode.SimpleFold('A')), string(unicode.SimpleFold('k')), unicode.SimpleFold('\u212A') == 'K')
}
