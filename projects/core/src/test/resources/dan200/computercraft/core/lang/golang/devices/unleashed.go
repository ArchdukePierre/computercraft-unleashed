package main

import (
	"cc/arcontroller"
	"cc/capacitor"
	"cc/event"
	"cc/fieldgenerator"
	"cc/fusionreactor"
	"cc/particlecollider"
	"cc/quantumlink"
	"cc/quantumprocessor"
	"cc/solarpanel"
	"fmt"
)

func main() {
	sp := solarpanel.Find()
	fmt.Println(sp.Name(), sp.GetOutput(), sp.GetLight(), sp.CanSeeSky(), sp.GetEnergy(), sp.GetEnergyCapacity())
	fmt.Println(solarpanel.Wrap("cap_0") == nil, len(capacitor.FindAll()), solarpanel.Wrap("solar_0").Name())

	c := capacitor.Wrap("cap_0")
	c.SetOutput("north", true)
	outs := c.GetOutputs()
	fmt.Println(c.GetFill(), c.GetInputRate(), c.GetOutputRate(), c.GetOutput("north"), outs["north"], outs["south"], len(outs))

	f := fusionreactor.Find()
	ok, why := f.Ignite()
	fmt.Println(ok, why, f.IsIgnited(), f.GetTemperature(), f.GetStability(), f.GetFuel(), f.GetCoils(), f.GetNetOutput())
	f.SetFieldStrength(0.8)
	f.SetHeating(0.5)
	f.SetInjectionRate(0.25)
	f.Scram()

	q := quantumprocessor.Find()
	q.Reset(2)
	q.H(0)
	q.CNOT(0, 1)
	q.Cnot(1, 0)
	q.RX(1, 0.5)
	q.Toffoli(0, 1, 0)
	fmt.Println(q.GetQubits(), q.Measure(0), q.MeasureAll(), q.GetProbability(1), q.GetProbabilities())
	fmt.Println(q.GetAmplitudes())
	res := q.Run("h 0; measure 0; cnot 0 1; measure all")
	fmt.Println(res.Measurements, len(res.Measurements), res.Gates, q.Random(8))

	l := quantumlink.Find()
	p := l.GetPartner()
	fmt.Println(l.IsLinked(), p.X, p.Y, p.Z, p.Dimension, l.Send(map[string]any{"cmd": "open"}))
	n, why := l.TransferItems(16)
	fmt.Println(n, why, l.TransferEnergy(1000), l.GetItems())

	pc := particlecollider.Find()
	ring, problem := pc.IsRingComplete()
	fmt.Println(ring, problem, pc.GetRingLength(), pc.GetMaxEnergy(), pc.GetBeamEnergy(), pc.GetCollisionCost(), pc.IsBusy())
	pc.SetBeamEnergy(25)
	started, _ := pc.Collide()
	var last *particlecollider.Collision = pc.GetLastCollision()
	fmt.Println(started, last.Energy, last.Kind, last.Product, last.Consumed, len(last.Particles), last.Particles[0].Name, last.Particles[1].Px)

	fg := fieldgenerator.Find()
	fg.SetMode("levitate")
	fg.SetRadius(4)
	fg.SetStrength(0.5)
	fg.SetTargets(true, false, true)
	t := fg.GetTargets()
	fmt.Println(fg.GetMode(), fg.GetRadius(), fg.GetStrength(), t.Items, t.Mobs, t.Players, fg.IsActive(), fg.GetCost())
	fmt.Println(fg.GetEntities())

	ar := arcontroller.Find()
	ar.Clear()
	id := ar.AddText(10, 20, "Power", 0x00FF00, 1.5)
	bar := ar.AddBar(10, 32, 100, 6, 0.75)
	fmt.Println(id, ar.AddRect(5, 5, 200, 50, 0x000000, 0.4), ar.AddLine(0, 0, 479, 269), bar)
	ar.SetText(id, "Power 75%")
	ar.SetValue(bar, 0.5)
	ar.SetColour(id, 0xFF0000)
	ar.SetColor(id, 0xFFFFFF)
	ar.Move(id, 12, 22)
	w, h := ar.GetSize()
	fmt.Println(ar.Remove(2), ar.IsVisible(), ar.GetPlayers(), w, h, ar.GetElementCount())
	ar.SetVisible(false)

	for i := 0; i < 7; i++ {
		ev := event.PullEvent()
		switch ev.Name {
		case "fusion_ignited":
			fmt.Println("ignited", ev.Side)
		case "fusion_quench", "field_failed":
			fmt.Println(ev.Name, ev.Side, ev.Reason)
		case "fusion_low_fuel":
			fmt.Println("low fuel", ev.Side, ev.Fuel)
		case "quantum_message":
			fmt.Println("message", ev.Side, ev.Message)
		case "collision":
			fmt.Println("collision", ev.Side, ev.Result.Kind, ev.Result.Product, len(ev.Result.Particles), ev.Result.Particles[1].Energy)
		case "ar_viewer":
			fmt.Println("viewer", ev.Side, ev.Player, ev.Wearing)
		}
	}
}
