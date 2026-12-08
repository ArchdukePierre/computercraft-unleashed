// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

final class JavaStubsCC {
    private JavaStubsCC() {
    }

    private static final String APIS = """
        package cc;

        import java.util.*;

        public final class LuaObject {
            @L("J.cc.call($0, $1, $2)") public Object[] call(String method, Object... args);
            @L("J.cc.call1($0, $1, $2)") public Object callOne(String method, Object... args);
            @L("J.cc.get($0, $1)") public Object get(String key);
            @L("J.cc.set($0, $1, $2)") public void set(String key, Object value);
            @L("J.cc.has($0, $1)") public boolean has(String key);
            @L("J.cc.keys($0)") public String[] keys();
            @L("J.cc.raw($0)") public Object raw();
            @L("J.cc.objToString($0)") public String toString();
        }

        public class LuaException extends RuntimeException {
            @N("initMsg") public LuaException(String message);
        }

        public final class Lua {
            @L("J.cc.callGlobal($1, $2)") public static Object[] call(String function, Object... args);
            @L("J.cc.callGlobal1($1, $2)") public static Object callOne(String function, Object... args);
            @L("J.cc.global($1)") public static Object global(String name);
            @L("J.cc.globalObject($1)") public static LuaObject object(String name);
            @L("J.cc.toJava($1)") public static Object toJava(Object value);
        }

        public final class Term {
            @L("term.write(J.tostr($1))") public static void write(Object text);
            @L("print(J.tostr($1))") public static void print(Object text);
            @L("term.clear()") public static void clear();
            @L("term.clearLine()") public static void clearLine();
            @L("term.setCursorPos($1, $2)") public static void setCursorPos(int x, int y);
            @L("J.cc.intPair(term.getCursorPos())") public static int[] getCursorPos();
            @L("J.cc.intPair(term.getSize())") public static int[] getSize();
            @L("term.setTextColour($1)") public static void setTextColor(int color);
            @L("term.setTextColour($1)") public static void setTextColour(int color);
            @L("term.setBackgroundColour($1)") public static void setBackgroundColor(int color);
            @L("term.setBackgroundColour($1)") public static void setBackgroundColour(int color);
            @L("term.getTextColour()") public static int getTextColor();
            @L("term.getTextColour()") public static int getTextColour();
            @L("term.getBackgroundColour()") public static int getBackgroundColor();
            @L("term.getBackgroundColour()") public static int getBackgroundColour();
            @L("term.isColour()") public static boolean isColor();
            @L("term.isColour()") public static boolean isColour();
            @L("term.scroll($1)") public static void scroll(int n);
            @L("term.setCursorBlink($1)") public static void setCursorBlink(boolean b);
            @L("term.getCursorBlink()") public static boolean getCursorBlink();
            @L("term.blit($1, $2, $3)") public static void blit(String text, String fg, String bg);
            @L("J.cc.wrapObject(term.current())") public static LuaObject current();
            @L("J.cc.wrapObject(term.redirect(J.cc.raw($1)))") public static LuaObject redirect(LuaObject target);
            @L("J.cc.wrapObject(term.native())") public static LuaObject nativeTerm();
            @L("term.setPaletteColour($1, $2)") public static void setPaletteColor(int color, int rgb);
        }

        public final class Turtle {
            @L("J.cc.ok(turtle.forward())") public static boolean forward();
            @L("J.cc.ok(turtle.back())") public static boolean back();
            @L("J.cc.ok(turtle.up())") public static boolean up();
            @L("J.cc.ok(turtle.down())") public static boolean down();
            @L("J.cc.ok(turtle.turnLeft())") public static boolean turnLeft();
            @L("J.cc.ok(turtle.turnRight())") public static boolean turnRight();
            @L("J.cc.ok(turtle.dig())") public static boolean dig();
            @L("J.cc.ok(turtle.digUp())") public static boolean digUp();
            @L("J.cc.ok(turtle.digDown())") public static boolean digDown();
            @L("J.cc.ok(turtle.place())") public static boolean place();
            @L("J.cc.ok(turtle.placeUp())") public static boolean placeUp();
            @L("J.cc.ok(turtle.placeDown())") public static boolean placeDown();
            @L("J.cc.ok(turtle.attack())") public static boolean attack();
            @L("J.cc.ok(turtle.attackUp())") public static boolean attackUp();
            @L("J.cc.ok(turtle.attackDown())") public static boolean attackDown();
            @L("turtle.detect()") public static boolean detect();
            @L("turtle.detectUp()") public static boolean detectUp();
            @L("turtle.detectDown()") public static boolean detectDown();
            @L("turtle.compare()") public static boolean compare();
            @L("turtle.compareUp()") public static boolean compareUp();
            @L("turtle.compareDown()") public static boolean compareDown();
            @L("turtle.compareTo($1)") public static boolean compareTo(int slot);
            @L("J.cc.ok(turtle.select($1))") public static boolean select(int slot);
            @L("turtle.getSelectedSlot()") public static int getSelectedSlot();
            @L("turtle.getItemCount()") public static int getItemCount();
            @L("turtle.getItemCount($1)") public static int getItemCount(int slot);
            @L("turtle.getItemSpace()") public static int getItemSpace();
            @L("turtle.getItemSpace($1)") public static int getItemSpace(int slot);
            @L("J.cc.toJava(turtle.getItemDetail())") public static Map<String, Object> getItemDetail();
            @L("J.cc.toJava(turtle.getItemDetail($1))") public static Map<String, Object> getItemDetail(int slot);
            @L("J.cc.ok(turtle.suck())") public static boolean suck();
            @L("J.cc.ok(turtle.suck($1))") public static boolean suck(int count);
            @L("J.cc.ok(turtle.suckUp())") public static boolean suckUp();
            @L("J.cc.ok(turtle.suckDown())") public static boolean suckDown();
            @L("J.cc.ok(turtle.drop())") public static boolean drop();
            @L("J.cc.ok(turtle.drop($1))") public static boolean drop(int count);
            @L("J.cc.ok(turtle.dropUp())") public static boolean dropUp();
            @L("J.cc.ok(turtle.dropDown())") public static boolean dropDown();
            @L("J.cc.fuel(turtle.getFuelLevel())") public static int getFuelLevel();
            @L("J.cc.fuel(turtle.getFuelLimit())") public static int getFuelLimit();
            @L("J.cc.ok(turtle.refuel())") public static boolean refuel();
            @L("J.cc.ok(turtle.refuel($1))") public static boolean refuel(int count);
            @L("J.cc.ok(turtle.transferTo($1))") public static boolean transferTo(int slot);
            @L("J.cc.ok(turtle.transferTo($1, $2))") public static boolean transferTo(int slot, int count);
            @L("J.cc.ok(turtle.equipLeft())") public static boolean equipLeft();
            @L("J.cc.ok(turtle.equipRight())") public static boolean equipRight();
            @L("J.cc.ok(turtle.craft())") public static boolean craft();
            @L("J.cc.ok(turtle.craft($1))") public static boolean craft(int limit);
            @L("J.cc.pack(turtle.inspect())") public static Object[] inspect();
            @L("J.cc.pack(turtle.inspectUp())") public static Object[] inspectUp();
            @L("J.cc.pack(turtle.inspectDown())") public static Object[] inspectDown();
        }

        public final class Os {
            @L("os.getComputerID()") public static int getComputerID();
            @L("os.getComputerID()") public static int computerID();
            @L("os.getComputerLabel()") public static String getComputerLabel();
            @L("os.setComputerLabel($1)") public static void setComputerLabel(String label);
            @L("os.clock()") public static double clock();
            @L("os.time()") public static double time();
            @L("os.time($1)") public static double time(String locale);
            @L("os.day()") public static int day();
            @L("os.day($1)") public static int day(String locale);
            @L("os.epoch($1)") public static long epoch(String locale);
            @L("os.epoch()") public static long epoch();
            @L("os.sleep($1)") public static void sleep(double seconds);
            @L("J.cc.pack(os.pullEvent())") public static Object[] pullEvent();
            @L("J.cc.pack(os.pullEvent($1))") public static Object[] pullEvent(String filter);
            @L("J.cc.pack(os.pullEventRaw())") public static Object[] pullEventRaw();
            @L("J.cc.pack(os.pullEventRaw($1))") public static Object[] pullEventRaw(String filter);
            @L("J.cc.queueEvent($1, $2)") public static void queueEvent(String name, Object... args);
            @L("os.startTimer($1)") public static int startTimer(double seconds);
            @L("os.cancelTimer($1)") public static void cancelTimer(int id);
            @L("os.setAlarm($1)") public static int setAlarm(double time);
            @L("os.cancelAlarm($1)") public static void cancelAlarm(int id);
            @L("os.shutdown()") public static void shutdown();
            @L("os.reboot()") public static void reboot();
            @L("os.version()") public static String version();
            @L("J.cc.run($1, $2)") public static boolean run(String path, String... args);
        }

        public final class Fs {
            @L("fs.exists($1)") public static boolean exists(String path);
            @L("fs.isDir($1)") public static boolean isDir(String path);
            @L("fs.isReadOnly($1)") public static boolean isReadOnly(String path);
            @L("J.cc.stringArray(fs.list($1))") public static String[] list(String path);
            @L("fs.makeDir($1)") public static void makeDir(String path);
            @L("fs.delete($1)") public static void delete(String path);
            @L("fs.move($1, $2)") public static void move(String from, String to);
            @L("fs.copy($1, $2)") public static void copy(String from, String to);
            @L("fs.getSize($1)") public static long getSize(String path);
            @L("fs.getFreeSpace($1)") public static long getFreeSpace(String path);
            @L("fs.getCapacity($1)") public static long getCapacity(String path);
            @L("fs.getName($1)") public static String getName(String path);
            @L("fs.getDir($1)") public static String getDir(String path);
            @L("fs.combine($1, $2)") public static String combine(String a, String b);
            @L("fs.getDrive($1)") public static String getDrive(String path);
            @L("J.cc.stringArray(fs.find($1))") public static String[] find(String pattern);
            @L("J.cc.openFile($1, $2)") public static FileHandle open(String path, String mode);
            @L("J.cc.readAll($1)") public static String readAll(String path);
            @L("J.cc.writeAll($1, $2)") public static void writeAll(String path, String text);
            @L("J.cc.appendAll($1, $2)") public static void append(String path, String text);
            @L("J.cc.readLines($1)") public static List<String> readLines(String path);
        }

        public final class FileHandle implements AutoCloseable {
            @L("J.cc.fcall($0, 'readLine')") public String readLine();
            @L("J.cc.fcall($0, 'readAll')") public String readAll();
            @L("J.cc.fcall($0, 'read')") public String read();
            @L("J.cc.fcall($0, 'read', $1)") public String read(int count);
            @L("J.cc.fcall($0, 'write', J.tostr($1))") public void write(Object text);
            @L("J.cc.fcall($0, 'writeLine', J.tostr($1))") public void writeLine(Object text);
            @L("J.cc.fcall($0, 'flush')") public void flush();
            @L("J.cc.fcall($0, 'close')") public void close();
        }

        public final class Peripheral {
            @L("J.cc.wrapObject(peripheral.wrap($1))") public static LuaObject wrap(String side);
            @L("J.cc.wrapObject((peripheral.find($1)))") public static LuaObject find(String type);
            @L("J.cc.wrapAll(peripheral.find($1))") public static LuaObject[] findAll(String type);
            @L("J.cc.stringArray(peripheral.getNames())") public static String[] getNames();
            @L("peripheral.isPresent($1)") public static boolean isPresent(String side);
            @L("(peripheral.getType($1))") public static String getType(String side);
            @L("peripheral.hasType($1, $2)") public static boolean hasType(String side, String type);
            @L("J.cc.stringArray(peripheral.getMethods($1))") public static String[] getMethods(String side);
            @L("J.cc.callPeripheral($1, $2, $3)") public static Object[] call(String side, String method, Object... args);
        }

        public final class Redstone {
            @L("rs.getInput($1)") public static boolean getInput(String side);
            @L("rs.setOutput($1, $2)") public static void setOutput(String side, boolean on);
            @L("rs.getOutput($1)") public static boolean getOutput(String side);
            @L("rs.getAnalogInput($1)") public static int getAnalogInput(String side);
            @L("rs.setAnalogOutput($1, $2)") public static void setAnalogOutput(String side, int level);
            @L("rs.getAnalogOutput($1)") public static int getAnalogOutput(String side);
            @L("rs.getBundledInput($1)") public static int getBundledInput(String side);
            @L("rs.getBundledOutput($1)") public static int getBundledOutput(String side);
            @L("rs.setBundledOutput($1, $2)") public static void setBundledOutput(String side, int colors);
            @L("rs.testBundledInput($1, $2)") public static boolean testBundledInput(String side, int color);
            @L("J.cc.stringArray(rs.getSides())") public static String[] getSides();
        }

        public final class Rednet {
            @L("rednet.open($1)") public static void open(String side);
            @L("rednet.close($1)") public static void close(String side);
            @L("rednet.close()") public static void close();
            @L("rednet.isOpen($1)") public static boolean isOpen(String side);
            @L("rednet.isOpen()") public static boolean isOpen();
            @L("rednet.send($1, J.cc.toLua($2))") public static boolean send(int id, Object message);
            @L("rednet.send($1, J.cc.toLua($2), $3)") public static boolean send(int id, Object message, String protocol);
            @L("rednet.broadcast(J.cc.toLua($1))") public static void broadcast(Object message);
            @L("rednet.broadcast(J.cc.toLua($1), $2)") public static void broadcast(Object message, String protocol);
            @L("J.cc.receive(nil, nil)") public static Object[] receive();
            @L("J.cc.receive($1, nil)") public static Object[] receive(String protocol);
            @L("J.cc.receive(nil, $1)") public static Object[] receive(double timeout);
            @L("J.cc.receive($1, $2)") public static Object[] receive(String protocol, double timeout);
            @L("rednet.host($1, $2)") public static void host(String protocol, String hostname);
            @L("rednet.unhost($1)") public static void unhost(String protocol);
            @L("(rednet.lookup($1, $2))") public static Integer lookup(String protocol, String hostname);
            @L("J.cc.intArray(rednet.lookup($1))") public static int[] lookup(String protocol);
        }

        public final class Colors {
            @L("1") public static final int WHITE;
            @L("2") public static final int ORANGE;
            @L("4") public static final int MAGENTA;
            @L("8") public static final int LIGHT_BLUE;
            @L("16") public static final int YELLOW;
            @L("32") public static final int LIME;
            @L("64") public static final int PINK;
            @L("128") public static final int GRAY;
            @L("128") public static final int GREY;
            @L("256") public static final int LIGHT_GRAY;
            @L("256") public static final int LIGHT_GREY;
            @L("512") public static final int CYAN;
            @L("1024") public static final int PURPLE;
            @L("2048") public static final int BLUE;
            @L("4096") public static final int BROWN;
            @L("8192") public static final int GREEN;
            @L("16384") public static final int RED;
            @L("32768") public static final int BLACK;
            @L("J.cc.colorsCombine($1)") public static int combine(int... colors);
            @L("J.cc.colorsSubtract($1, $2)") public static int subtract(int colors, int... remove);
            @L("(bit32.band($1, $2) ~= 0)") public static boolean test(int colors, int color);
            @L("colors.toBlit($1)") public static String toBlit(int color);
            @L("colors.fromBlit($1)") public static int fromBlit(String hex);
            @L("colors.packRGB($1, $2, $3)") public static int packRGB(double r, double g, double b);
        }

        public final class Colours {
            @L("1") public static final int WHITE;
            @L("2") public static final int ORANGE;
            @L("4") public static final int MAGENTA;
            @L("8") public static final int LIGHT_BLUE;
            @L("16") public static final int YELLOW;
            @L("32") public static final int LIME;
            @L("64") public static final int PINK;
            @L("128") public static final int GREY;
            @L("256") public static final int LIGHT_GREY;
            @L("512") public static final int CYAN;
            @L("1024") public static final int PURPLE;
            @L("2048") public static final int BLUE;
            @L("4096") public static final int BROWN;
            @L("8192") public static final int GREEN;
            @L("16384") public static final int RED;
            @L("32768") public static final int BLACK;
        }

        public final class Keys {
            @L("keys.enter") public static final int ENTER;
            @L("keys.space") public static final int SPACE;
            @L("keys.up") public static final int UP;
            @L("keys.down") public static final int DOWN;
            @L("keys.left") public static final int LEFT;
            @L("keys.right") public static final int RIGHT;
            @L("keys.backspace") public static final int BACKSPACE;
            @L("keys.tab") public static final int TAB;
            @L("keys.leftShift") public static final int LEFT_SHIFT;
            @L("keys.leftCtrl") public static final int LEFT_CTRL;
            @L("keys.q") public static final int Q;
            @L("keys.w") public static final int W;
            @L("keys.a") public static final int A;
            @L("keys.s") public static final int S;
            @L("keys.d") public static final int D;
            @L("keys.e") public static final int E;
            @L("keys.x") public static final int X;
            @L("keys.y") public static final int Y;
            @L("keys.n") public static final int N;
            @L("(keys.getName($1))") public static String getName(int code);
            @L("keys[$1]") public static int get(String name);
        }

        public final class Textutils {
            @L("textutils.serialize(J.cc.toLua($1))") public static String serialize(Object value);
            @L("J.cc.toJava(textutils.unserialize($1))") public static Object unserialize(String text);
            @L("textutils.serializeJSON(J.cc.toLua($1))") public static String serializeJSON(Object value);
            @L("J.cc.toJava(textutils.unserializeJSON($1))") public static Object unserializeJSON(String text);
            @L("textutils.formatTime($1, $2)") public static String formatTime(double time, boolean twentyFour);
            @L("textutils.slowPrint($1)") public static void slowPrint(String text);
            @L("textutils.slowWrite($1)") public static void slowWrite(String text);
            @L("textutils.urlEncode($1)") public static String urlEncode(String text);
            @L("textutils.pagedPrint($1)") public static void pagedPrint(String text);
        }

        public final class Http {
            @L("J.cc.httpGet($1)") public static String get(String url);
            @L("J.cc.httpPost($1, $2)") public static String post(String url, String body);
            @L("J.cc.wrapObject(http.get($1))") public static LuaObject request(String url);
            @L("(http.checkURL($1))") public static boolean checkURL(String url);
        }

        public final class Gps {
            @L("J.cc.locate(nil)") public static double[] locate();
            @L("J.cc.locate($1)") public static double[] locate(double timeout);
        }

        public final class Settings {
            @L("J.cc.toJava(settings.get($1))") public static Object get(String name);
            @L("J.cc.toJava(settings.get($1, J.cc.toLua($2)))") public static Object get(String name, Object def);
            @L("settings.set($1, J.cc.toLua($2))") public static void set(String name, Object value);
            @L("settings.unset($1)") public static void unset(String name);
            @L("settings.clear()") public static void clear();
            @L("J.cc.stringArray(settings.getNames())") public static String[] getNames();
            @L("settings.save()") public static boolean save();
            @L("settings.load()") public static boolean load();
        }

        public final class Parallel {
            @L("J.cc.parallel('waitForAny', $1)") public static void waitForAny(Runnable... tasks);
            @L("J.cc.parallel('waitForAll', $1)") public static void waitForAll(Runnable... tasks);
        }

        public final class Disk {
            @L("disk.isPresent($1)") public static boolean isPresent(String side);
            @L("disk.getLabel($1)") public static String getLabel(String side);
            @L("disk.setLabel($1, $2)") public static void setLabel(String side, String label);
            @L("disk.hasData($1)") public static boolean hasData(String side);
            @L("disk.getMountPath($1)") public static String getMountPath(String side);
            @L("disk.hasAudio($1)") public static boolean hasAudio(String side);
            @L("J.cc.str((disk.getAudioTitle($1)))") public static String getAudioTitle(String side);
            @L("disk.playAudio($1)") public static void playAudio(String side);
            @L("disk.stopAudio($1)") public static void stopAudio(String side);
            @L("disk.eject($1)") public static void eject(String side);
            @L("disk.getID($1)") public static int getID(String side);
        }

        public final class Shell {
            @L("J.cc.run($1, $2)") public static boolean run(String command, String... args);
            @L("shell.dir()") public static String dir();
            @L("shell.resolve($1)") public static String resolve(String path);
            @L("shell.getRunningProgram()") public static String getRunningProgram();
        }

        public final class Commands {
            @L("J.cc.cmdExec($1)") public static Object[] exec(String command);
            @L("J.cc.api('commands', 'execAsync', $1)") public static int execAsync(String command);
            @L("J.cc.stringArray(J.cc.api('commands', 'list'))") public static String[] list();
            @L("J.cc.apiInts('commands', 'getBlockPosition')") public static int[] getBlockPosition();
            @L("J.cc.toJava(J.cc.api('commands', 'getBlockInfo', $1, $2, $3))") public static Map<String, Object> getBlockInfo(int x, int y, int z);
            @L("J.cc.listOf(J.cc.api('commands', 'getBlockInfos', $1, $2, $3, $4, $5, $6))") public static List<Map<String, Object>> getBlockInfos(int x1, int y1, int z1, int x2, int y2, int z2);
        }

        public final class Pocket {
            @L("J.cc.apiAll('pocket', 'equipBack')") public static Object[] equipBack();
            @L("J.cc.apiAll('pocket', 'unequipBack')") public static Object[] unequipBack();
        }

        public final class Clipboard {
            @L("J.cc.ok(J.cc.api('clipboard', 'set', J.tostr($1)))") public static boolean set(Object text);
        }
        """;

