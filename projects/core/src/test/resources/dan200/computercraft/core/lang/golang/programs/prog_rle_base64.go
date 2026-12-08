package main

import (
	"fmt"
	"strconv"
	"strings"
)

func rle(s string) string {
	var b strings.Builder
	rs := []rune(s)
	for i := 0; i < len(rs); {
		j := i
		for j < len(rs) && rs[j] == rs[i] {
			j++
		}
		b.WriteString(strconv.Itoa(j - i))
		b.WriteRune(rs[i])
		i = j
	}
	return b.String()
}

func unrle(s string) string {
	var b strings.Builder
	n := 0
	for _, r := range s {
		if r >= '0' && r <= '9' {
			n = n*10 + int(r-'0')
			continue
		}
		b.WriteString(strings.Repeat(string(r), n))
		n = 0
	}
	return b.String()
}

const alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

func b64(data []byte) string {
	var sb strings.Builder
	for i := 0; i < len(data); i += 3 {
		var chunk [3]byte
		n := copy(chunk[:], data[i:])
		v := uint(chunk[0])<<16 | uint(chunk[1])<<8 | uint(chunk[2])
		for k := 0; k < 4; k++ {
			if k <= n {
				sb.WriteByte(alphabet[v>>(18-6*k)&63])
			} else {
				sb.WriteByte('=')
			}
		}
	}
	return sb.String()
}

func unb64(s string) []byte {
	var out []byte
	for i := 0; i+4 <= len(s); i += 4 {
		var v uint
		pad := 0
		for k := 0; k < 4; k++ {
			c := s[i+k]
			v <<= 6
			if c == '=' {
				pad++
			} else {
				v |= uint(strings.IndexByte(alphabet, c))
			}
		}
		out = append(out, byte(v>>16), byte(v>>8), byte(v))
		out = out[:len(out)-pad]
	}
	return out
}

func main() {
	for _, s := range []string{"WWWWWWWWWWWWBWWWWWWWWWWWWBBBWWWWWWWWWWWWWWWWWWWWWWWWBWWWWWWWWWWWWWW", "aaabccddddé", "x"} {
		e := rle(s)
		fmt.Println(e, unrle(e) == s)
	}
	for _, s := range []string{"", "f", "fo", "foo", "foob", "fooba", "foobar", "Go on CC: Tweaked!"} {
		e := b64([]byte(s))
		fmt.Printf("%q %s %q\n", s, e, unb64(e))
	}
}
