package main

import (
	"bytes"
	"fmt"
	"strings"
	"unicode"
)

func main() {
	var buf bytes.Buffer
	buf.WriteString("hello ")
	buf.WriteByte('w')
	buf.Write([]byte("orld"))
	fmt.Fprintf(&buf, " %d!", 42)
	fmt.Println(buf.String(), buf.Len())
	line, err := buf.ReadString(' ')
	fmt.Printf("%q %v %q\n", line, err, buf.String())
	fmt.Println(bytes.Equal([]byte("a"), []byte("a")), bytes.Compare([]byte("a"), []byte("b")), bytes.Contains([]byte("seafood"), []byte("foo")))
	fmt.Printf("%q\n", bytes.Split([]byte("a,b,,c"), []byte(",")))
	fmt.Println(string(bytes.ToUpper([]byte("MiXed"))), string(bytes.TrimSpace([]byte("  pad  "))))
	before, after, found := strings.Cut("key=value=x", "=")
	fmt.Println(before, after, found)
	rest, ok := strings.CutPrefix("prefix-body", "prefix-")
	fmt.Println(rest, ok)
	rest, ok = strings.CutSuffix("file.go", ".rs")
	fmt.Println(rest, ok)
	fmt.Println(strings.Count("cheese", "e"), strings.Count("five", ""), strings.LastIndex("go gopher", "go"), strings.IndexAny("golang", "ny"))
	fmt.Println(strings.FieldsFunc("a1b2c3", unicode.IsDigit), strings.Fields("  x  y\tz\n"))
	r := strings.NewReplacer("<", "&lt;", ">", "&gt;", "&", "&amp;")
	fmt.Println(r.Replace("<a & b>"))
	fmt.Println(strings.Title("hello wide world"), strings.EqualFold("Go", "GO"))
	fmt.Println(strings.TrimFunc("123abc456", unicode.IsDigit), strings.TrimPrefix("aaa", "a"), strings.TrimLeft("aaab", "a"))
	fmt.Println(strings.SplitN("a,b,c,d", ",", 2), strings.SplitAfter("a,b,c", ","), len(strings.Split("", ",")))
	fmt.Println(strings.ContainsAny("hello", "xyz"), strings.ContainsRune("hello", 'l'), strings.HasSuffix("hello", "llo"))
	fmt.Println(strings.Map(func(r rune) rune {
		if r == 'a' {
			return 'A'
		}
		return r
	}, "banana"), strings.Repeat("ab", 0) == "", strings.Compare("a", "b"))
	var sb strings.Builder
	sb.Grow(64)
	for i := 0; i < 3; i++ {
		fmt.Fprintf(&sb, "[%d]", i)
	}
	sb.WriteRune('é')
	fmt.Println(sb.String(), sb.Len())
	rd := strings.NewReader("line1\nline2\n")
	b := make([]byte, 4)
	n, _ := rd.Read(b)
	fmt.Println(n, string(b[:n]), rd.Len())
}
