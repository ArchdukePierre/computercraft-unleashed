package main

import "fmt"

func main() {
	fmt.Printf("|%6s|%-6s|%.2s|\n", "héllo", "日本", "日本語")
	fmt.Printf("|%5q|%-8v|%3d|\n", "a", []int{1}, -5)
	fmt.Printf("|%x|% X|%#x|\n", "日", []byte("ab"), "hi")
	fmt.Printf("|%c%c|%U|\n", 0x65E5, 0x672C, 0x672C)
	fmt.Printf("|%8.3e|%-12g|%+.0f|\n", 123456.789, 1e-10, 2.5)
	fmt.Printf("|%t|%5t|%-6t|\n", true, false, true)
	fmt.Printf("|%v|%v|%v|\n", int64(-1)<<63, uint64(1)<<63, ^uint32(0))
	fmt.Printf("|%o|%#o|%O|%b|\n", 8, 8, 8, -5)
	fmt.Printf("|%3.1f%%|%5.1f%%|\n", 99.95, 0.05)
	type pt struct{ X, Y int }
	fmt.Printf("%v %+v %#v\n", &pt{1, 2}, &pt{1, 2}, []pt{{3, 4}})
	fmt.Printf("%v %#v %#v %#v\n", map[string]bool{"x": true}, map[string]bool{"x": true}, []string{"a"}, 3.0)
	fmt.Printf("%#v %#v %#v %#v\n", int8(3), "q", []any{1, "a", nil}, struct{}{})
	fmt.Printf("%s|%v|%d\n", []byte("abc"), []byte("abc"), []byte("abc"))
	fmt.Printf("%q\n", []rune("héllo"))
	fmt.Printf("%5.2v|%10.4v|\n", "abcdef", 3.14159265)
	fmt.Println(fmt.Sprintf("%08.3f|%-8.3f|%+08d", -1.5, 2.25, 42))
}
