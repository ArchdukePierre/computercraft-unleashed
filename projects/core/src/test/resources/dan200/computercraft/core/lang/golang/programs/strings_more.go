package main

import (
	"fmt"
	"strings"
)

func main() {
	fmt.Println(strings.Fields(" a\u00a0b\tc\n"), len(strings.Fields("\u2003x\u3000y")))
	fmt.Println(strings.SplitAfter("a,b,c", ","), strings.SplitN("a,b,c", ",", 0) == nil)
	fmt.Println(strings.LastIndexAny("golang", "go"), strings.IndexFunc("Hello", func(r rune) bool { return r == 'l' }))
	fmt.Println(strings.TrimLeft("xxyxz", "xy"), strings.TrimRight("abc   ", " "), strings.Trim("  \t x \n", " \t\n"))
	r := strings.NewReplacer("a", "1", "aa", "2", "b", "")
	fmt.Println(r.Replace("aaab"))
	fmt.Println(strings.ContainsFunc("abc1", func(r rune) bool { return r >= '0' && r <= '9' }))
	fmt.Println(strings.Count("aaaa", "aa"), strings.Index("chicken", "ken"), strings.Index("x", ""))
	rd := strings.NewReader("hello world")
	buf := make([]byte, 5)
	n, _ := rd.Read(buf)
	fmt.Println(n, string(buf), rd.Len())
	fmt.Println(strings.Repeat("-", 0) == "", strings.ToTitle("go"), strings.Title("o'neil is here"))
	fmt.Println(strings.CutPrefix("prefix.rest", "prefix."))
	fmt.Println(strings.CutSuffix("file.txt", ".go"))
	fmt.Println(strings.EqualFold("Gopher", "GOPHER"), strings.EqualFold("σ", "Σ"))
}
