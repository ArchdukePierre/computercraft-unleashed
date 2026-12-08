package main

import (
	"bufio"
	"fmt"
	"os"
	"sort"
	"strings"
	"unicode"
)

func main() {
	counts := map[string]int{}
	total := 0
	sc := bufio.NewScanner(os.Stdin)
	for sc.Scan() {
		words := strings.FieldsFunc(sc.Text(), func(r rune) bool {
			return !unicode.IsLetter(r) && r != '\''
		})
		for _, w := range words {
			w = strings.ToLower(strings.Trim(w, "'"))
			if w == "" {
				continue
			}
			counts[w]++
			total++
		}
	}
	type wc struct {
		w string
		n int
	}
	list := make([]wc, 0, len(counts))
	for w, n := range counts {
		list = append(list, wc{w, n})
	}
	sort.Slice(list, func(i, j int) bool {
		if list[i].n != list[j].n {
			return list[i].n > list[j].n
		}
		return list[i].w < list[j].w
	})
	fmt.Println("words:", total, "distinct:", len(counts))
	for i, e := range list {
		if i == 5 {
			break
		}
		fmt.Printf("%2d. %-8s %d %s\n", i+1, e.w, e.n, strings.Repeat("#", e.n))
	}
}
