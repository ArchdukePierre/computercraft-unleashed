// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

public class GoDevicesTest {
    @Test
    public void devicesAndEvents() throws IOException, URISyntaxException {
        var dir = Path.of(Objects.requireNonNull(GoDevicesTest.class.getResource("/dan200/computercraft/core/lang/golang/devices")).toURI());
        var source = Files.readString(dir.resolve("devices.go"), StandardCharsets.UTF_8);
        var fakes = Files.readString(dir.resolve("fakes.lua"), StandardCharsets.UTF_8);
        var compiled = new GoCompiler().compile(source, "@/devices.go");
        assertNotNull(compiled.lua(), () -> LuaHarness.describe(compiled.diagnostics()));

        var result = LuaHarness.run(fakes + "\n" + compiled.lua(), "@/devices.go");
        var record = System.getenv("RECORD_GO_DEVICES");
        if (record != null) Files.writeString(Path.of(record), result.all(), StandardCharsets.UTF_8);
        assertNull(result.error(), result::all);
        var expected = Files.readString(dir.resolve("devices.expected"), StandardCharsets.UTF_8).replace("\r\n", "\n");
        assertEquals(expected, result.output());
    }

    @Test
    public void unleashedMachines() throws IOException, URISyntaxException {
        var dir = Path.of(Objects.requireNonNull(GoDevicesTest.class.getResource("/dan200/computercraft/core/lang/golang/devices")).toURI());
        var source = Files.readString(dir.resolve("unleashed.go"), StandardCharsets.UTF_8);
        var fakes = Files.readString(dir.resolve("unleashed_fakes.lua"), StandardCharsets.UTF_8);
        var compiled = new GoCompiler().compile(source, "@/unleashed.go");
        assertNotNull(compiled.lua(), () -> LuaHarness.describe(compiled.diagnostics()));

        var result = LuaHarness.run(fakes + "\n" + compiled.lua(), "@/unleashed.go");
        var record = System.getenv("RECORD_GO_UNLEASHED");
        if (record != null) Files.writeString(Path.of(record), result.all(), StandardCharsets.UTF_8);
        assertNull(result.error(), result::all);
        var expected = Files.readString(dir.resolve("unleashed.expected"), StandardCharsets.UTF_8).replace("\r\n", "\n");
        assertEquals(expected, result.output());
    }

    @Test
    public void unleashedPower() throws IOException, URISyntaxException {
        var dir = Path.of(Objects.requireNonNull(GoDevicesTest.class.getResource("/dan200/computercraft/core/lang/golang/devices")).toURI());
        var source = Files.readString(dir.resolve("power.go"), StandardCharsets.UTF_8);
        var fakes = Files.readString(dir.resolve("power_fakes.lua"), StandardCharsets.UTF_8);
        var compiled = new GoCompiler().compile(source, "@/power.go");
        assertNotNull(compiled.lua(), () -> LuaHarness.describe(compiled.diagnostics()));

        var result = LuaHarness.run(fakes + "\n" + compiled.lua(), "@/power.go");
        var record = System.getenv("RECORD_GO_POWER");
        if (record != null) Files.writeString(Path.of(record), result.all(), StandardCharsets.UTF_8);
        assertNull(result.error(), result::all);
        var expected = Files.readString(dir.resolve("power.expected"), StandardCharsets.UTF_8).replace("\r\n", "\n");
        assertEquals(expected, result.output());
    }

    @Test
    public void powerHelpExampleCompiles() {
        var source = """
            package main

            import (
                "cc/lamp"
                "cc/steamturbine"
                "fmt"
                "time"
            )

            func main() {
                lamps := lamp.FindAll()
                for _, l := range lamps {
                    l.SetBrightness(12)
                    l.SetOn(true)
                }
                fmt.Println(len(lamps), "lamps on")
                turbine := steamturbine.Find()
                if turbine == nil {
                    fmt.Println("No steam turbine found")
                    return
                }
                turbine.SetValve(1)
                for {
                    if turbine.IsTripped() {
                        turbine.Reset()
                    }
                    rpm := turbine.GetRotorSpeed()
                    load := turbine.GetLoad() + (rpm-1800)/4000
                    if load < 0 {
                        load = 0
                    } else if load > 1 {
                        load = 1
                    }
                    turbine.SetLoad(load)
                    fmt.Printf("%.0f RPM, load %.2f, %d FE/t\\n", rpm, load, turbine.GetOutput())
                    time.Sleep(time.Second)
                }
            }
            """;
        var compiled = new GoCompiler().compile(source, "@/power.go");
        assertNotNull(compiled.lua(), () -> LuaHarness.describe(compiled.diagnostics()));
    }

    @Test
    public void unleashedHelpExampleCompiles() {
        var source = """
            package main

            import (
                "cc/arcontroller"
                "cc/fusionreactor"
                "fmt"
                "time"
            )

            func main() {
                reactor := fusionreactor.Find()
                hud := arcontroller.Find()
                if reactor == nil || hud == nil {
                    fmt.Println("Needs a fusion reactor and an AR controller")
                    return
                }
                if ok, why := reactor.Ignite(); !ok {
                    fmt.Println("Cannot ignite:", why)
                    return
                }
                hud.Clear()
                label := hud.AddText(10, 10, "Fusion", 0xFFFFFF)
                bar := hud.AddBar(10, 22, 120, 6, 0)
                for reactor.IsIgnited() {
                    if reactor.GetStability() < 0.5 {
                        reactor.SetFieldStrength(reactor.GetFieldStrength() + 0.05)
                    }
                    t := reactor.GetTemperature()
                    hud.SetText(label, fmt.Sprintf("Fusion %.0f MK, %.0f FE/t", t, reactor.GetNetOutput()))
                    hud.SetValue(bar, t/150)
                    time.Sleep(time.Second)
                }
                fmt.Println("The reactor went out")
            }
            """;
        var compiled = new GoCompiler().compile(source, "@/fusion.go");
        assertNotNull(compiled.lua(), () -> LuaHarness.describe(compiled.diagnostics()));
    }