    private static final String DEVICES = """
        public abstract class Device {
            @L("J.cc.dname($0)") public String getName();
            @L("J.cc.dname($0)") public String name();
            @L("J.cc.dcall($0, $1, $2)") public Object[] call(String method, Object... args);
            @L("J.cc.dcall1($0, $1, $2)") public Object callOne(String method, Object... args);
        }

        public abstract class TerminalDevice extends Device {
            @L("J.cc.dc($0, 'write', J.tostr($1))") public void write(Object text);
            @L("J.cc.dc($0, 'clear')") public void clear();
            @L("J.cc.dc($0, 'clearLine')") public void clearLine();
            @L("J.cc.dc($0, 'scroll', $1)") public void scroll(int lines);
            @L("J.cc.dc($0, 'setCursorPos', $1, $2)") public void setCursorPos(int x, int y);
            @L("J.cc.dpair($0, 'getCursorPos')") public int[] getCursorPos();
            @L("J.cc.dc($0, 'setCursorBlink', $1)") public void setCursorBlink(boolean on);
            @L("J.cc.dbool($0, 'getCursorBlink')") public boolean getCursorBlink();
            @L("J.cc.dpair($0, 'getSize')") public int[] getSize();
            @L("J.cc.dc($0, 'setTextColour', $1)") public void setTextColour(int colour);
            @L("J.cc.dc($0, 'setTextColour', $1)") public void setTextColor(int color);
            @L("J.cc.dc($0, 'getTextColour')") public int getTextColour();
            @L("J.cc.dc($0, 'getTextColour')") public int getTextColor();
            @L("J.cc.dc($0, 'setBackgroundColour', $1)") public void setBackgroundColour(int colour);
            @L("J.cc.dc($0, 'setBackgroundColour', $1)") public void setBackgroundColor(int color);
            @L("J.cc.dc($0, 'getBackgroundColour')") public int getBackgroundColour();
            @L("J.cc.dc($0, 'getBackgroundColour')") public int getBackgroundColor();
            @L("J.cc.dbool($0, 'isColour')") public boolean isColour();
            @L("J.cc.dbool($0, 'isColour')") public boolean isColor();
            @L("J.cc.dc($0, 'blit', $1, $2, $3)") public void blit(String text, String fg, String bg);
            @L("J.cc.dc($0, 'setPaletteColour', $1, $2)") public void setPaletteColour(int colour, int rgb);
            @L("J.cc.dc($0, 'setPaletteColour', $1, $2)") public void setPaletteColor(int color, int rgb);
            @L("J.cc.dc($0, 'setPaletteColour', $1, $2, $3, $4)") public void setPaletteColour(int colour, double r, double g, double b);
            @L("J.cc.dc($0, 'setPaletteColour', $1, $2, $3, $4)") public void setPaletteColor(int color, double r, double g, double b);
            @L("J.cc.dpalette($0, $1)") public int getPaletteColour(int colour);
            @L("J.cc.dpalette($0, $1)") public int getPaletteColor(int color);
            @L("J.cc.dwriteAt($0, $1, $2, J.tostr($3))") public void writeAt(int x, int y, Object text);
            @L("J.cc.dwriteAt($0, $1, $2, J.tostr($3), $4, $5)") public void writeAt(int x, int y, Object text, int fg, int bg);
        }

        public final class Monitor extends TerminalDevice {
            @L("J.cc.dfind(J.Monitor, 'monitor')") public static Monitor find();
            @L("J.cc.dfindAll(J.Monitor, '[Lcc.Monitor;', 'monitor')") public static Monitor[] findAll();
            @L("J.cc.dwrap(J.Monitor, $1, 'monitor')") public static Monitor wrap(String name);
            @L("J.cc.dc($0, 'setTextScale', $1)") public void setTextScale(double scale);
            @L("J.cc.dc($0, 'getTextScale')") public double getTextScale();
        }

        public final class Holoprojector extends TerminalDevice {
            @L("J.cc.dfind(J.Holoprojector, 'holoprojector')") public static Holoprojector find();
            @L("J.cc.dfindAll(J.Holoprojector, '[Lcc.Holoprojector;', 'holoprojector')") public static Holoprojector[] findAll();
            @L("J.cc.dwrap(J.Holoprojector, $1, 'holoprojector')") public static Holoprojector wrap(String name);
            @L("J.cc.dc($0, 'setSize', $1, $2)") public void setSize(int width, int height);
            @L("J.cc.dc($0, 'setScale', $1)") public void setScale(double scale);
            @L("J.cc.dc($0, 'getScale')") public double getScale();
            @L("J.cc.dc($0, 'setOpacity', $1)") public void setOpacity(double opacity);
            @L("J.cc.dc($0, 'getOpacity')") public double getOpacity();
        }

        public final class Printer extends Device {
            @L("J.cc.dfind(J.Printer, 'printer')") public static Printer find();
            @L("J.cc.dfindAll(J.Printer, '[Lcc.Printer;', 'printer')") public static Printer[] findAll();
            @L("J.cc.dwrap(J.Printer, $1, 'printer')") public static Printer wrap(String name);
            @L("J.cc.dbool($0, 'newPage')") public boolean newPage();
            @L("J.cc.dbool($0, 'endPage')") public boolean endPage();
            @L("J.cc.dc($0, 'write', J.tostr($1))") public void write(Object text);
            @L("J.cc.dc($0, 'setCursorPos', $1, $2)") public void setCursorPos(int x, int y);
            @L("J.cc.dpair($0, 'getCursorPos')") public int[] getCursorPos();
            @L("J.cc.dpair($0, 'getPageSize')") public int[] getPageSize();
            @L("J.cc.dc($0, 'setPageTitle')") public void setPageTitle();
            @L("J.cc.dc($0, 'setPageTitle', $1)") public void setPageTitle(String title);
            @L("J.cc.dc($0, 'getInkLevel')") public int getInkLevel();
            @L("J.cc.dc($0, 'getPaperLevel')") public int getPaperLevel();
        }

        public final class Speaker extends Device {
            @L("J.cc.dfind(J.Speaker, 'speaker')") public static Speaker find();
            @L("J.cc.dfindAll(J.Speaker, '[Lcc.Speaker;', 'speaker')") public static Speaker[] findAll();
            @L("J.cc.dwrap(J.Speaker, $1, 'speaker')") public static Speaker wrap(String name);
            @L("J.cc.dbool($0, 'playNote', $1)") public boolean playNote(String instrument);
            @L("J.cc.dbool($0, 'playNote', $1, $2)") public boolean playNote(String instrument, double volume);
            @L("J.cc.dbool($0, 'playNote', $1, $2, $3)") public boolean playNote(String instrument, double volume, double pitch);
            @L("J.cc.dbool($0, 'playSound', $1)") public boolean playSound(String name);
            @L("J.cc.dbool($0, 'playSound', $1, $2)") public boolean playSound(String name, double volume);
            @L("J.cc.dbool($0, 'playSound', $1, $2, $3)") public boolean playSound(String name, double volume, double pitch);
            @L("J.cc.dbool($0, 'playAudio', J.cc.toLua($1))") public boolean playAudio(int[] samples);
            @L("J.cc.dbool($0, 'playAudio', J.cc.toLua($1), $2)") public boolean playAudio(int[] samples, double volume);
            @L("J.cc.dbool($0, 'playAudio', J.cc.toLua($1))") public boolean playAudio(byte[] samples);
            @L("J.cc.dbool($0, 'playAudio', J.cc.toLua($1), $2)") public boolean playAudio(byte[] samples, double volume);
            @L("J.cc.dbool($0, 'playAudio', J.cc.toLua($1))") public boolean playAudio(List<Integer> samples);
            @L("J.cc.dbool($0, 'playAudio', J.cc.toLua($1), $2)") public boolean playAudio(List<Integer> samples, double volume);
            @L("J.cc.dc($0, 'stop')") public void stop();
        }

        public final class DiskDrive extends Device {
            @L("J.cc.dfind(J.DiskDrive, 'drive')") public static DiskDrive find();
            @L("J.cc.dfindAll(J.DiskDrive, '[Lcc.DiskDrive;', 'drive')") public static DiskDrive[] findAll();
            @L("J.cc.dwrap(J.DiskDrive, $1, 'drive')") public static DiskDrive wrap(String name);
            @L("J.cc.dbool($0, 'isDiskPresent')") public boolean isDiskPresent();
            @L("J.cc.dstr($0, 'getDiskLabel')") public String getDiskLabel();
            @L("J.cc.dc($0, 'setDiskLabel')") public void setDiskLabel();
            @L("J.cc.dc($0, 'setDiskLabel', $1)") public void setDiskLabel(String label);
            @L("J.cc.dbool($0, 'hasData')") public boolean hasData();
            @L("J.cc.dstr($0, 'getMountPath')") public String getMountPath();
            @L("J.cc.dbool($0, 'hasAudio')") public boolean hasAudio();
            @L("J.cc.dstr($0, 'getAudioTitle')") public String getAudioTitle();
            @L("J.cc.dc($0, 'playAudio')") public void playAudio();
            @L("J.cc.dc($0, 'stopAudio')") public void stopAudio();
            @L("J.cc.dc($0, 'ejectDisk')") public void ejectDisk();
            @L("J.cc.dnum($0, 'getDiskID')") public Integer getDiskID();
        }

        public final class Modem extends Device {
            @L("J.cc.dfind(J.Modem, 'modem')") public static Modem find();
            @L("J.cc.dfindAll(J.Modem, '[Lcc.Modem;', 'modem')") public static Modem[] findAll();
            @L("J.cc.dwrap(J.Modem, $1, 'modem')") public static Modem wrap(String name);
            @L("J.cc.dc($0, 'open', $1)") public void open(int channel);
            @L("J.cc.dbool($0, 'isOpen', $1)") public boolean isOpen(int channel);
            @L("J.cc.dc($0, 'close', $1)") public void close(int channel);
            @L("J.cc.dc($0, 'closeAll')") public void closeAll();
            @L("J.cc.dc($0, 'transmit', $1, $2, J.cc.toLua($3))") public void transmit(int channel, int replyChannel, Object message);
            @L("J.cc.dbool($0, 'isWireless')") public boolean isWireless();
            @L("J.cc.stringArray(J.cc.dc($0, 'getNamesRemote'))") public String[] getNamesRemote();
            @L("J.cc.dbool($0, 'isPresentRemote', $1)") public boolean isPresentRemote(String name);
            @L("J.cc.dstr($0, 'getTypeRemote', $1)") public String getTypeRemote(String name);
            @L("J.cc.dbool($0, 'hasTypeRemote', $1, $2)") public boolean hasTypeRemote(String name, String type);
            @L("J.cc.stringArrayOrNull(J.cc.dc($0, 'getMethodsRemote', $1))") public String[] getMethodsRemote(String name);
            @L("J.cc.dremote($0, $1, $2, $3)") public Object[] callRemote(String name, String method, Object... args);
            @L("J.cc.dstr($0, 'getNameLocal')") public String getNameLocal();
        }

        public final class RedstoneRelay extends Device {
            @L("J.cc.dfind(J.RedstoneRelay, 'redstone_relay')") public static RedstoneRelay find();
            @L("J.cc.dfindAll(J.RedstoneRelay, '[Lcc.RedstoneRelay;', 'redstone_relay')") public static RedstoneRelay[] findAll();
            @L("J.cc.dwrap(J.RedstoneRelay, $1, 'redstone_relay')") public static RedstoneRelay wrap(String name);
            @L("J.cc.dc($0, 'setOutput', $1, $2)") public void setOutput(String side, boolean on);
            @L("J.cc.dbool($0, 'getOutput', $1)") public boolean getOutput(String side);
            @L("J.cc.dbool($0, 'getInput', $1)") public boolean getInput(String side);
            @L("J.cc.dc($0, 'setAnalogOutput', $1, $2)") public void setAnalogOutput(String side, int level);
            @L("J.cc.dc($0, 'getAnalogOutput', $1)") public int getAnalogOutput(String side);
            @L("J.cc.dc($0, 'getAnalogInput', $1)") public int getAnalogInput(String side);
            @L("J.cc.dc($0, 'setBundledOutput', $1, $2)") public void setBundledOutput(String side, int mask);
            @L("J.cc.dc($0, 'getBundledOutput', $1)") public int getBundledOutput(String side);
            @L("J.cc.dc($0, 'getBundledInput', $1)") public int getBundledInput(String side);
            @L("J.cc.dbool($0, 'testBundledInput', $1, $2)") public boolean testBundledInput(String side, int mask);
        }

        public final class Computer extends Device {
            @L("J.cc.dfind(J.Computer, 'computer', 'turtle')") public static Computer find();
            @L("J.cc.dfindAll(J.Computer, '[Lcc.Computer;', 'computer', 'turtle')") public static Computer[] findAll();
            @L("J.cc.dwrap(J.Computer, $1, 'computer', 'turtle')") public static Computer wrap(String name);
            @L("J.cc.dc($0, 'turnOn')") public void turnOn();
            @L("J.cc.dc($0, 'shutdown')") public void shutdown();
            @L("J.cc.dc($0, 'reboot')") public void reboot();
            @L("J.cc.dc($0, 'getID')") public int getID();
            @L("J.cc.dbool($0, 'isOn')") public boolean isOn();
            @L("J.cc.dstr($0, 'getLabel')") public String getLabel();
        }

        public final class CommandBlock extends Device {
            @L("J.cc.dfind(J.CommandBlock, 'command')") public static CommandBlock find();
            @L("J.cc.dfindAll(J.CommandBlock, '[Lcc.CommandBlock;', 'command')") public static CommandBlock[] findAll();
            @L("J.cc.dwrap(J.CommandBlock, $1, 'command')") public static CommandBlock wrap(String name);
            @L("J.cc.dstr($0, 'getCommand')") public String getCommand();
            @L("J.cc.dc($0, 'setCommand', $1)") public void setCommand(String command);
            @L("J.cc.dokPair($0, 'runCommand')") public Object[] runCommand();
        }

        public final class QuantumRelay extends Device {
            @L("J.cc.dfind(J.QuantumRelay, 'quantum_relay')") public static QuantumRelay find();
            @L("J.cc.dfindAll(J.QuantumRelay, '[Lcc.QuantumRelay;', 'quantum_relay')") public static QuantumRelay[] findAll();
            @L("J.cc.dwrap(J.QuantumRelay, $1, 'quantum_relay')") public static QuantumRelay wrap(String name);
            @L("J.cc.dbool($0, 'isEnabled')") public boolean isEnabled();
            @L("J.cc.dc($0, 'setEnabled', $1)") public void setEnabled(boolean on);
            @L("J.cc.toJava(J.cc.dc($0, 'getStats'))") public Map<String, Object> getStats();
        }

        public final class Workbench extends Device {
            @L("J.cc.dfind(J.Workbench, 'workbench')") public static Workbench find();
            @L("J.cc.dfindAll(J.Workbench, '[Lcc.Workbench;', 'workbench')") public static Workbench[] findAll();
            @L("J.cc.dwrap(J.Workbench, $1, 'workbench')") public static Workbench wrap(String name);
            @L("J.cc.dokPair($0, 'craft')") public Object[] craft();
            @L("J.cc.dokPair($0, 'craft', $1)") public Object[] craft(int count);
        }

        public final class Item {
            public String name;
            public int count;
            public int slot;
            public Map<String, Object> details;
            @L("J.cc.fld($0, 'name')") public String getName();
            @L("J.cc.fld($0, 'count')") public int getCount();
            @L("J.cc.fld($0, 'slot')") public int getSlot();
            @L("J.cc.fld($0, 'details')") public Map<String, Object> getDetails();
        }

        public final class Fluid {
            public String name;
            public int amount;
            public Map<String, Object> details;
            @L("J.cc.fld($0, 'name')") public String getName();
            @L("J.cc.fld($0, 'amount')") public int getAmount();
            @L("J.cc.fld($0, 'details')") public Map<String, Object> getDetails();
        }

        public final class Inventory extends Device {
            @L("J.cc.dfind(J.Inventory, 'inventory')") public static Inventory find();
            @L("J.cc.dfindAll(J.Inventory, '[Lcc.Inventory;', 'inventory')") public static Inventory[] findAll();
            @L("J.cc.dwrap(J.Inventory, $1, 'inventory')") public static Inventory wrap(String name);
            @L("J.cc.dc($0, 'size')") public int size();
            @L("J.cc.ditems($0)") public Map<Integer, Item> list();
            @L("J.cc.ditem($0, $1)") public Item getItemDetail(int slot);
            @L("J.cc.dc($0, 'getItemLimit', $1)") public int getItemLimit(int slot);
            @L("J.cc.dc($0, 'pushItems', $1, $2)") public int pushItems(String toName, int fromSlot);
            @L("J.cc.dc($0, 'pushItems', $1, $2, $3)") public int pushItems(String toName, int fromSlot, int limit);
            @L("J.cc.dc($0, 'pushItems', $1, $2, $3, $4)") public int pushItems(String toName, int fromSlot, int limit, int toSlot);
            @L("J.cc.dc($0, 'pullItems', $1, $2)") public int pullItems(String fromName, int fromSlot);
            @L("J.cc.dc($0, 'pullItems', $1, $2, $3)") public int pullItems(String fromName, int fromSlot, int limit);
            @L("J.cc.dc($0, 'pullItems', $1, $2, $3, $4)") public int pullItems(String fromName, int fromSlot, int limit, int toSlot);
        }

        public final class FluidStorage extends Device {
            @L("J.cc.dfind(J.FluidStorage, 'fluid_storage')") public static FluidStorage find();
            @L("J.cc.dfindAll(J.FluidStorage, '[Lcc.FluidStorage;', 'fluid_storage')") public static FluidStorage[] findAll();
            @L("J.cc.dwrap(J.FluidStorage, $1, 'fluid_storage')") public static FluidStorage wrap(String name);
            @L("J.cc.dtanks($0)") public List<Fluid> tanks();
            @L("J.cc.dc($0, 'pushFluid', $1)") public int pushFluid(String toName);
            @L("J.cc.dc($0, 'pushFluid', $1, $2)") public int pushFluid(String toName, int limit);
            @L("J.cc.dc($0, 'pushFluid', $1, $2, $3)") public int pushFluid(String toName, int limit, String fluidName);
            @L("J.cc.dc($0, 'pullFluid', $1)") public int pullFluid(String fromName);
            @L("J.cc.dc($0, 'pullFluid', $1, $2)") public int pullFluid(String fromName, int limit);
            @L("J.cc.dc($0, 'pullFluid', $1, $2, $3)") public int pullFluid(String fromName, int limit, String fluidName);
        }

        public final class EnergyStorage extends Device {
            @L("J.cc.dfind(J.EnergyStorage, 'energy_storage')") public static EnergyStorage find();
            @L("J.cc.dfindAll(J.EnergyStorage, '[Lcc.EnergyStorage;', 'energy_storage')") public static EnergyStorage[] findAll();
            @L("J.cc.dwrap(J.EnergyStorage, $1, 'energy_storage')") public static EnergyStorage wrap(String name);
            @L("J.cc.dc($0, 'getEnergy')") public int getEnergy();
            @L("J.cc.dc($0, 'getEnergyCapacity')") public int getEnergyCapacity();
        }
        """;

