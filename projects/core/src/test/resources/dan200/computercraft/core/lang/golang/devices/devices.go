package main

import (
	"cc/colors"
	"cc/computer"
	"cc/event"
	"cc/fluidstorage"
	"cc/holoprojector"
	"cc/inventory"
	"cc/modem"
	"cc/monitor"
	"cc/printer"
	"cc/quantumrelay"
	"cc/speaker"
	"fmt"
)

func main() {
	mon := monitor.Find()
	w, h := mon.GetSize()
	fmt.Println(mon.Name(), w, h)
	fmt.Println(len(monitor.FindAll()), monitor.Wrap("left") == nil, monitor.Wrap("right").Name())
	mon.SetTextScale(0.5)
	fmt.Println(mon.GetTextScale())
	mon.Clear()
	mon.Write("hi")
	mon.WriteAt(2, 3, "there", colors.White, colors.Black)
	mon.Blit("ab", "01", "ff")
	x, y := mon.GetCursorPos()
	fmt.Println(x, y, mon.IsColour(), mon.IsColor())
	fmt.Printf("%06x\n", mon.GetPaletteColour(colors.Red))
	mon.SetPaletteColor(colors.Red, 0xFF0000)
	fmt.Println(len(mon.Call("getSize")), mon.Call("getSize")[1])

	fmt.Println(printer.Wrap("right") == nil)
	p := printer.Wrap("left")
	pw, ph := p.GetPageSize()
	fmt.Println(pw, ph, p.NewPage(), p.GetInkLevel())
	p.SetPageTitle("Menu")
	p.SetPageTitle()

	chest := inventory.Find()
	fmt.Println(chest.Name(), chest.Size(), len(inventory.FindAll()))
	items := chest.List()
	for _, slot := range []int{1, 2, 3} {
		if it, ok := items[slot]; ok {
			fmt.Println("slot", slot, it.Name, it.Count)
		}
	}
	d := chest.GetItemDetail(3)
	fmt.Println(d.Name, d.Count, d.Detail["displayName"])
	fmt.Println(chest.GetItemDetail(2) == nil)
	fmt.Println(chest.PushItems("left", 1, 8, 2))

	fmt.Println(fluidstorage.Find().Tanks())
	stats := quantumrelay.Find().GetStats()
	fmt.Println(stats["toWireless"], stats["enabled"])

	m := modem.Find()
	m.Transmit(5, 6, "hello")
	fmt.Println(m.CallRemote("chest_0", "size"))
	fmt.Println(m.GetNamesRemote())

	fmt.Println(speaker.Find().PlayNote("harp", 1))
	fmt.Println(holoprojector.Find() == nil)

	c := computer.Find()
	fmt.Println(c.Name(), c.GetID(), c.GetLabel())
	c.TurnOn()

	for i := 0; i < 8; i++ {
		ev := event.PullEvent()
		switch ev.Name {
		case "monitor_touch":
			fmt.Println("touch", ev.Side, ev.X, ev.Y)
		case "key":
			fmt.Println("key", ev.Key, ev.Held)
		case "char":
			fmt.Println("char", ev.Ch)
		case "modem_message":
			fmt.Println("modem", ev.Side, ev.Channel, ev.ReplyChannel, ev.Message, ev.Distance, ev.HasDistance)
		case "peripheral_detach":
			fmt.Println("detach", ev.Side)
		case "mouse_click":
			fmt.Println("click", ev.Button, ev.X, ev.Y)
		case "task_complete":
			fmt.Println("task", ev.ID, ev.Success, ev.Values)
		default:
			fmt.Println(ev.Name, ev.Values)
		}
	}
	fmt.Println(event.PullEventRaw().Name)
}
