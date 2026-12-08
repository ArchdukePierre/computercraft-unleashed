package main

import (
	"bytes"
	"fmt"
)

func main() {
	var buf bytes.Buffer
	buf.WriteString("hello ")
	buf.Write([]byte("world"))
	buf.WriteByte('!')
	fmt.Println(buf.String(), buf.Len())
	b := []byte("a,b,c")
	parts := bytes.Split(b, []byte(","))
	fmt.Println(len(parts), string(parts[1]))
	fmt.Println(bytes.Contains(b, []byte("b,")), bytes.Index(b, []byte("c")), bytes.Equal([]byte("x"), []byte("x")))
	fmt.Println(string(bytes.ToUpper(b)), string(bytes.TrimSpace([]byte("  x  "))))
	fmt.Printf("%s %q\n", bytes.Join(parts, []byte("-")), bytes.Repeat([]byte("ab"), 2))
}
