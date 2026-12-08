package main

import (
	"bufio"
	"fmt"
	"os"
	"strings"
)

func main() {
	reader := bufio.NewReader(os.Stdin)
	line, err := reader.ReadString('\n')
	fmt.Printf("%q %v\n", line, err)
	line = strings.TrimSpace(line)
	fmt.Println("hello,", line)
	sc := bufio.NewScanner(strings.NewReader("one two\nthree"))
	sc.Split(bufio.ScanWords)
	for sc.Scan() {
		fmt.Print("[", sc.Text(), "]")
	}
	fmt.Println()
	rest, err := reader.ReadString('\n')
	fmt.Printf("%q %v\n", rest, err)
}