    private static final String UNLEASHED = """
        public final class SolarPanel extends Device {
            @L("J.cc.dfind(J.SolarPanel, 'solar_panel')") public static SolarPanel find();
            @L("J.cc.dfindAll(J.SolarPanel, '[Lcc.SolarPanel;', 'solar_panel')") public static SolarPanel[] findAll();
            @L("J.cc.dwrap(J.SolarPanel, $1, 'solar_panel')") public static SolarPanel wrap(String name);
            @L("J.cc.dint($0, 'getOutput')") public int getOutput();
            @L("J.cc.dint($0, 'getLight')") public int getLight();
            @L("J.cc.dbool($0, 'canSeeSky')") public boolean canSeeSky();
            @L("J.cc.dlong($0, 'getEnergy')") public long getEnergy();
            @L("J.cc.dlong($0, 'getEnergyCapacity')") public long getEnergyCapacity();
        }

        public final class Capacitor extends Device {
            @L("J.cc.dfind(J.Capacitor, 'capacitor')") public static Capacitor find();
            @L("J.cc.dfindAll(J.Capacitor, '[Lcc.Capacitor;', 'capacitor')") public static Capacitor[] findAll();
            @L("J.cc.dwrap(J.Capacitor, $1, 'capacitor')") public static Capacitor wrap(String name);
            @L("J.cc.dlong($0, 'getEnergy')") public long getEnergy();
            @L("J.cc.dlong($0, 'getEnergyCapacity')") public long getEnergyCapacity();
            @L("J.cc.dnumber($0, 'getFill')") public double getFill();
            @L("J.cc.dlong($0, 'getInputRate')") public long getInputRate();
            @L("J.cc.dlong($0, 'getOutputRate')") public long getOutputRate();
            @L("J.cc.dc($0, 'setOutput', $1, $2)") public void setOutput(String side, boolean on);
            @L("J.cc.dbool($0, 'getOutput', $1)") public boolean getOutput(String side);
            @L("J.cc.dboolMap($0, 'getOutputs')") public Map<String, Boolean> getOutputs();
        }

        public final class FusionReactor extends Device {
            @L("J.cc.dfind(J.FusionReactor, 'fusion_reactor')") public static FusionReactor find();
            @L("J.cc.dfindAll(J.FusionReactor, '[Lcc.FusionReactor;', 'fusion_reactor')") public static FusionReactor[] findAll();
            @L("J.cc.dwrap(J.FusionReactor, $1, 'fusion_reactor')") public static FusionReactor wrap(String name);
            @L("J.cc.dokPair($0, 'ignite')") public Object[] ignite();
            @L("J.cc.dc($0, 'scram')") public void scram();
            @L("J.cc.dbool($0, 'isIgnited')") public boolean isIgnited();
            @L("J.cc.dnumber($0, 'getTemperature')") public double getTemperature();
            @L("J.cc.dnumber($0, 'getDensity')") public double getDensity();
            @L("J.cc.dnumber($0, 'getFieldStrength')") public double getFieldStrength();
            @L("J.cc.dnumber($0, 'getFieldTarget')") public double getFieldTarget();
            @L("J.cc.dc($0, 'setFieldStrength', $1)") public void setFieldStrength(double value);
            @L("J.cc.dnumber($0, 'getRequiredField')") public double getRequiredField();
            @L("J.cc.dnumber($0, 'getStability')") public double getStability();
            @L("J.cc.dnumber($0, 'getHeating')") public double getHeating();
            @L("J.cc.dc($0, 'setHeating', $1)") public void setHeating(double value);
            @L("J.cc.dnumber($0, 'getInjectionRate')") public double getInjectionRate();
            @L("J.cc.dc($0, 'setInjectionRate', $1)") public void setInjectionRate(double value);
            @L("J.cc.dnumber($0, 'getReactionRate')") public double getReactionRate();
            @L("J.cc.dnumber($0, 'getPowerOutput')") public double getPowerOutput();
            @L("J.cc.dnumber($0, 'getNetOutput')") public double getNetOutput();
            @L("J.cc.dlong($0, 'getEnergy')") public long getEnergy();
            @L("J.cc.dlong($0, 'getEnergyCapacity')") public long getEnergyCapacity();
            @L("J.cc.dlong($0, 'getFuel')") public long getFuel();
            @L("J.cc.dint($0, 'getCoils')") public int getCoils();
        }

        public final class Amplitude {
            public double re;
            public double im;
            @L("J.cc.fld($0, 're')") public double getRe();
            @L("J.cc.fld($0, 'im')") public double getIm();
        }

        public final class CircuitResult {
            public List<Object> measurements;
            public int gates;
            @L("J.cc.fld($0, 'measurements')") public List<Object> getMeasurements();
            @L("J.cc.fld($0, 'gates')") public int getGates();
        }

        public final class QuantumProcessor extends Device {
            @L("J.cc.dfind(J.QuantumProcessor, 'quantum_processor')") public static QuantumProcessor find();
            @L("J.cc.dfindAll(J.QuantumProcessor, '[Lcc.QuantumProcessor;', 'quantum_processor')") public static QuantumProcessor[] findAll();
            @L("J.cc.dwrap(J.QuantumProcessor, $1, 'quantum_processor')") public static QuantumProcessor wrap(String name);
            @L("J.cc.dc($0, 'reset', $1)") public void reset(int qubits);
            @L("J.cc.dint($0, 'getQubits')") public int getQubits();
            @L("J.cc.dc($0, 'h', $1)") public void h(int qubit);
            @L("J.cc.dc($0, 'x', $1)") public void x(int qubit);
            @L("J.cc.dc($0, 'y', $1)") public void y(int qubit);
            @L("J.cc.dc($0, 'z', $1)") public void z(int qubit);
            @L("J.cc.dc($0, 's', $1)") public void s(int qubit);
            @L("J.cc.dc($0, 't', $1)") public void t(int qubit);
            @L("J.cc.dc($0, 'rx', $1, $2)") public void rx(int qubit, double angle);
            @L("J.cc.dc($0, 'ry', $1, $2)") public void ry(int qubit, double angle);
            @L("J.cc.dc($0, 'rz', $1, $2)") public void rz(int qubit, double angle);
            @L("J.cc.dc($0, 'cnot', $1, $2)") public void cnot(int control, int target);
            @L("J.cc.dc($0, 'cz', $1, $2)") public void cz(int a, int b);
            @L("J.cc.dc($0, 'swap', $1, $2)") public void swap(int a, int b);
            @L("J.cc.dc($0, 'toffoli', $1, $2, $3)") public void toffoli(int a, int b, int target);
            @L("J.cc.dint($0, 'measure', $1)") public int measure(int qubit);
            @L("J.cc.dstr($0, 'measureAll')") public String measureAll();
            @L("J.cc.dnumber($0, 'getProbability', $1)") public double getProbability(int qubit);
            @L("J.cc.dnumbers($0, 'getProbabilities')") public double[] getProbabilities();
            @L("J.cc.damplitudes($0)") public List<Amplitude> getAmplitudes();
            @L("J.cc.drun($0, $1)") public CircuitResult run(String circuit);
            @L("J.cc.dlong($0, 'random', $1)") public long random(int bits);
            @L("J.cc.dlong($0, 'getEnergy')") public long getEnergy();
            @L("J.cc.dlong($0, 'getEnergyCapacity')") public long getEnergyCapacity();
        }

        public final class Partner {
            public int x;
            public int y;
            public int z;
            public String dimension;
            @L("J.cc.fld($0, 'x')") public int getX();
            @L("J.cc.fld($0, 'y')") public int getY();
            @L("J.cc.fld($0, 'z')") public int getZ();
            @L("J.cc.fld($0, 'dimension')") public String getDimension();
        }

        public final class QuantumLink extends Device {
            @L("J.cc.dfind(J.QuantumLink, 'quantum_link')") public static QuantumLink find();
            @L("J.cc.dfindAll(J.QuantumLink, '[Lcc.QuantumLink;', 'quantum_link')") public static QuantumLink[] findAll();
            @L("J.cc.dwrap(J.QuantumLink, $1, 'quantum_link')") public static QuantumLink wrap(String name);
            @L("J.cc.dbool($0, 'isLinked')") public boolean isLinked();
            @L("J.cc.dpartner($0)") public Partner getPartner();
            @L("J.cc.dbool($0, 'send', J.cc.toLua($1))") public boolean send(Object message);
            @L("J.cc.dcountPair($0, 'transferItems')") public Object[] transferItems();
            @L("J.cc.dcountPair($0, 'transferItems', $1)") public Object[] transferItems(int limit);
            @L("J.cc.dlong($0, 'transferEnergy', J.cc.l2n($1))") public long transferEnergy(long amount);
            @L("J.cc.ditemList($0, 'getItems')") public List<Item> getItems();
            @L("J.cc.dlong($0, 'getEnergy')") public long getEnergy();
            @L("J.cc.dlong($0, 'getEnergyCapacity')") public long getEnergyCapacity();
        }

        public final class Particle {
            public String name;
            public double px;
            public double py;
            public double pz;
            public double energy;
            @L("J.cc.fld($0, 'name')") public String getName();
            @L("J.cc.fld($0, 'px')") public double getPx();
            @L("J.cc.fld($0, 'py')") public double getPy();
            @L("J.cc.fld($0, 'pz')") public double getPz();
            @L("J.cc.fld($0, 'energy')") public double getEnergy();
        }

        public final class Collision {
            public double energy;
            public String kind;
            public String product;
            public boolean consumed;
            public List<Particle> particles;
            public Map<String, Object> details;
            @L("J.cc.fld($0, 'energy')") public double getEnergy();
            @L("J.cc.fld($0, 'kind')") public String getKind();
            @L("J.cc.fld($0, 'product')") public String getProduct();
            @L("J.cc.fld($0, 'consumed')") public boolean isConsumed();
            @L("J.cc.fld($0, 'particles')") public List<Particle> getParticles();
            @L("J.cc.fld($0, 'details')") public Map<String, Object> getDetails();
        }

        public final class ParticleCollider extends Device {
            @L("J.cc.dfind(J.ParticleCollider, 'particle_collider')") public static ParticleCollider find();
            @L("J.cc.dfindAll(J.ParticleCollider, '[Lcc.ParticleCollider;', 'particle_collider')") public static ParticleCollider[] findAll();
            @L("J.cc.dwrap(J.ParticleCollider, $1, 'particle_collider')") public static ParticleCollider wrap(String name);
            @L("J.cc.dokPair($0, 'isRingComplete')") public Object[] isRingComplete();
            @L("J.cc.dint($0, 'getRingLength')") public int getRingLength();
            @L("J.cc.dnumber($0, 'getMaxEnergy')") public double getMaxEnergy();
            @L("J.cc.dnumber($0, 'getBeamEnergy')") public double getBeamEnergy();
            @L("J.cc.dc($0, 'setBeamEnergy', $1)") public void setBeamEnergy(double tev);
            @L("J.cc.dlong($0, 'getCollisionCost')") public long getCollisionCost();
            @L("J.cc.dbool($0, 'isBusy')") public boolean isBusy();
            @L("J.cc.dokPair($0, 'collide')") public Object[] collide();
            @L("J.cc.collisionOf(J.cc.dc($0, 'getLastCollision'))") public Collision getLastCollision();
            @L("J.cc.dlong($0, 'getEnergy')") public long getEnergy();
            @L("J.cc.dlong($0, 'getEnergyCapacity')") public long getEnergyCapacity();
        }

        public final class FieldTargets {
            public boolean items;
            public boolean mobs;
            public boolean players;
            @L("J.cc.fld($0, 'items')") public boolean getItems();
            @L("J.cc.fld($0, 'mobs')") public boolean getMobs();
            @L("J.cc.fld($0, 'players')") public boolean getPlayers();
        }

        public final class FieldEntity {
            public String name;
            public String type;
            public double x;
            public double y;
            public double z;
            public double distance;
            @L("J.cc.fld($0, 'name')") public String getName();
            @L("J.cc.fld($0, 'type')") public String getType();
            @L("J.cc.fld($0, 'x')") public double getX();
            @L("J.cc.fld($0, 'y')") public double getY();
            @L("J.cc.fld($0, 'z')") public double getZ();
            @L("J.cc.fld($0, 'distance')") public double getDistance();
        }

        public final class FieldGenerator extends Device {
            @L("J.cc.dfind(J.FieldGenerator, 'field_generator')") public static FieldGenerator find();
            @L("J.cc.dfindAll(J.FieldGenerator, '[Lcc.FieldGenerator;', 'field_generator')") public static FieldGenerator[] findAll();
            @L("J.cc.dwrap(J.FieldGenerator, $1, 'field_generator')") public static FieldGenerator wrap(String name);
            @L("J.cc.dc($0, 'setMode', $1)") public void setMode(String mode);
            @L("J.cc.dstr($0, 'getMode')") public String getMode();
            @L("J.cc.dc($0, 'setRadius', $1)") public void setRadius(int blocks);
            @L("J.cc.dint($0, 'getRadius')") public int getRadius();
            @L("J.cc.dc($0, 'setStrength', $1)") public void setStrength(double value);
            @L("J.cc.dnumber($0, 'getStrength')") public double getStrength();
            @L("J.cc.dc($0, 'setTargets', $1, $2, $3)") public void setTargets(boolean items, boolean mobs, boolean players);
            @L("J.cc.dtargets($0)") public FieldTargets getTargets();
            @L("J.cc.dbool($0, 'isActive')") public boolean isActive();
            @L("J.cc.dlong($0, 'getCost')") public long getCost();
            @L("J.cc.dentities($0)") public List<FieldEntity> getEntities();
            @L("J.cc.dlong($0, 'getEnergy')") public long getEnergy();
            @L("J.cc.dlong($0, 'getEnergyCapacity')") public long getEnergyCapacity();
        }

        public final class ArController extends Device {
            @L("J.cc.dfind(J.ArController, 'ar_controller')") public static ArController find();
            @L("J.cc.dfindAll(J.ArController, '[Lcc.ArController;', 'ar_controller')") public static ArController[] findAll();
            @L("J.cc.dwrap(J.ArController, $1, 'ar_controller')") public static ArController wrap(String name);
            @L("J.cc.dc($0, 'clear')") public void clear();
            @L("J.cc.dint($0, 'addText', $1, $2, J.tostr($3))") public int addText(double x, double y, Object text);
            @L("J.cc.dint($0, 'addText', $1, $2, J.tostr($3), $4)") public int addText(double x, double y, Object text, int colour);
            @L("J.cc.dint($0, 'addText', $1, $2, J.tostr($3), $4, $5)") public int addText(double x, double y, Object text, int colour, double scale);
            @L("J.cc.dint($0, 'addRect', $1, $2, $3, $4)") public int addRect(double x, double y, double width, double height);
            @L("J.cc.dint($0, 'addRect', $1, $2, $3, $4, $5)") public int addRect(double x, double y, double width, double height, int colour);
            @L("J.cc.dint($0, 'addRect', $1, $2, $3, $4, $5, $6)") public int addRect(double x, double y, double width, double height, int colour, double alpha);
            @L("J.cc.dint($0, 'addLine', $1, $2, $3, $4)") public int addLine(double x1, double y1, double x2, double y2);
            @L("J.cc.dint($0, 'addLine', $1, $2, $3, $4, $5)") public int addLine(double x1, double y1, double x2, double y2, int colour);
            @L("J.cc.dint($0, 'addBar', $1, $2, $3, $4, $5)") public int addBar(double x, double y, double width, double height, double value);
            @L("J.cc.dint($0, 'addBar', $1, $2, $3, $4, $5, $6)") public int addBar(double x, double y, double width, double height, double value, int colour);
            @L("J.cc.dint($0, 'addBar', $1, $2, $3, $4, $5, $6, $7)") public int addBar(double x, double y, double width, double height, double value, int colour, int background);
            @L("J.cc.dc($0, 'setText', $1, J.tostr($2))") public void setText(int id, Object text);
            @L("J.cc.dc($0, 'setValue', $1, $2)") public void setValue(int id, double value);
            @L("J.cc.dc($0, 'setColour', $1, $2)") public void setColour(int id, int colour);
            @L("J.cc.dc($0, 'setColour', $1, $2)") public void setColor(int id, int color);
            @L("J.cc.dc($0, 'move', $1, $2, $3)") public void move(int id, double x, double y);
            @L("J.cc.dbool($0, 'remove', $1)") public boolean remove(int id);
            @L("J.cc.dc($0, 'setVisible', $1)") public void setVisible(boolean on);
            @L("J.cc.dbool($0, 'isVisible')") public boolean isVisible();
            @L("J.cc.stringArray(J.cc.dc($0, 'getPlayers'))") public String[] getPlayers();
            @L("J.cc.dpair($0, 'getSize')") public int[] getSize();
            @L("J.cc.dint($0, 'getElementCount')") public int getElementCount();
        }
        """;

