package main

import (
	"bufio"
	"fmt"
	"os"
	"strconv"
	"strings"
)

func main() {
	reader := bufio.NewReader(os.Stdin)
	fmt.Print("How many numbers? ")
	line, _ := reader.ReadString('\n')
	n, err := strconv.Atoi(strings.TrimSpace(line))
	if err != nil {
		fmt.Println("not a number")
		return
	}
	total := 0.0
	for i := 0; i < n; i++ {
		fmt.Printf("Number %d: ", i+1)
		line, _ = reader.ReadString('\n')
		v, err := strconv.ParseFloat(strings.TrimSpace(line), 64)
		if err != nil {
			fmt.Println("skipped")
			continue
		}
		total += v
	}
	fmt.Printf("\nSum: %.2f, average: %.2f\n", total, total/float64(n))
}
