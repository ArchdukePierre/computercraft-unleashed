package main

import (
	"fmt"
	"sort"
	"strings"
)

type Item struct {
	Name     string
	Category string
	Qty      int
	Price    float64
}

func (i Item) Value() float64 { return float64(i.Qty) * i.Price }

type Inventory struct {
	items map[string]*Item
}

func (inv *Inventory) Add(name, cat string, qty int, price float64) {
	if it, ok := inv.items[name]; ok {
		it.Qty += qty
		return
	}
	inv.items[name] = &Item{name, cat, qty, price}
}

func (inv *Inventory) Remove(name string, qty int) error {
	it, ok := inv.items[name]
	if !ok {
		return fmt.Errorf("no item %q", name)
	}
	if it.Qty < qty {
		return fmt.Errorf("only %d %s left", it.Qty, name)
	}
	it.Qty -= qty
	if it.Qty == 0 {
		delete(inv.items, name)
	}
	return nil
}

func (inv *Inventory) Sorted() []Item {
	out := make([]Item, 0, len(inv.items))
	for _, it := range inv.items {
		out = append(out, *it)
	}
	sort.Slice(out, func(i, j int) bool {
		if out[i].Category != out[j].Category {
			return out[i].Category < out[j].Category
		}
		if out[i].Value() != out[j].Value() {
			return out[i].Value() > out[j].Value()
		}
		return out[i].Name < out[j].Name
	})
	return out
}

func main() {
	inv := &Inventory{items: map[string]*Item{}}
	inv.Add("cobblestone", "blocks", 128, 0.05)
	inv.Add("iron ingot", "metals", 12, 2.5)
	inv.Add("diamond", "gems", 3, 40)
	inv.Add("gold ingot", "metals", 5, 6)
	inv.Add("oak log", "blocks", 40, 0.25)
	inv.Add("iron ingot", "metals", 8, 2.5)
	inv.Add("emerald", "gems", 2, 60)
	for _, r := range []struct {
		name string
		qty  int
	}{{"diamond", 1}, {"oak log", 50}, {"stick", 1}, {"gold ingot", 5}} {
		if err := inv.Remove(r.name, r.qty); err != nil {
			fmt.Println("error:", err)
		}
	}
	fmt.Printf("%-12s %-7s %5s %8s\n", "NAME", "KIND", "QTY", "VALUE")
	fmt.Println(strings.Repeat("-", 35))
	total := 0.0
	byCat := map[string]float64{}
	for _, it := range inv.Sorted() {
		fmt.Printf("%-12s %-7s %5d %8.2f\n", it.Name, it.Category, it.Qty, it.Value())
		total += it.Value()
		byCat[it.Category] += it.Value()
	}
	fmt.Println(strings.Repeat("-", 35))
	fmt.Printf("%-26s %8.2f\n", "TOTAL", total)
	cats := make([]string, 0, len(byCat))
	for c := range byCat {
		cats = append(cats, c)
	}
	sort.Strings(cats)
	for _, c := range cats {
		fmt.Printf("%s=%.1f%% ", c, byCat[c]/total*100)
	}
	fmt.Println()
}
