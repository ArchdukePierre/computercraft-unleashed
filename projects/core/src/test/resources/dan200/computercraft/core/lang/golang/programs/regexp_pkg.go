package main

import (
	"fmt"
	"regexp"
)

func main() {
	re := regexp.MustCompile(`(\w+)@(\w+)\.com`)
	s := "alice@example.com, bob@test.com; carol@x.org"
	fmt.Println(re.MatchString(s), re.FindString(s))
	fmt.Println(re.FindStringSubmatch(s))
	fmt.Println(re.FindAllString(s, -1))
	fmt.Println(re.FindAllStringSubmatchIndex(s, -1))
	fmt.Println(re.ReplaceAllString(s, "$2:$1"))
	fmt.Printf("%q\n", regexp.MustCompile(`a*`).FindAllString("baaab", -1))
	fmt.Println(regexp.MustCompile(`a*`).ReplaceAllString("baaab", "X"))
	re3 := regexp.MustCompile(`(?i)hello\s+(?P<who>world|there)`)
	fmt.Println(re3.FindStringSubmatch("Say HELLO   There!"), re3.SubexpIndex("who"))
	fmt.Printf("%q\n", regexp.MustCompile(`\s*,\s*`).Split("a , b,c ,d", -1))
	fmt.Println(regexp.QuoteMeta("1+1=2? [yes]"))
	_, err := regexp.Compile(`a(b`)
	fmt.Println(err)
	_, err = regexp.Compile(`a**`)
	fmt.Println(err)
	ok, _ := regexp.MatchString(`^\d{3}-\d{4}$`, "555-1234")
	fmt.Println(ok)
	fmt.Println(regexp.MustCompile(`\bgo\b`).FindAllStringIndex("go gopher go", -1))
	fmt.Println(regexp.MustCompile(`^(\w)(\w*)$`).ReplaceAllString("hello", "${1}_$2"))
	fmt.Println(regexp.MustCompile(`x(y+?)`).FindStringSubmatch("xyyy"))
	fmt.Println(regexp.MustCompile(`(a|ab)(c|bcd)(d*)`).FindStringSubmatch("abcd"))
	fmt.Println(regexp.MustCompile(`(?m)^\w+$`).FindAllString("one\ntwo three\nfour", -1))
	fmt.Println(regexp.MustCompile(`[[:upper:]]+`).FindAllString("abCDeF", -1))
	fmt.Println(regexp.MustCompile(`(\d+)`).ReplaceAllStringFunc("a1b22c333", func(s string) string { return fmt.Sprint(len(s)) }))
	fmt.Println(regexp.MustCompile(`(a)(x)?`).FindStringSubmatchIndex("ab"))
}
