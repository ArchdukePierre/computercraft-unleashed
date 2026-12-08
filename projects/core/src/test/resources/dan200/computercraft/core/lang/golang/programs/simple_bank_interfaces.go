package main

import "fmt"

type Account interface {
	Deposit(float64)
	Withdraw(float64) error
	Balance() float64
}

type Savings struct {
	balance float64
	rate    float64
}

type Checking struct {
	balance   float64
	overdraft float64
}

func (s *Savings) Deposit(a float64)  { s.balance += a }
func (s *Savings) Balance() float64   { return s.balance }
func (s *Savings) Withdraw(a float64) error {
	if a > s.balance {
		return fmt.Errorf("savings: cannot withdraw %.2f (balance %.2f)", a, s.balance)
	}
	s.balance -= a
	return nil
}
func (s *Savings) AddInterest() { s.balance *= 1 + s.rate }

func (c *Checking) Deposit(a float64) { c.balance += a }
func (c *Checking) Balance() float64  { return c.balance }
func (c *Checking) Withdraw(a float64) error {
	if a > c.balance+c.overdraft {
		return fmt.Errorf("checking: over the overdraft limit")
	}
	c.balance -= a
	return nil
}

func main() {
	accounts := []Account{&Savings{100, 0.05}, &Checking{50, 100}}
	for _, a := range accounts {
		a.Deposit(25)
		if err := a.Withdraw(160); err != nil {
			fmt.Println("error:", err)
		}
		if s, ok := a.(*Savings); ok {
			s.AddInterest()
		}
		fmt.Printf("%T %.2f\n", a, a.Balance())
	}
	total := 0.0
	for _, a := range accounts {
		total += a.Balance()
	}
	fmt.Printf("total %.2f\n", total)
}
