package main

import (
	"bufio"
	"fmt"
	"os"
	"strings"
)

type Room struct {
	Name  string
	Exits map[string]string
	Item  string
}

func main() {
	rooms := map[string]*Room{
		"hall":    {Name: "Hall", Exits: map[string]string{"north": "library", "east": "kitchen"}},
		"library": {Name: "Library", Exits: map[string]string{"south": "hall"}, Item: "key"},
		"kitchen": {Name: "Kitchen", Exits: map[string]string{"west": "hall", "down": "cellar"}},
		"cellar":  {Name: "Cellar", Exits: map[string]string{"up": "kitchen"}, Item: "treasure"},
	}
	here := "hall"
	inv := map[string]bool{}
	sc := bufio.NewScanner(os.Stdin)
	moves := 0
	for {
		fmt.Printf("[%s] > ", rooms[here].Name)
		if !sc.Scan() {
			fmt.Println("\nbye")
			return
		}
		words := strings.Fields(strings.ToLower(sc.Text()))
		if len(words) == 0 {
			fmt.Println("say something")
			continue
		}
		switch verb := words[0]; verb {
		case "go":
			if len(words) < 2 {
				fmt.Println("go where?")
				break
			}
			next, ok := rooms[here].Exits[words[1]]
			switch {
			case !ok:
				fmt.Println("you cannot go", words[1])
			case next == "cellar" && !inv["key"]:
				fmt.Println("the cellar door is locked")
			default:
				here = next
				moves++
				fmt.Println("you enter the", rooms[here].Name)
			}
		case "take":
			if it := rooms[here].Item; it != "" {
				inv[it] = true
				rooms[here].Item = ""
				fmt.Println("taken:", it)
			} else {
				fmt.Println("nothing here")
			}
		case "inv":
			fmt.Println(len(inv), "items")
		case "quit":
			fmt.Println("moves:", moves, "treasure:", inv["treasure"])
			return
		default:
			fmt.Printf("unknown verb %q\n", verb)
		}
	}
}
