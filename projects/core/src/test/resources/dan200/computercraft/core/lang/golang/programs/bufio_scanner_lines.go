package main

import (
	"bufio"
	"fmt"
	"os"
	"strconv"
)

func main() {
	sc := bufio.NewScanner(os.Stdin)
	total := 0
	lines := 0
	for sc.Scan() {
		lines++
		n, err := strconv.Atoi(sc.Text())
		if err != nil {
			fmt.Println("skip:", sc.Text())
			continue
		}
		total += n
	}
	if err := sc.Err(); err != nil {
		fmt.Println("error:", err)
	}
	fmt.Println(lines, "lines, total", total)
}