    @Test
    public void helpExampleCompiles() {
        var source = """
            package main

            import (
                "cc/colors"
                "cc/event"
                "cc/monitor"
                "fmt"
            )

            func main() {
                mon := monitor.Find()
                if mon == nil {
                    fmt.Println("No monitor attached")
                    return
                }
                mon.SetTextScale(0.5)
                mon.Clear()
                w, h := mon.GetSize()
                mon.WriteAt(1, 1, fmt.Sprintf("%dx%d, touch me", w, h), colors.Yellow, colors.Black)
                for n := 1; ; n++ {
                    ev := event.PullEvent("monitor_touch")
                    mon.WriteAt(ev.X, ev.Y, fmt.Sprint(n))
                }
            }
            """;
        var compiled = new GoCompiler().compile(source, "@/example.go");
        assertNotNull(compiled.lua(), () -> LuaHarness.describe(compiled.diagnostics()));
    }

    @Test
    public void everyPackageCompiles() {
        var source = """
            package main

            import (
                "cc/clipboard"
                "cc/commandblock"
                "cc/commands"
                "cc/computer"
                "cc/disk"
                "cc/drive"
                "cc/energystorage"
                "cc/fluidstorage"
                "cc/holoprojector"
                "cc/inventory"
                "cc/modem"
                "cc/monitor"
                "cc/pocket"
                "cc/printer"
                "cc/quantumrelay"
                "cc/redstonerelay"
                "cc/speaker"
                "cc/workbench"
            )

            func main() {
                h := holoprojector.Find()
                h.SetSize(10, 4)
                h.SetScale(h.GetScale())
                h.SetOpacity(h.GetOpacity())
                h.WriteAt(1, 1, "x")
                _ = h.GetPaletteColor(1) + h.GetTextColour() + h.GetBackgroundColor()
                h.SetCursorBlink(!h.GetCursorBlink())
                h.Scroll(1)
                h.ClearLine()
                m := monitor.Find()
                m.SetTextColour(1)
                m.SetBackgroundColour(2)
                p := printer.Find()
                p.SetCursorPos(1, 2)
                _, _ = p.GetCursorPos()
                _ = p.EndPage() && p.GetPaperLevel() > 0
                p.Write("x")
                s := speaker.Find()
                _ = s.PlaySound("minecraft:block.note_block.harp", 1, 2) && s.PlayAudio([]int{0, 1, -1})
                s.Stop()
                d := drive.Find()
                d.SetDiskLabel("a")
                d.SetDiskLabel()
                _ = d.IsDiskPresent() && d.HasData() && d.HasAudio()
                _ = d.GetDiskLabel() + d.GetMountPath() + d.GetAudioTitle()
                d.PlayAudio()
                d.StopAudio()
                d.EjectDisk()
                _ = d.GetDiskID() + len(disk.FindAll())
                _ = disk.IsPresent("left") && disk.HasData("left") && disk.HasAudio("left")
                _ = disk.GetLabel("left") + disk.GetMountPath("left") + disk.GetAudioTitle("left")
                disk.SetLabel("left", "x")
                disk.PlayAudio("left")
                disk.StopAudio("left")
                disk.Eject("left")
                _ = disk.GetID("left")
                mo := modem.Wrap("top")
                mo.Open(1)
                mo.Close(1)
                mo.CloseAll()
                _ = mo.IsOpen(1) && mo.IsWireless() && mo.IsPresentRemote("a") && mo.HasTypeRemote("a", "b")
                _ = mo.GetTypeRemote("a") + mo.GetNameLocal()
                _ = mo.GetMethodsRemote("a")
                r := redstonerelay.Find()
                r.SetOutput("top", r.GetOutput("top") || r.GetInput("top"))
                r.SetAnalogOutput("top", r.GetAnalogOutput("top")+r.GetAnalogInput("top"))
                r.SetBundledOutput("top", r.GetBundledOutput("top")|r.GetBundledInput("top"))
                _ = r.TestBundledInput("top", 1)
                c := computer.Wrap("left")
                c.Shutdown()
                c.Reboot()
                _ = c.IsOn()
                cb := commandblock.Find()
                cb.SetCommand(cb.GetCommand())
                _, _ = cb.RunCommand()
                q := quantumrelay.Find()
                q.SetEnabled(!q.IsEnabled())
                _, _ = workbench.Find().Craft(1)
                _, _ = workbench.Find().Craft()
                inv := inventory.Find()
                _ = inv.GetItemLimit(1) + inv.PullItems("a", 1) + inv.PushItems("a", 1, 2)
                f := fluidstorage.Find()
                _ = f.PushFluid("a") + f.PullFluid("a", 100, "minecraft:water")
                e := energystorage.Find()
                _ = e.GetEnergy() + e.GetEnergyCapacity()
                _, _ = commands.Exec("say hi")
                _ = commands.ExecAsync("say hi") + len(commands.List()) + len(commands.GetBlockInfos(0, 0, 0, 1, 1, 1))
                _, _, _ = commands.GetBlockPosition()
                _ = commands.GetBlockInfo(0, 0, 0)
                _, _ = pocket.EquipBack()
                _, _ = pocket.UnequipBack()
                _ = clipboard.Set("x")
                _ = computer.ID()
            }
            """;
        var compiled = new GoCompiler().compile(source, "@/all.go");
        assertNotNull(compiled.lua(), () -> LuaHarness.describe(compiled.diagnostics()));
    }
}
