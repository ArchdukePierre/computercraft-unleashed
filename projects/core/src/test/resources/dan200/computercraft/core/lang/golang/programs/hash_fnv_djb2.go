package main

import "fmt"

func fnv32a(s string) uint32 {
	h := uint32(2166136261)
	for i := 0; i < len(s); i++ {
		h ^= uint32(s[i])
		h *= 16777619
	}
	return h
}

func fnv64a(s string) uint64 {
	h := uint64(14695981039346656037)
	for i := 0; i < len(s); i++ {
		h ^= uint64(s[i])
		h *= 1099511628211
	}
	return h
}

func djb2(s string) uint32 {
	h := uint32(5381)
	for _, c := range []byte(s) {
		h = h<<5 + h + uint32(c)
	}
	return h
}

func main() {
	for _, s := range []string{"", "a", "ab", "abc", "hello world", "The quick brown fox jumps over the lazy dog"} {
		fmt.Printf("%-12.12q %08x %016x %d\n", s, fnv32a(s), fnv64a(s), djb2(s))
	}
	fmt.Println(fnv64a("go")%1000, fnv64a("lua") > fnv64a("go"))
}
