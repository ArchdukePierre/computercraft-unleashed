package main

import (
	"bufio"
	"fmt"
	"os"
	"strings"
)

func main() {
	sc := bufio.NewScanner(os.Stdin)
	sc.Split(bufio.ScanWords)
	counts := map[string]int{}
	total := 0
	for sc.Scan() {
		counts[strings.ToLower(sc.Text())]++
		total++
	}
	fmt.Println(total, len(counts), counts["go"])
}
