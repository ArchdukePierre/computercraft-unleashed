package main

import (
	"fmt"
	"strconv"
	"unicode"
)

type Parser struct {
	toks []string
	pos  int
}

func tokenize(s string) ([]string, error) {
	var toks []string
	rs := []rune(s)
	for i := 0; i < len(rs); {
		r := rs[i]
		switch {
		case unicode.IsSpace(r):
			i++
		case unicode.IsDigit(r):
			j := i
			for j < len(rs) && unicode.IsDigit(rs[j]) {
				j++
			}
			toks = append(toks, string(rs[i:j]))
			i = j
		case r == '+' || r == '-' || r == '*' || r == '/' || r == '%' || r == '(' || r == ')' || r == '^':
			toks = append(toks, string(r))
			i++
		default:
			return nil, fmt.Errorf("unexpected %q at %d", r, i)
		}
	}
	return toks, nil
}

func (p *Parser) peek() string {
	if p.pos < len(p.toks) {
		return p.toks[p.pos]
	}
	return ""
}

func (p *Parser) next() string {
	t := p.peek()
	p.pos++
	return t
}

func (p *Parser) expr() int {
	v := p.term()
	for p.peek() == "+" || p.peek() == "-" {
		if p.next() == "+" {
			v += p.term()
		} else {
			v -= p.term()
		}
	}
	return v
}

func (p *Parser) term() int {
	v := p.power()
	for {
		switch p.peek() {
		case "*":
			p.next()
			v *= p.power()
		case "/":
			p.next()
			d := p.power()
			if d == 0 {
				panic("division by zero")
			}
			v /= d
		case "%":
			p.next()
			v %= p.power()
		default:
			return v
		}
	}
}

func (p *Parser) power() int {
	b := p.unary()
	if p.peek() == "^" {
		p.next()
		e := p.power()
		r := 1
		for i := 0; i < e; i++ {
			r *= b
		}
		return r
	}
	return b
}

func (p *Parser) unary() int {
	if p.peek() == "-" {
		p.next()
		return -p.unary()
	}
	return p.primary()
}

func (p *Parser) primary() int {
	t := p.next()
	if t == "(" {
		v := p.expr()
		if p.next() != ")" {
			panic("missing )")
		}
		return v
	}
	n, err := strconv.Atoi(t)
	if err != nil {
		panic(fmt.Sprintf("bad number %q", t))
	}
	return n
}

func eval(s string) (v int, err error) {
	defer func() {
		if r := recover(); r != nil {
			err = fmt.Errorf("%v", r)
		}
	}()
	toks, err := tokenize(s)
	if err != nil {
		return 0, err
	}
	p := &Parser{toks: toks}
	v = p.expr()
	if p.pos != len(toks) {
		return 0, fmt.Errorf("trailing %q", p.peek())
	}
	return v, nil
}

func main() {
	for _, s := range []string{"1 + 2 * 3", "(1 + 2) * 3", "-7 / 2", "-7 % 3", "2 ^ 3 ^ 2", "10 / (5 - 5)",
		"2 * (3 + 4", "12 $ 4", "100 - 3 - 2", "-(-4) * -2", "1 2", "", "2 ^ 62 * 4"} {
		v, err := eval(s)
		if err != nil {
			fmt.Printf("%-12s error: %v\n", s, err)
		} else {
			fmt.Printf("%-12s = %d\n", s, v)
		}
	}
}
