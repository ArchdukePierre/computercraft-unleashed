package main

import (
	"cc/batterybank"
	"cc/boiler"
	"cc/centrifuge"
	"cc/event"
	"cc/fissionreactor"
	"cc/gridinterface"
	"cc/hydroturbine"
	"cc/lamp"
	"cc/machine"
	"cc/rtg"
	"cc/steamturbine"
	"cc/windturbine"
	"fmt"
)

func main() {
	b := boiler.Find()
	b.SetBurnRate(0.5)
	fuel := b.GetFuel()
	fmt.Println(b.Name(), b.GetTemperature(), b.GetSteamRate(), b.GetBurnRate(), b.GetWaterSources(), b.GetLavaSources(), fuel.Name, fuel.Count, b.GetBurnTime())
	fmt.Println(boiler.Wrap("turbine_0") == nil, len(boiler.FindAll()))

	t := steamturbine.Find()
	t.SetValve(0.8)
	t.SetLoad(0.65)
	reset := t.Reset()
	fmt.Println(t.GetRotorSpeed(), t.GetSteamRate(), t.GetValve(), t.GetLoad(), t.GetEfficiency(), t.GetOutput(), t.IsTripped(), reset, t.GetEnergy(), t.GetEnergyCapacity())

	w := windturbine.Find()
	w.SetPitch(45)
	w.SetBrake(true)
	fmt.Println(w.GetWindSpeed(), w.GetRotorSpeed(), w.GetPitch(), w.GetBrake(), w.GetOutput(), w.GetDamage(), w.IsBroken(), w.GetObstruction(), w.GetEnergy(), w.GetEnergyCapacity())
	fmt.Println(w.GetBladeLength(), w.GetRatedSpeed(), w.GetRatedPower(), w.BladeLength(), w.RatedSpeed(), w.RatedPower())

	h := hydroturbine.Find()
	h.SetGate(1)
	fmt.Println(h.GetFlow(), h.GetGate(), h.GetOutput(), h.GetEnergy(), h.GetEnergyCapacity())

	f := fissionreactor.Find()
	f.SetControlRods(0.5)
	f.Scram()
	fmt.Println(f.GetControlRods(), f.GetPower(), f.GetReactivity(), f.GetTemperature(), f.GetMaxTemperature(), f.GetSteamRate(), f.GetXenon())
	fmt.Println(f.GetFuelRods(), f.GetFuel(), f.GetCoolant(), f.GetModerators(), f.GetShielding(), f.GetRadiation())

	r := rtg.Find()
	var same *rtg.Rtg = r
	fmt.Println(same.Name(), r.GetOutput(), r.GetFuelRods(), r.GetFuelLeft(), r.GetEnergy(), r.GetEnergyCapacity())

	bb := batterybank.Find()
	bb.SetMode("charge")
	fmt.Println(bb.GetEnergy(), bb.GetEnergyCapacity(), bb.GetFill(), bb.GetInputRate(), bb.GetOutputRate(), bb.GetMode())

	g := gridinterface.Find()
	fmt.Println(g.GetDevices(), g.GetSupply(), g.GetDemand(), g.GetTransfer(), g.GetStored(), g.GetStorageCapacity(), g.GetLimit(), g.IsPowered(), g.GetCableCount())

	// The lamps are on the grid: found through the grid interface by their names, lamp_0 and lamp_1.
	lamps := lamp.FindAll()
	for _, l := range lamps {
		l.SetBrightness(12)
		l.SetOn(true)
	}
	l := lamp.Find()
	l.SetColour(0xFFAA00)
	l.SetColor(0x00FFFF)
	fmt.Println(len(lamps), l.Name(), lamp.Wrap("lamp_1").Name(), lamp.Wrap("grid_0") == nil, l.IsOn(), l.GetBrightness(), l.GetColour(), l.GetColor(), l.IsPowered(), l.IsLit(), l.GetKind(), l.GetPowerUse())

	ms := machine.FindAll()
	fmt.Println(len(ms), ms[0].Name(), ms[1].Name(), ms[2].Name(), machine.Wrap("crusher_0") != nil, machine.Wrap("lamp_0") == nil)
	m := machine.Find()
	ok, why := m.Start(16)
	fmt.Println(ok, why == "", m.IsRunning(), m.GetRemaining(), m.GetProgress(), m.GetMade(), m.GetEnergyUse(), m.GetEnergy(), m.GetEnergyCapacity())
	rec := m.GetRecipe()
	fmt.Println(rec.Inputs, rec.Output, rec.Energy, rec.Time, m.GetItems())
	m.Stop()
	c := machine.Wrap("crusher_0")
	ok, why = c.Start()
	fmt.Println(ok, why, c.IsRunning(), c.GetRemaining(), c.GetRecipe() == nil, len(c.GetItems()))

	cf := centrifuge.Find()
	cf.SetSpeed(1500)
	started, _ := cf.Start(2)
	fmt.Println(started, cf.GetSpeed(), cf.GetTargetSpeed(), cf.GetVibration(), cf.IsCrashed(), cf.IsRunning(), cf.GetRemaining(), cf.GetProgress(), cf.GetMade(), cf.GetEnergyUse())
	var cr *machine.Recipe = cf.GetRecipe()
	fmt.Println(cr.Inputs[0].Name, cr.Inputs[0].Count, cr.Output.Name, cr.Energy, cr.Time, cf.GetItems(), cf.GetEnergy(), cf.GetEnergyCapacity())
	fixed, reason := cf.Repair()
	cf.Stop()
	fmt.Println(fixed, reason)

	for i := 0; i < 6; i++ {
		ev := event.PullEvent()
		switch ev.Name {
		case "turbine_trip", "reactor_alarm", "reactor_scram":
			fmt.Println(ev.Name, ev.Side, ev.Reason)
		case "turbine_damaged":
			fmt.Println("damaged", ev.Side, ev.Damage)
		case "machine_done":
			fmt.Println("done", ev.Side, ev.Made, ev.Reason)
		case "centrifuge_crash":
			fmt.Println("crash", ev.Side, ev.Damage, ev.Made)
		}
	}
}