    private static final String POWER = """
        public final class Boiler extends Device {
            @L("J.cc.dfind(J.Boiler, 'boiler')") public static Boiler find();
            @L("J.cc.dfindAll(J.Boiler, '[Lcc.Boiler;', 'boiler')") public static Boiler[] findAll();
            @L("J.cc.dwrap(J.Boiler, $1, 'boiler')") public static Boiler wrap(String name);
            @L("J.cc.dnumber($0, 'getTemperature')") public double getTemperature();
            @L("J.cc.dint($0, 'getSteamRate')") public int getSteamRate();
            @L("J.cc.dnumber($0, 'getBurnRate')") public double getBurnRate();
            @L("J.cc.dc($0, 'setBurnRate', $1)") public void setBurnRate(double rate);
            @L("J.cc.dint($0, 'getWaterSources')") public int getWaterSources();
            @L("J.cc.dint($0, 'getLavaSources')") public int getLavaSources();
            @L("J.cc.ditemOf($0, 'getFuel')") public Item getFuel();
            @L("J.cc.dint($0, 'getBurnTime')") public int getBurnTime();
        }

        public final class SteamTurbine extends Device {
            @L("J.cc.dfind(J.SteamTurbine, 'steam_turbine')") public static SteamTurbine find();
            @L("J.cc.dfindAll(J.SteamTurbine, '[Lcc.SteamTurbine;', 'steam_turbine')") public static SteamTurbine[] findAll();
            @L("J.cc.dwrap(J.SteamTurbine, $1, 'steam_turbine')") public static SteamTurbine wrap(String name);
            @L("J.cc.dnumber($0, 'getRotorSpeed')") public double getRotorSpeed();
            @L("J.cc.dint($0, 'getSteamRate')") public int getSteamRate();
            @L("J.cc.dnumber($0, 'getValve')") public double getValve();
            @L("J.cc.dc($0, 'setValve', $1)") public void setValve(double value);
            @L("J.cc.dnumber($0, 'getLoad')") public double getLoad();
            @L("J.cc.dc($0, 'setLoad', $1)") public void setLoad(double value);
            @L("J.cc.dnumber($0, 'getEfficiency')") public double getEfficiency();
            @L("J.cc.dint($0, 'getOutput')") public int getOutput();
            @L("J.cc.dbool($0, 'isTripped')") public boolean isTripped();
            @L("J.cc.dbool($0, 'reset')") public boolean reset();
            @L("J.cc.dlong($0, 'getEnergy')") public long getEnergy();
            @L("J.cc.dlong($0, 'getEnergyCapacity')") public long getEnergyCapacity();
        }

        public final class WindTurbine extends Device {
            @L("J.cc.dfind(J.WindTurbine, 'wind_turbine')") public static WindTurbine find();
            @L("J.cc.dfindAll(J.WindTurbine, '[Lcc.WindTurbine;', 'wind_turbine')") public static WindTurbine[] findAll();
            @L("J.cc.dwrap(J.WindTurbine, $1, 'wind_turbine')") public static WindTurbine wrap(String name);
            @L("J.cc.dnumber($0, 'getWindSpeed')") public double getWindSpeed();
            @L("J.cc.dnumber($0, 'getRotorSpeed')") public double getRotorSpeed();
            @L("J.cc.dnumber($0, 'getPitch')") public double getPitch();
            @L("J.cc.dc($0, 'setPitch', $1)") public void setPitch(double degrees);
            @L("J.cc.dbool($0, 'getBrake')") public boolean getBrake();
            @L("J.cc.dc($0, 'setBrake', $1)") public void setBrake(boolean on);
            @L("J.cc.dint($0, 'getOutput')") public int getOutput();
            @L("J.cc.dnumber($0, 'getDamage')") public double getDamage();
            @L("J.cc.dbool($0, 'isBroken')") public boolean isBroken();
            @L("J.cc.dnumber($0, 'getObstruction')") public double getObstruction();
            @L("J.cc.dlong($0, 'getEnergy')") public long getEnergy();
            @L("J.cc.dlong($0, 'getEnergyCapacity')") public long getEnergyCapacity();
            @L("J.cc.dnumber($0, 'getBladeLength')") public double getBladeLength();
            @L("J.cc.dnumber($0, 'getRatedSpeed')") public double getRatedSpeed();
            @L("J.cc.dint($0, 'getRatedPower')") public int getRatedPower();
        }

        public final class HydroTurbine extends Device {
            @L("J.cc.dfind(J.HydroTurbine, 'hydro_turbine')") public static HydroTurbine find();
            @L("J.cc.dfindAll(J.HydroTurbine, '[Lcc.HydroTurbine;', 'hydro_turbine')") public static HydroTurbine[] findAll();
            @L("J.cc.dwrap(J.HydroTurbine, $1, 'hydro_turbine')") public static HydroTurbine wrap(String name);
            @L("J.cc.dint($0, 'getFlow')") public int getFlow();
            @L("J.cc.dnumber($0, 'getGate')") public double getGate();
            @L("J.cc.dc($0, 'setGate', $1)") public void setGate(double value);
            @L("J.cc.dint($0, 'getOutput')") public int getOutput();
            @L("J.cc.dlong($0, 'getEnergy')") public long getEnergy();
            @L("J.cc.dlong($0, 'getEnergyCapacity')") public long getEnergyCapacity();
        }

        public final class FuelRod {
            public int slot;
            public double burnup;
            @L("J.cc.fld($0, 'slot')") public int getSlot();
            @L("J.cc.fld($0, 'burnup')") public double getBurnup();
        }

        public final class FissionReactor extends Device {
            @L("J.cc.dfind(J.FissionReactor, 'fission_reactor')") public static FissionReactor find();
            @L("J.cc.dfindAll(J.FissionReactor, '[Lcc.FissionReactor;', 'fission_reactor')") public static FissionReactor[] findAll();
            @L("J.cc.dwrap(J.FissionReactor, $1, 'fission_reactor')") public static FissionReactor wrap(String name);
            @L("J.cc.dnumber($0, 'getControlRods')") public double getControlRods();
            @L("J.cc.dc($0, 'setControlRods', $1)") public void setControlRods(double value);
            @L("J.cc.dc($0, 'scram')") public void scram();
            @L("J.cc.dnumber($0, 'getPower')") public double getPower();
            @L("J.cc.dnumber($0, 'getReactivity')") public double getReactivity();
            @L("J.cc.dnumber($0, 'getTemperature')") public double getTemperature();
            @L("J.cc.dnumber($0, 'getMaxTemperature')") public double getMaxTemperature();
            @L("J.cc.dint($0, 'getSteamRate')") public int getSteamRate();
            @L("J.cc.dnumber($0, 'getXenon')") public double getXenon();
            @L("J.cc.dint($0, 'getFuelRods')") public int getFuelRods();
            @L("J.cc.dfuelRods($0)") public List<FuelRod> getFuel();
            @L("J.cc.dint($0, 'getCoolant')") public int getCoolant();
            @L("J.cc.dint($0, 'getModerators')") public int getModerators();
            @L("J.cc.dnumber($0, 'getShielding')") public double getShielding();
            @L("J.cc.dnumber($0, 'getRadiation')") public double getRadiation();
        }

        public final class Rtg extends Device {
            @L("J.cc.dfind(J.Rtg, 'rtg')") public static Rtg find();
            @L("J.cc.dfindAll(J.Rtg, '[Lcc.Rtg;', 'rtg')") public static Rtg[] findAll();
            @L("J.cc.dwrap(J.Rtg, $1, 'rtg')") public static Rtg wrap(String name);
            @L("J.cc.dint($0, 'getOutput')") public int getOutput();
            @L("J.cc.dint($0, 'getFuelRods')") public int getFuelRods();
            @L("J.cc.dnumber($0, 'getFuelLeft')") public double getFuelLeft();
            @L("J.cc.dlong($0, 'getEnergy')") public long getEnergy();
            @L("J.cc.dlong($0, 'getEnergyCapacity')") public long getEnergyCapacity();
        }

        public final class BatteryBank extends Device {
            @L("J.cc.dfind(J.BatteryBank, 'battery_bank')") public static BatteryBank find();
            @L("J.cc.dfindAll(J.BatteryBank, '[Lcc.BatteryBank;', 'battery_bank')") public static BatteryBank[] findAll();
            @L("J.cc.dwrap(J.BatteryBank, $1, 'battery_bank')") public static BatteryBank wrap(String name);
            @L("J.cc.dlong($0, 'getEnergy')") public long getEnergy();
            @L("J.cc.dlong($0, 'getEnergyCapacity')") public long getEnergyCapacity();
            @L("J.cc.dnumber($0, 'getFill')") public double getFill();
            @L("J.cc.dlong($0, 'getInputRate')") public long getInputRate();
            @L("J.cc.dlong($0, 'getOutputRate')") public long getOutputRate();
            @L("J.cc.dstr($0, 'getMode')") public String getMode();
            @L("J.cc.dc($0, 'setMode', $1)") public void setMode(String mode);
        }

        public final class GridDevice {
            public String name;
            public String type;
            @L("J.cc.fld($0, 'name')") public String getName();
            @L("J.cc.fld($0, 'type')") public String getType();
        }

        public final class GridInterface extends Device {
            @L("J.cc.dfind(J.GridInterface, 'grid_interface')") public static GridInterface find();
            @L("J.cc.dfindAll(J.GridInterface, '[Lcc.GridInterface;', 'grid_interface')") public static GridInterface[] findAll();
            @L("J.cc.dwrap(J.GridInterface, $1, 'grid_interface')") public static GridInterface wrap(String name);
            @L("J.cc.dgridDevices($0)") public List<GridDevice> getDevices();
            @L("J.cc.dlong($0, 'getSupply')") public long getSupply();
            @L("J.cc.dlong($0, 'getDemand')") public long getDemand();
            @L("J.cc.dlong($0, 'getTransfer')") public long getTransfer();
            @L("J.cc.dlong($0, 'getStored')") public long getStored();
            @L("J.cc.dlong($0, 'getStorageCapacity')") public long getStorageCapacity();
            @L("J.cc.dlong($0, 'getLimit')") public long getLimit();
            @L("J.cc.dbool($0, 'isPowered')") public boolean isPowered();
            @L("J.cc.dint($0, 'getCableCount')") public int getCableCount();
        }

        public final class Lamp extends Device {
            @L("J.cc.dfind(J.Lamp, 'lamp')") public static Lamp find();
            @L("J.cc.dfindAll(J.Lamp, '[Lcc.Lamp;', 'lamp')") public static Lamp[] findAll();
            @L("J.cc.dwrap(J.Lamp, $1, 'lamp')") public static Lamp wrap(String name);
            @L("J.cc.dc($0, 'setOn', $1)") public void setOn(boolean on);
            @L("J.cc.dbool($0, 'isOn')") public boolean isOn();
            @L("J.cc.dc($0, 'setBrightness', $1)") public void setBrightness(int level);
            @L("J.cc.dint($0, 'getBrightness')") public int getBrightness();
            @L("J.cc.dc($0, 'setColour', $1)") public void setColour(int rgb);
            @L("J.cc.dc($0, 'setColour', $1)") public void setColor(int rgb);
            @L("J.cc.dint($0, 'getColour')") public int getColour();
            @L("J.cc.dint($0, 'getColour')") public int getColor();
            @L("J.cc.dbool($0, 'isPowered')") public boolean isPowered();
            @L("J.cc.dbool($0, 'isLit')") public boolean isLit();
            @L("J.cc.dstr($0, 'getKind')") public String getKind();
            @L("J.cc.dlong($0, 'getPowerUse')") public long getPowerUse();
        }

        public final class Recipe {
            public List<Item> inputs;
            public Item output;
            public long energy;
            public int time;
            @L("J.cc.fld($0, 'inputs')") public List<Item> getInputs();
            @L("J.cc.fld($0, 'output')") public Item getOutput();
            @L("J.cc.fld($0, 'energy')") public long getEnergy();
            @L("J.cc.fld($0, 'time')") public int getTime();
        }

        public class Machine extends Device {
            private Machine();
            @L("J.cc.dfind(J.Machine, 'machine', 'electric_furnace', 'crusher', 'arc_furnace')") public static Machine find();
            @L("J.cc.dfindAll(J.Machine, '[Lcc.Machine;', 'machine', 'electric_furnace', 'crusher', 'arc_furnace')") public static Machine[] findAll();
            @L("J.cc.dwrap(J.Machine, $1, 'machine', 'electric_furnace', 'crusher', 'arc_furnace')") public static Machine wrap(String name);
            @L("J.cc.dokPair($0, 'start')") public Object[] start();
            @L("J.cc.dokPair($0, 'start', $1)") public Object[] start(int count);
            @L("J.cc.dc($0, 'stop')") public void stop();
            @L("J.cc.dbool($0, 'isRunning')") public boolean isRunning();
            @L("J.cc.dnum($0, 'getRemaining')") public Integer getRemaining();
            @L("J.cc.dnumber($0, 'getProgress')") public double getProgress();
            @L("J.cc.drecipe($0)") public Recipe getRecipe();
            @L("J.cc.ditemList($0, 'getItems')") public List<Item> getItems();
            @L("J.cc.dint($0, 'getMade')") public int getMade();
            @L("J.cc.dlong($0, 'getEnergyUse')") public long getEnergyUse();
            @L("J.cc.dlong($0, 'getEnergy')") public long getEnergy();
            @L("J.cc.dlong($0, 'getEnergyCapacity')") public long getEnergyCapacity();
        }

        public final class Centrifuge extends Machine {
            @L("J.cc.dfind(J.Centrifuge, 'centrifuge')") public static Centrifuge find();
            @L("J.cc.dfindAll(J.Centrifuge, '[Lcc.Centrifuge;', 'centrifuge')") public static Centrifuge[] findAll();
            @L("J.cc.dwrap(J.Centrifuge, $1, 'centrifuge')") public static Centrifuge wrap(String name);
            @L("J.cc.dc($0, 'setSpeed', $1)") public void setSpeed(double rpm);
            @L("J.cc.dnumber($0, 'getSpeed')") public double getSpeed();
            @L("J.cc.dnumber($0, 'getTargetSpeed')") public double getTargetSpeed();
            @L("J.cc.dnumber($0, 'getVibration')") public double getVibration();
            @L("J.cc.dbool($0, 'isCrashed')") public boolean isCrashed();
            @L("J.cc.dokPair($0, 'repair')") public Object[] repair();
        }
        """;

    private static final String EVENTS = """
        public final class Event {
            public String name;
            public Object[] values;
            public String ch;
            public int key;
            public boolean held;
            public String text;
            public int button;
            public int x;
            public int y;
            public int direction;
            public String side;
            public int id;
            public int sender;
            public Object message;
            public String protocol;
            public int channel;
            public int replyChannel;
            public Double distance;
            public boolean success;
            public String reason;
            public long fuel;
            public Collision result;
            public String player;
            public boolean wearing;
            public double damage;
            public int made;
            @L("J.cc.pull(false, nil)") public static Event pull();
            @L("J.cc.pull(false, $1)") public static Event pull(String filter);
            @L("J.cc.pull(true, nil)") public static Event pullRaw();
            @L("J.cc.pull(true, $1)") public static Event pullRaw(String filter);
            @L("J.cc.fld($0, 'name')") public String getName();
            @L("J.cc.fld($0, 'values')") public Object[] getValues();
            @L("J.cc.fld($0, 'ch')") public String getCh();
            @L("J.cc.fld($0, 'key')") public int getKey();
            @L("J.cc.fld($0, 'held')") public boolean isHeld();
            @L("J.cc.fld($0, 'text')") public String getText();
            @L("J.cc.fld($0, 'button')") public int getButton();
            @L("J.cc.fld($0, 'x')") public int getX();
            @L("J.cc.fld($0, 'y')") public int getY();
            @L("J.cc.fld($0, 'direction')") public int getDirection();
            @L("J.cc.fld($0, 'side')") public String getSide();
            @L("J.cc.fld($0, 'id')") public int getId();
            @L("J.cc.fld($0, 'sender')") public int getSender();
            @L("J.cc.fld($0, 'message')") public Object getMessage();
            @L("J.cc.fld($0, 'protocol')") public String getProtocol();
            @L("J.cc.fld($0, 'channel')") public int getChannel();
            @L("J.cc.fld($0, 'replyChannel')") public int getReplyChannel();
            @L("J.cc.fld($0, 'distance')") public Double getDistance();
            @L("J.cc.fld($0, 'success')") public boolean isSuccess();
            @L("J.cc.fld($0, 'reason')") public String getReason();
            @L("J.cc.fld($0, 'fuel')") public long getFuel();
            @L("J.cc.fld($0, 'result')") public Collision getResult();
            @L("J.cc.fld($0, 'player')") public String getPlayer();
            @L("J.cc.fld($0, 'wearing')") public boolean isWearing();
            @L("J.cc.fld($0, 'damage')") public double getDamage();
            @L("J.cc.fld($0, 'made')") public int getMade();
            @L("(J.cc.fld($0, 'name') == $1)") public boolean is(String name);
        }
        """;

    static final String SOURCE = String.join("", APIS, DEVICES, UNLEASHED, POWER, EVENTS);
}
