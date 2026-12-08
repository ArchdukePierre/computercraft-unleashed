// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

final class CsStubsMisc {
    private CsStubsMisc() {
    }

    static final String SOURCE = """
        namespace System.Text {
            [R("CS.StringBuilder")]
            public sealed class StringBuilder {
                [N("init")] public StringBuilder();
                [N("init")] public StringBuilder(int capacity);
                [N("initStr")] public StringBuilder(string value);
                public int Length { [L("$0.len")] get; [N("set_Length")] set; }
                public int Capacity { [L("$0.len")] get; [L("nil")] set; }
                [L("CS.StringBuilder.charAt($0, $1)")] public char this[int index] { get; [L("CS.StringBuilder.setChar($0, $1, $2)")] set; }
                [L("$0:append($1 or '')")] public StringBuilder Append(string value);
                [L("$0:append(CS.chr($1))")] public StringBuilder Append(char value);
                [L("$0:append(CS.itostr($1))")] public StringBuilder Append(int value);
                [L("$0:append(CS.ltostr($1))")] public StringBuilder Append(long value);
                [L("$0:append(CS.dtostr($1))")] public StringBuilder Append(double value);
                [L("$0:append(CS.ftostr($1))")] public StringBuilder Append(float value);
                [L("$0:append(CS.Decimal.tostr($1))")] public StringBuilder Append(decimal value);
                [L("$0:append(($1) and 'True' or 'False')")] public StringBuilder Append(bool value);
                [L("$0:append(CS.String.fromChars($1))")] public StringBuilder Append(char[] value);
                [L("$0:append(CS.str($1))")] public StringBuilder Append(object value);
                [L("$0:append(CS.String.rep($1, $2))")] public StringBuilder Append(char value, int repeatCount);
                [L("$0:append(CS.String.Substring2($1, $2, $3))")] public StringBuilder Append(string value, int start, int count);
                [L("$0:append('\\\\n')")] public StringBuilder AppendLine();
                [L("$0:append(($1 or '') .. '\\\\n')")] public StringBuilder AppendLine(string value);
                [L("$0:append(CS.format($1, $2))")] public StringBuilder AppendFormat(string format, params object[] args);
                [L("$0:append(CS.String.joinEnum($1, $2, $K1))")] public StringBuilder AppendJoin<T>(string separator, System.Collections.Generic.IEnumerable<T> values);
                [L("$0:insert($1, $2 or '')")] public StringBuilder Insert(int index, string value);
                [L("$0:insert($1, CS.chr($2))")] public StringBuilder Insert(int index, char value);
                [L("$0:insert($1, CS.str($2))")] public StringBuilder Insert(int index, object value);
                public StringBuilder Remove(int start, int length);
                [N("ReplaceStr")] public StringBuilder Replace(string a, string b);
                [N("ReplaceChar")] public StringBuilder Replace(char a, char b);
                public StringBuilder Clear();
                public override string ToString();
                [N("ToString2")] public string ToString(int start, int length);
                [L("($0:ToString() == ($1 and $1:ToString()))")] public bool Equals(StringBuilder other);
            }
            [R("CS.Encoding")]
            public abstract class Encoding {
                public static Encoding UTF8 { [L("CS.Encoding.UTF8")] get; }
                public static Encoding ASCII { [L("CS.Encoding.UTF8")] get; }
                public byte[] GetBytes(string s);
                public string GetString(byte[] bytes);
            }
        }

        namespace System.Text.RegularExpressions {
            [Flags] public enum RegexOptions { None = 0, IgnoreCase = 1, Multiline = 2, ExplicitCapture = 4, Compiled = 8, Singleline = 16, IgnorePatternWhitespace = 32, RightToLeft = 64, ECMAScript = 256, CultureInvariant = 512 }
            [R("CS.Regex")]
            public class Regex {
                [N("init")] public Regex(string pattern);
                [N("initOpts")] public Regex(string pattern, RegexOptions options);
                public bool IsMatch(string input);
                public Match Match(string input);
                [N("MatchFrom")] public Match Match(string input, int start);
                public MatchCollection Matches(string input);
                public string Replace(string input, string replacement);
                [N("ReplaceFn")] public string Replace(string input, MatchEvaluator evaluator);
                [N("ReplaceCount")] public string Replace(string input, string replacement, int count);
                public string[] Split(string input);
                public override string ToString();
                [L("CS.Regex.sIsMatch($1, $2, 0)")] public static bool IsMatch(string input, string pattern);
                [L("CS.Regex.sIsMatch($1, $2, $3)")] public static bool IsMatch(string input, string pattern, RegexOptions options);
                [L("CS.Regex.sMatch($1, $2, 0)")] public static Match Match(string input, string pattern);
                [L("CS.Regex.sMatch($1, $2, $3)")] public static Match Match(string input, string pattern, RegexOptions options);
                [L("CS.Regex.sMatches($1, $2, 0)")] public static MatchCollection Matches(string input, string pattern);
                [L("CS.Regex.sMatches($1, $2, $3)")] public static MatchCollection Matches(string input, string pattern, RegexOptions options);
                [L("CS.Regex.sReplace($1, $2, $3, 0)")] public static string Replace(string input, string pattern, string replacement);
                [L("CS.Regex.sReplace($1, $2, $3, $4)")] public static string Replace(string input, string pattern, string replacement, RegexOptions options);
                [L("CS.Regex.sReplaceFn($1, $2, $3)")] public static string Replace(string input, string pattern, MatchEvaluator evaluator);
                [L("CS.Regex.sSplit($1, $2)")] public static string[] Split(string input, string pattern);
                [L("CS.Regex.Escape($1)")] public static string Escape(string s);
            }
            public delegate string MatchEvaluator(Match match);
            [R("CS.RegexGroup")]
            public class Group {
                [L("$0.Value")] public string Value { get; }
                [L("$0.Index")] public int Index { get; }
                [L("$0.Length")] public int Length { get; }
                [L("$0.Success")] public bool Success { get; }
                [L("$0.Name")] public string Name { get; }
                [L("$0.Value")] public override string ToString();
            }
            [R("CS.RegexMatch")]
            public class Match : Group {
                public GroupCollection Groups { [L("$0.Groups")] get; }
                public Match NextMatch();
                [L("CS.RegexMatch.Empty")] public static Match Empty { get; }
            }
            [R("CS.RegexGroups")]
            public class GroupCollection : System.Collections.Generic.IEnumerable<Group> {
                [L("$0:at($1)")] public Group this[int index] { get; }
                [L("$0:named($1)")] public Group this[string name] { get; }
                [L("$0.n")] public int Count { get; }
                public System.Collections.Generic.IEnumerator<Group> GetEnumerator();
            }
            [R("CS.RegexMatches")]
            public class MatchCollection : System.Collections.Generic.IReadOnlyList<Match> {
                [L("$0:at($1)")] public Match this[int index] { get; }
                [L("$0.n")] public int Count { get; }
                public System.Collections.Generic.IEnumerator<Match> GetEnumerator();
            }
        }

        namespace System.Threading {
            [R("CS.Thread")]
            public class Thread {
                [N("init")] public Thread(System.Action start);
                [L("CS.Thread.Sleep($1)")] public static void Sleep(int milliseconds);
                [L("CS.Thread.SleepSpan($1)")] public static void Sleep(System.TimeSpan time);
                public static Thread CurrentThread { [L("CS.Thread.current()")] get; }
                public int ManagedThreadId { [L("($0.id or 1)")] get; }
                public string Name { [L("$0.name")] get; [L("CS.Thread.setName($0, $1)")] set; }
                public bool IsBackground { [L("($0.background or false)")] get; [L("CS.Thread.setBackground($0, $1)")] set; }
                public bool IsAlive { [N("get_IsAlive")] get; }
                public void Start();
                public void Join();
                [L("CS.Thread.Yield()")] public static bool Yield();
            }
            [R("CS.Interlocked")]
            public static class Interlocked {
                [L("CS.Interlocked.Increment($1)")] public static int Increment(ref int location);
                [L("CS.Interlocked.Decrement($1)")] public static int Decrement(ref int location);
                [L("CS.Interlocked.Add($1, $2)")] public static int Add(ref int location, int value);
                [L("CS.Interlocked.Exchange($1, $2)")] public static int Exchange(ref int location, int value);
            }
            public class CancellationTokenSource {
                [N("init")] public CancellationTokenSource();
                public CancellationToken Token { [N("get_Token")] get; }
                public void Cancel();
                public bool IsCancellationRequested { [N("get_IsCancellationRequested")] get; }
            }
            public struct CancellationToken {
                public bool IsCancellationRequested { [N("get_IsCancellationRequested")] get; }
                public void ThrowIfCancellationRequested();
                [L("CS.CancellationToken.None")] public static CancellationToken None { get; }
            }
            [R("CS.Lock")]
            public sealed class Lock {
                [N("init")] public Lock();
            }
        }

        namespace System.Threading.Tasks {
            [R("CS.Task")]
            public class Task {
                [L("CS.Task.Delay($1)")] public static Task Delay(int milliseconds);
                [L("CS.Task.DelaySpan($1)")] public static Task Delay(System.TimeSpan delay);
                [L("CS.Task.Run($1)")] public static Task Run(System.Action action);
                [L("CS.Task.Run($1)")] public static Task<T> Run<T>(System.Func<T> function);
                [L("CS.Task.RunAsync($1)")] public static Task Run(System.Func<Task> function);
                [L("CS.Task.RunAsync($1)")] public static Task<T> Run<T>(System.Func<Task<T>> function);
                [L("CS.Task.WhenAll($1)")] public static Task WhenAll(params Task[] tasks);
                [L("CS.Task.WhenAll($1)")] public static Task<T[]> WhenAll<T>(params Task<T>[] tasks);
                [L("CS.Task.WhenAllEnum($1)")] public static Task<T[]> WhenAll<T>(System.Collections.Generic.IEnumerable<Task<T>> tasks);
                [L("CS.Task.WhenAllEnum($1)")] public static Task WhenAll(System.Collections.Generic.IEnumerable<Task> tasks);
                [L("CS.Task.WhenAny($1)")] public static Task<Task> WhenAny(params Task[] tasks);
                [L("CS.Task.FromResult($1)")] public static Task<T> FromResult<T>(T result);
                [L("CS.Task.Completed")] public static Task CompletedTask { get; }
                public void Wait();
                public bool IsCompleted { [L("true")] get; }
                public TaskAwaiter GetAwaiter();
                [L("CS.Task.Yield()")] public static YieldAwaitable Yield();
            }
            public class Task<T> : Task {
                public T Result { [L("CS.Task.result($0)")] get; }
            }
            public struct TaskAwaiter {
                public void GetResult();
            }
            public struct YieldAwaitable { }
            public struct ValueTask {
                public bool IsCompleted { [L("true")] get; }
            }
            public struct ValueTask<T> {
                public T Result { [L("CS.Task.result($0)")] get; }
            }
            [R("CS.Parallel")]
            public static class Parallel {
                [L("CS.ParallelFor($1, $2, $3)")] public static void For(int from, int to, System.Action<int> body);
                [L("CS.ParallelForEach($1, $2)")] public static void ForEach<T>(System.Collections.Generic.IEnumerable<T> source, System.Action<T> body);
            }
        }

        namespace System.Diagnostics {
            [R("CS.Stopwatch")]
            public class Stopwatch {
                [N("init")] public Stopwatch();
                [L("CS.Stopwatch.StartNew()")] public static Stopwatch StartNew();
                public void Start();
                public void Stop();
                public void Reset();
                public void Restart();
                public bool IsRunning { [L("$0.running")] get; }
                public long ElapsedMilliseconds { [N("get_ElapsedMilliseconds")] get; }
                public long ElapsedTicks { [N("get_ElapsedTicks")] get; }
                public System.TimeSpan Elapsed { [N("get_Elapsed")] get; }
                [L("CS.Stopwatch.GetTimestamp()")] public static long GetTimestamp();
                [L("10000000")] public static readonly long Frequency;
            }
            [R("CS.Debug")]
            public static class Debug {
                [L("nil")] public static void WriteLine(string message);
                [L("nil")] public static void WriteLine(object message);
                [L("nil")] public static void Write(string message);
                [L("CS.Debug.Assert($1, nil)")] public static void Assert(bool condition);
                [L("CS.Debug.Assert($1, $2)")] public static void Assert(bool condition, string message);
            }
            public sealed class ConditionalAttribute { }
        }

        namespace System.Numerics {
            [R("CS.BigInteger")]
            public struct BigInteger : System.IComparable<BigInteger>, System.IEquatable<BigInteger>, System.IFormattable {
                [N("initInt")] public BigInteger(int value);
                [N("initLong")] public BigInteger(long value);
                [N("initDouble")] public BigInteger(double value);
                [L("CS.BigInteger.Zero")] public static BigInteger Zero { get; }
                [L("CS.BigInteger.One")] public static BigInteger One { get; }
                [L("CS.BigInteger.MinusOne")] public static BigInteger MinusOne { get; }
                public bool IsZero { [N("get_IsZero")] get; }
                public bool IsOne { [N("get_IsOne")] get; }
                public bool IsEven { [N("get_IsEven")] get; }
                public int Sign { [N("get_Sign")] get; }
                [L("CS.BigInteger.Parse($1)")] public static BigInteger Parse(string s);
                [L("CS.BigInteger.TryParse($1, $2)")] public static bool TryParse(string s, out BigInteger result);
                [L("CS.BigInteger.Pow($1, $2)")] public static BigInteger Pow(BigInteger value, int exponent);
                [L("CS.BigInteger.Abs($1)")] public static BigInteger Abs(BigInteger value);
                [L("CS.BigInteger.Max($1, $2)")] public static BigInteger Max(BigInteger a, BigInteger b);
                [L("CS.BigInteger.Min($1, $2)")] public static BigInteger Min(BigInteger a, BigInteger b);
                [L("CS.BigInteger.GreatestCommonDivisor($1, $2)")] public static BigInteger GreatestCommonDivisor(BigInteger a, BigInteger b);
                [L("CS.BigInteger.ModPow($1, $2, $3)")] public static BigInteger ModPow(BigInteger value, BigInteger exponent, BigInteger modulus);
                [L("CS.BigInteger.Remainder($1, $2)")] public static BigInteger Remainder(BigInteger a, BigInteger b);
                [L("CS.BigInteger.DivRem($1, $2, $3)")] public static BigInteger DivRem(BigInteger a, BigInteger b, out BigInteger remainder);
                [L("CS.BigInteger.Log10($1)")] public static double Log10(BigInteger value);
                public override string ToString();
                [N("ToStringFormat")] public string ToString(string format);
                public int CompareTo(BigInteger other);
                public bool Equals(BigInteger other);
                public override bool Equals(object other);
                public override int GetHashCode();
                public static BigInteger operator +(BigInteger a, BigInteger b);
                public static BigInteger operator -(BigInteger a, BigInteger b);
                public static BigInteger operator *(BigInteger a, BigInteger b);
                public static BigInteger operator /(BigInteger a, BigInteger b);
                public static BigInteger operator %(BigInteger a, BigInteger b);
                public static BigInteger operator -(BigInteger a);
                public static BigInteger operator ++(BigInteger a);
                public static BigInteger operator --(BigInteger a);
                public static BigInteger operator <<(BigInteger a, int b);
                public static BigInteger operator >>(BigInteger a, int b);
                public static bool operator <(BigInteger a, BigInteger b);
                public static bool operator >(BigInteger a, BigInteger b);
                public static bool operator <=(BigInteger a, BigInteger b);
                public static bool operator >=(BigInteger a, BigInteger b);
                public static bool operator ==(BigInteger a, BigInteger b);
                public static bool operator !=(BigInteger a, BigInteger b);
                public static implicit operator BigInteger(int value);
                public static implicit operator BigInteger(long value);
                public static implicit operator BigInteger(ulong value);
                public static explicit operator BigInteger(double value);
                public static explicit operator int(BigInteger value);
                public static explicit operator long(BigInteger value);
                public static explicit operator double(BigInteger value);
            }
        }

        namespace System.IO {
            [R("CS.TextWriter")]
            public abstract class TextWriter : System.IDisposable {
                [L("$0:WriteLineS('')")] public virtual void WriteLine();
                [L("$0:WriteLineS($1)")] public virtual void WriteLine(string value);
                [L("$0:WriteLineS(CS.str($1))")] public virtual void WriteLine(object value);
                [L("$0:WriteLineS(CS.itostr($1))")] public virtual void WriteLine(int value);
                [L("$0:WriteLineS(CS.dtostr($1))")] public virtual void WriteLine(double value);
                [L("$0:WriteLineS(CS.format($1, $2))")] public virtual void WriteLine(string format, params object[] args);
                [L("$0:WriteS($1)")] public virtual void Write(string value);
                [L("$0:WriteS(CS.str($1))")] public virtual void Write(object value);
                [L("$0:WriteS(CS.chr($1))")] public virtual void Write(char value);
                [L("$0:WriteS(CS.format($1, $2))")] public virtual void Write(string format, params object[] args);
                [L("nil")] public virtual void Flush();
                [L("nil")] public void Dispose();
            }
            [R("CS.TextReader")]
            public abstract class TextReader : System.IDisposable {
                [L("CS.Console.ReadLine()")] public virtual string ReadLine();
                [L("CS.Console.ReadToEnd()")] public virtual string ReadToEnd();
                [L("nil")] public void Dispose();
            }
            public class StringWriter : TextWriter {
                [L("CS.StringWriter.new()")] public StringWriter();
                [L("$0:ToString()")] public override string ToString();
            }
            public class StringReader : TextReader {
                [L("CS.StringReader.new($1)")] public StringReader(string s);
                [L("$0:ReadLine()")] public override string ReadLine();
                [L("$0:ReadToEnd()")] public override string ReadToEnd();
            }
            public class IOException : System.SystemException {
                [N("init")] public IOException();
                [N("initMsg")] public IOException(string message);
            }
            public class FileNotFoundException : IOException {
                [N("init")] public FileNotFoundException();
                [N("initMsg")] public FileNotFoundException(string message);
            }
            public class DirectoryNotFoundException : IOException {
                [N("initMsg")] public DirectoryNotFoundException(string message);
            }
            public class EndOfStreamException : IOException {
                [N("init")] public EndOfStreamException();
            }
            [R("CS.File")]
            public static class File {
                [L("CS.File.Exists($1)")] public static bool Exists(string path);
                [L("CS.File.ReadAllText($1)")] public static string ReadAllText(string path);
                [L("CS.File.ReadAllLines($1)")] public static string[] ReadAllLines(string path);
                [L("CS.File.WriteAllText($1, $2)")] public static void WriteAllText(string path, string contents);
                [L("CS.File.WriteAllLines($1, $2)")] public static void WriteAllLines(string path, System.Collections.Generic.IEnumerable<string> lines);
                [L("CS.File.AppendAllText($1, $2)")] public static void AppendAllText(string path, string contents);
                [L("CS.File.Delete($1)")] public static void Delete(string path);
            }
            [R("CS.Directory")]
            public static class Directory {
                [L("CS.Directory.Exists($1)")] public static bool Exists(string path);
                [L("CS.Directory.CreateDirectory($1)")] public static void CreateDirectory(string path);
                [L("CS.Directory.GetFiles($1)")] public static string[] GetFiles(string path);
            }
            [R("CS.Path")]
            public static class Path {
                [L("CS.Path.Combine($1, $2)")] public static string Combine(string a, string b);
                [L("CS.Path.GetFileName($1)")] public static string GetFileName(string path);
                [L("CS.Path.GetExtension($1)")] public static string GetExtension(string path);
                [L("CS.Path.GetFileNameWithoutExtension($1)")] public static string GetFileNameWithoutExtension(string path);
                [L("CS.Path.GetDirectoryName($1)")] public static string GetDirectoryName(string path);
            }
        }

        namespace System.Net.Http {
            public class HttpClient { }
        }
        """;

    private static final String CC_APIS = """
        namespace CC {
            [R("CS.LuaObject")]
            public sealed class LuaObject {
                [L("CS.cc.call($0, $1, $2)")] public object[] Call(string method, params object[] args);
                [L("CS.cc.call1($0, $1, $2)")] public object CallOne(string method, params object[] args);
                [L("CS.cc.get($0, $1)")] public object Get(string key);
                [L("CS.cc.set($0, $1, $2)")] public void Set(string key, object value);
                [L("CS.cc.has($0, $1)")] public bool Has(string key);
                [L("CS.cc.keys($0)")] public string[] Keys();
                [L("CS.cc.get($0, $1)")] public object this[string key] { get; [L("CS.cc.set($0, $1, $2)")] set; }
                [L("CS.cc.objToString($0)")] public override string ToString();
            }
            public class LuaException : System.Exception {
                [N("initMsg")] public LuaException(string message);
            }
            public static class Lua {
                [L("CS.cc.callGlobal($1, $2)")] public static object[] Call(string function, params object[] args);
                [L("CS.cc.callGlobal1($1, $2)")] public static object CallOne(string function, params object[] args);
                [L("CS.cc.global($1)")] public static object Global(string name);
                [L("CS.cc.globalObject($1)")] public static LuaObject Object(string name);
                [L("CS.cc.toNet($1)")] public static object ToNet(object value);
            }
            public static class Term {
                [L("term.write(CS.str($1))")] public static void Write(object text);
                [L("print(CS.str($1))")] public static void Print(object text);
                [L("term.clear()")] public static void Clear();
                [L("term.clearLine()")] public static void ClearLine();
                [L("term.setCursorPos($1, $2)")] public static void SetCursorPos(int x, int y);
                [L("CS.cc.pair(term.getCursorPos())")] public static (int X, int Y) GetCursorPos();
                [L("CS.cc.pair(term.getSize())")] public static (int Width, int Height) GetSize();
                [L("term.setTextColour($1)")] public static void SetTextColor(int color);
                [L("term.setTextColour($1)")] public static void SetTextColour(int color);
                [L("term.setBackgroundColour($1)")] public static void SetBackgroundColor(int color);
                [L("term.setBackgroundColour($1)")] public static void SetBackgroundColour(int color);
                [L("term.getTextColour()")] public static int GetTextColor();
                [L("term.getBackgroundColour()")] public static int GetBackgroundColor();
                [L("term.isColour()")] public static bool IsColor();
                [L("term.isColour()")] public static bool IsColour();
                [L("term.setCursorBlink($1)")] public static void SetCursorBlink(bool blink);
                [L("term.scroll($1)")] public static void Scroll(int lines);
                [L("term.blit($1, $2, $3)")] public static void Blit(string text, string textColors, string backgroundColors);
                [L("CS.cc.wrapObject(term.current())")] public static LuaObject Current();
                [L("CS.cc.wrapObject(term.redirect(CS.cc.toLua($1)))")] public static LuaObject Redirect(LuaObject target);
                [L("CS.cc.wrapObject(term.native())")] public static LuaObject Native();
            }
            public static class Os {
                [L("os.getComputerID()")] public static int GetComputerID();
                [L("os.getComputerID()")] public static int ComputerID();
                [L("os.getComputerLabel()")] public static string GetComputerLabel();
                [L("os.getComputerLabel()")] public static string ComputerLabel();
                [L("os.setComputerLabel($1)")] public static void SetComputerLabel(string label);
                [L("CS.cc.pack(os.pullEvent())")] public static object[] PullEvent();
                [L("CS.cc.pack(os.pullEvent($1))")] public static object[] PullEvent(string filter);
                [L("CS.cc.pack(os.pullEventRaw())")] public static object[] PullEventRaw();
                [L("CS.cc.pack(os.pullEventRaw($1))")] public static object[] PullEventRaw(string filter);
                [L("CS.cc.queueEvent($1, $2)")] public static void QueueEvent(string name, params object[] args);
                [L("os.startTimer($1)")] public static int StartTimer(double seconds);
                [L("os.cancelTimer($1)")] public static void CancelTimer(int id);
                [L("os.setAlarm($1)")] public static int SetAlarm(double time);
                [L("os.cancelAlarm($1)")] public static void CancelAlarm(int id);
                [L("os.clock()")] public static double Clock();
                [L("os.time()")] public static double Time();
                [L("os.time($1)")] public static double Time(string locale);
                [L("os.day()")] public static int Day();
                [L("os.day($1)")] public static int Day(string locale);
                [L("CS.cc.epoch($1)")] public static long Epoch(string locale);
                [L("CS.cc.epoch('ingame')")] public static long Epoch();
                [L("CS.Thread.Sleep(($1) * 1000)")] public static void Sleep(double seconds);
                [L("os.version()")] public static string Version();
                [L("os.shutdown()")] public static void Shutdown();
                [L("os.reboot()")] public static void Reboot();
                [L("CS.cc.run($1, $2)")] public static bool Run(string path, params string[] args);
            }
            public static class Turtle {
                [L("turtle.forward()")] public static bool Forward();
                [L("turtle.back()")] public static bool Back();
                [L("turtle.up()")] public static bool Up();
                [L("turtle.down()")] public static bool Down();
                [L("turtle.turnLeft()")] public static bool TurnLeft();
                [L("turtle.turnRight()")] public static bool TurnRight();
                [L("turtle.dig()")] public static bool Dig();
                [L("turtle.digUp()")] public static bool DigUp();
                [L("turtle.digDown()")] public static bool DigDown();
                [L("turtle.place()")] public static bool Place();
                [L("turtle.placeUp()")] public static bool PlaceUp();
                [L("turtle.placeDown()")] public static bool PlaceDown();
                [L("turtle.detect()")] public static bool Detect();
                [L("turtle.detectUp()")] public static bool DetectUp();
                [L("turtle.detectDown()")] public static bool DetectDown();
                [L("turtle.attack()")] public static bool Attack();
                [L("turtle.attackUp()")] public static bool AttackUp();
                [L("turtle.attackDown()")] public static bool AttackDown();
                [L("turtle.suck()")] public static bool Suck();
                [L("turtle.suckUp()")] public static bool SuckUp();
                [L("turtle.suckDown()")] public static bool SuckDown();
                [L("turtle.drop()")] public static bool Drop();
                [L("turtle.drop($1)")] public static bool Drop(int count);
                [L("turtle.dropUp()")] public static bool DropUp();
                [L("turtle.dropDown()")] public static bool DropDown();
                [L("turtle.select($1)")] public static bool Select(int slot);
                [L("turtle.getSelectedSlot()")] public static int GetSelectedSlot();
                [L("turtle.getItemCount($1)")] public static int GetItemCount(int slot);
                [L("turtle.getItemCount()")] public static int GetItemCount();
                [L("turtle.getItemSpace($1)")] public static int GetItemSpace(int slot);
                [L("CS.cc.toNet(turtle.getItemDetail($1))")] public static object GetItemDetail(int slot);
                [L("CS.cc.toNet(turtle.getItemDetail())")] public static object GetItemDetail();
                [L("CS.cc.fuel(turtle.getFuelLevel())")] public static int GetFuelLevel();
                [L("CS.cc.fuel(turtle.getFuelLimit())")] public static int GetFuelLimit();
                [L("turtle.refuel()")] public static bool Refuel();
                [L("turtle.refuel($1)")] public static bool Refuel(int count);
                [L("turtle.compare()")] public static bool Compare();
                [L("turtle.compareTo($1)")] public static bool CompareTo(int slot);
                [L("turtle.transferTo($1)")] public static bool TransferTo(int slot);
                [L("turtle.transferTo($1, $2)")] public static bool TransferTo(int slot, int count);
                [L("CS.cc.pack(turtle.inspect())")] public static object[] Inspect();
                [L("CS.cc.pack(turtle.inspectUp())")] public static object[] InspectUp();
                [L("CS.cc.pack(turtle.inspectDown())")] public static object[] InspectDown();
                [L("turtle.craft()")] public static bool Craft();
                [L("turtle.equipLeft()")] public static bool EquipLeft();
                [L("turtle.equipRight()")] public static bool EquipRight();
            }
            public static class Fs {
                [L("fs.exists($1)")] public static bool Exists(string path);
                [L("fs.isDir($1)")] public static bool IsDir(string path);
                [L("fs.isReadOnly($1)")] public static bool IsReadOnly(string path);
                [L("CS.cc.stringArray(fs.list($1))")] public static string[] List(string path);
                [L("fs.makeDir($1)")] public static void MakeDir(string path);
                [L("fs.delete($1)")] public static void Delete(string path);
                [L("fs.move($1, $2)")] public static void Move(string from, string to);
                [L("fs.copy($1, $2)")] public static void Copy(string from, string to);
                [L("fs.getSize($1)")] public static long GetSize(string path);
                [L("fs.getFreeSpace($1)")] public static long GetFreeSpace(string path);
                [L("fs.getName($1)")] public static string GetName(string path);
                [L("fs.getDir($1)")] public static string GetDir(string path);
                [L("fs.combine($1, $2)")] public static string Combine(string a, string b);
                [L("CS.cc.readAll($1)")] public static string ReadAllText(string path);
                [L("CS.cc.writeAll($1, $2, 'w')")] public static void WriteAllText(string path, string text);
                [L("CS.cc.writeAll($1, $2, 'a')")] public static void AppendAllText(string path, string text);
                [L("CS.cc.wrapObject(fs.open($1, $2))")] public static LuaObject Open(string path, string mode);
                [L("CS.cc.stringArray(fs.find($1))")] public static string[] Find(string pattern);
            }
            public static class Peripheral {
                [L("CS.cc.wrapObject(peripheral.wrap($1))")] public static LuaObject Wrap(string side);
                [L("CS.cc.wrapObject(peripheral.find($1))")] public static LuaObject Find(string type);
                [L("CS.cc.wrapAll(peripheral.find($1))")] public static LuaObject[] FindAll(string type);
                [L("peripheral.isPresent($1)")] public static bool IsPresent(string side);
                [L("peripheral.getType($1)")] public static string GetType(string side);
                [L("CS.cc.stringArray(peripheral.getNames())")] public static string[] GetNames();
                [L("CS.cc.stringArray(peripheral.getMethods($1))")] public static string[] GetMethods(string side);
                [L("CS.cc.callPeripheral($1, $2, $3)")] public static object[] Call(string side, string method, params object[] args);
            }
            public static class Redstone {
                [L("redstone.getInput($1)")] public static bool GetInput(string side);
                [L("redstone.setOutput($1, $2)")] public static void SetOutput(string side, bool on);
                [L("redstone.getOutput($1)")] public static bool GetOutput(string side);
                [L("redstone.getAnalogInput($1)")] public static int GetAnalogInput(string side);
                [L("redstone.setAnalogOutput($1, $2)")] public static void SetAnalogOutput(string side, int level);
                [L("redstone.getAnalogOutput($1)")] public static int GetAnalogOutput(string side);
                [L("redstone.getBundledInput($1)")] public static int GetBundledInput(string side);
                [L("redstone.setBundledOutput($1, $2)")] public static void SetBundledOutput(string side, int colors);
                [L("redstone.testBundledInput($1, $2)")] public static bool TestBundledInput(string side, int color);
                [L("CS.cc.stringArray(redstone.getSides())")] public static string[] GetSides();
            }
            public static class Rednet {
                [L("rednet.open($1)")] public static void Open(string side);
                [L("rednet.close($1)")] public static void Close(string side);
                [L("rednet.close()")] public static void Close();
                [L("rednet.isOpen($1)")] public static bool IsOpen(string side);
                [L("rednet.send($1, CS.cc.toLua($2))")] public static bool Send(int id, object message);
                [L("rednet.send($1, CS.cc.toLua($2), $3)")] public static bool Send(int id, object message, string protocol);
                [L("rednet.broadcast(CS.cc.toLua($1))")] public static void Broadcast(object message);
                [L("rednet.broadcast(CS.cc.toLua($1), $2)")] public static void Broadcast(object message, string protocol);
                [L("CS.cc.pack(rednet.receive())")] public static object[] Receive();
                [L("CS.cc.pack(rednet.receive($1))")] public static object[] Receive(string protocol);
                [L("CS.cc.pack(rednet.receive($1, $2))")] public static object[] Receive(string protocol, double timeout);
                [L("CS.cc.pack(rednet.receive(nil, $1))")] public static object[] Receive(double timeout);
                [L("rednet.host($1, $2)")] public static void Host(string protocol, string hostname);
                [L("rednet.unhost($1)")] public static void Unhost(string protocol);
                [L("rednet.lookup($1, $2)")] public static object Lookup(string protocol, string hostname);
            }
            public static class Colors {
                [L("colors.white")] public const int White;
                [L("colors.orange")] public const int Orange;
                [L("colors.magenta")] public const int Magenta;
                [L("colors.lightBlue")] public const int LightBlue;
                [L("colors.yellow")] public const int Yellow;
                [L("colors.lime")] public const int Lime;
                [L("colors.pink")] public const int Pink;
                [L("colors.gray")] public const int Gray;
                [L("colors.lightGray")] public const int LightGray;
                [L("colors.cyan")] public const int Cyan;
                [L("colors.purple")] public const int Purple;
                [L("colors.blue")] public const int Blue;
                [L("colors.brown")] public const int Brown;
                [L("colors.green")] public const int Green;
                [L("colors.red")] public const int Red;
                [L("colors.black")] public const int Black;
                [L("CS.cc.colorsCombine($1)")] public static int Combine(params int[] colors);
                [L("CS.cc.colorsSubtract($1, $2)")] public static int Subtract(int colors, params int[] remove);
                [L("colors.test($1, $2)")] public static bool Test(int colors, int color);
                [L("colors.toBlit($1)")] public static string ToBlit(int color);
            }
            public static class Colours {
                [L("colours.white")] public const int White;
                [L("colours.orange")] public const int Orange;
                [L("colours.magenta")] public const int Magenta;
                [L("colours.lightBlue")] public const int LightBlue;
                [L("colours.yellow")] public const int Yellow;
                [L("colours.lime")] public const int Lime;
                [L("colours.pink")] public const int Pink;
                [L("colours.grey")] public const int Grey;
                [L("colours.lightGrey")] public const int LightGrey;
                [L("colours.cyan")] public const int Cyan;
                [L("colours.purple")] public const int Purple;
                [L("colours.blue")] public const int Blue;
                [L("colours.brown")] public const int Brown;
                [L("colours.green")] public const int Green;
                [L("colours.red")] public const int Red;
                [L("colours.black")] public const int Black;
            }
            public static class Keys {
                [L("keys.getName($1)")] public static string GetName(int code);
                [L("keys.enter")] public const int Enter;
                [L("keys.space")] public const int Space;
                [L("keys.backspace")] public const int Backspace;
                [L("keys.tab")] public const int Tab;
                [L("keys.up")] public const int Up;
                [L("keys.down")] public const int Down;
                [L("keys.left")] public const int Left;
                [L("keys.right")] public const int Right;
                [L("keys.q")] public const int Q;
                [L("keys.w")] public const int W;
                [L("keys.a")] public const int A;
                [L("keys.s")] public const int S;
                [L("keys.d")] public const int D;
                [L("keys.e")] public const int E;
                [L("keys.leftCtrl")] public const int LeftCtrl;
                [L("keys.leftShift")] public const int LeftShift;
            }
            public static class Textutils {
                [L("textutils.serialize(CS.cc.toLua($1))")] public static string Serialize(object value);
                [L("textutils.serialise(CS.cc.toLua($1))")] public static string Serialise(object value);
                [L("CS.cc.toNet(textutils.unserialize($1))")] public static object Unserialize(string text);
                [L("textutils.serializeJSON(CS.cc.toLua($1))")] public static string SerializeJSON(object value);
                [L("CS.cc.toNet(textutils.unserializeJSON($1))")] public static object UnserializeJSON(string text);
                [L("textutils.slowPrint($1)")] public static void SlowPrint(string text);
                [L("textutils.slowWrite($1)")] public static void SlowWrite(string text);
                [L("textutils.formatTime($1)")] public static string FormatTime(double time);
                [L("textutils.formatTime($1, $2)")] public static string FormatTime(double time, bool twentyFourHour);
                [L("textutils.urlEncode($1)")] public static string UrlEncode(string text);
                [L("textutils.pagedPrint($1)")] public static int PagedPrint(string text);
            }
            public static class Http {
                [L("CS.cc.httpGet($1)")] public static string Get(string url);
                [L("CS.cc.httpPost($1, $2)")] public static string Post(string url, string body);
                [L("http.checkURL($1)")] public static bool CheckURL(string url);
            }
            public static class Gps {
                [L("CS.cc.locate(nil)")] public static double[] Locate();
                [L("CS.cc.locate($1)")] public static double[] Locate(double timeout);
            }
            public static class Settings {
                [L("CS.cc.toNet(settings.get($1))")] public static object Get(string name);
                [L("CS.cc.toNet(settings.get($1, CS.cc.toLua($2)))")] public static object Get(string name, object defaultValue);
                [L("settings.set($1, CS.cc.toLua($2))")] public static void Set(string name, object value);
                [L("settings.unset($1)")] public static void Unset(string name);
                [L("settings.save()")] public static bool Save();
                [L("settings.load()")] public static bool Load();
                [L("CS.cc.stringArray(settings.getNames())")] public static string[] GetNames();
            }
            public static class Parallel {
                [L("CS.cc.parallel('waitForAny', $1)")] public static int WaitForAny(params System.Action[] functions);
                [L("CS.cc.parallel('waitForAll', $1)")] public static void WaitForAll(params System.Action[] functions);
            }
            public static class Disk {
                [L("disk.isPresent($1)")] public static bool IsPresent(string side);
                [L("disk.hasData($1)")] public static bool HasData(string side);
                [L("disk.getMountPath($1)")] public static string GetMountPath(string side);
                [L("disk.getLabel($1)")] public static string GetLabel(string side);
                [L("disk.setLabel($1, $2)")] public static void SetLabel(string side, string label);
                [L("disk.hasAudio($1)")] public static bool HasAudio(string side);
                [L("CS.cc.str((disk.getAudioTitle($1)))")] public static string GetAudioTitle(string side);
                [L("disk.playAudio($1)")] public static void PlayAudio(string side);
                [L("disk.stopAudio($1)")] public static void StopAudio(string side);
                [L("disk.eject($1)")] public static void Eject(string side);
                [L("disk.getID($1)")] public static int GetID(string side);
            }
            public static class Shell {
                [L("shell.run($1)")] public static bool Run(string command);
                [L("shell.dir()")] public static string Dir();
                [L("shell.setDir($1)")] public static void SetDir(string path);
                [L("shell.resolve($1)")] public static string Resolve(string path);
                [L("shell.getRunningProgram()")] public static string GetRunningProgram();
            }
            public static class Commands {
                [L("CS.cc.cmdExec($1)")] public static (bool Ok, string[] Output) Exec(string command);
                [L("CS.cc.api('commands', 'execAsync', $1)")] public static int ExecAsync(string command);
                [L("CS.cc.stringArray(CS.cc.api('commands', 'list'))")] public static string[] List();
                [L("CS.cc.apiTriple('commands', 'getBlockPosition')")] public static (int X, int Y, int Z) GetBlockPosition();
                [L("CS.cc.toNet(CS.cc.api('commands', 'getBlockInfo', $1, $2, $3))")] public static System.Collections.Generic.Dictionary<string, object> GetBlockInfo(int x, int y, int z);
                [L("CS.cc.listOf(CS.cc.api('commands', 'getBlockInfos', $1, $2, $3, $4, $5, $6))")] public static System.Collections.Generic.List<System.Collections.Generic.Dictionary<string, object>> GetBlockInfos(int x1, int y1, int z1, int x2, int y2, int z2);
            }
            public static class Pocket {
                [L("CS.cc.apiOk('pocket', 'equipBack')")] public static (bool Ok, string Error) EquipBack();
                [L("CS.cc.apiOk('pocket', 'unequipBack')")] public static (bool Ok, string Error) UnequipBack();
            }
            public static class Clipboard {
                [L("CS.cc.ok(CS.cc.api('clipboard', 'set', CS.str($1)))")] public static bool Set(object text);
            }
        """;

    private static final String CC_DEVICES = """
            public abstract class Device {
                public string Name { [L("CS.cc.dname($0)")] get; }
                [L("CS.cc.dname($0)")] public string GetName();
                [L("CS.cc.dcall($0, $1, $2)")] public object[] Call(string method, params object[] args);
                [L("CS.cc.dcall1($0, $1, $2)")] public object CallOne(string method, params object[] args);
            }
            public abstract class TerminalDevice : Device {
                [L("CS.cc.dc($0, 'write', CS.str($1))")] public void Write(object text);
                [L("CS.cc.dc($0, 'clear')")] public void Clear();
                [L("CS.cc.dc($0, 'clearLine')")] public void ClearLine();
                [L("CS.cc.dc($0, 'scroll', $1)")] public void Scroll(int lines);
                [L("CS.cc.dc($0, 'setCursorPos', $1, $2)")] public void SetCursorPos(int x, int y);
                [L("CS.cc.dpair($0, 'getCursorPos')")] public (int X, int Y) GetCursorPos();
                [L("CS.cc.dc($0, 'setCursorBlink', $1)")] public void SetCursorBlink(bool on);
                [L("CS.cc.dbool($0, 'getCursorBlink')")] public bool GetCursorBlink();
                [L("CS.cc.dpair($0, 'getSize')")] public (int Width, int Height) GetSize();
                [L("CS.cc.dc($0, 'setTextColour', $1)")] public void SetTextColour(int colour);
                [L("CS.cc.dc($0, 'setTextColour', $1)")] public void SetTextColor(int color);
                [L("CS.cc.dc($0, 'getTextColour')")] public int GetTextColour();
                [L("CS.cc.dc($0, 'getTextColour')")] public int GetTextColor();
                [L("CS.cc.dc($0, 'setBackgroundColour', $1)")] public void SetBackgroundColour(int colour);
                [L("CS.cc.dc($0, 'setBackgroundColour', $1)")] public void SetBackgroundColor(int color);
                [L("CS.cc.dc($0, 'getBackgroundColour')")] public int GetBackgroundColour();
                [L("CS.cc.dc($0, 'getBackgroundColour')")] public int GetBackgroundColor();
                [L("CS.cc.dbool($0, 'isColour')")] public bool IsColour();
                [L("CS.cc.dbool($0, 'isColour')")] public bool IsColor();
                [L("CS.cc.dc($0, 'blit', $1, $2, $3)")] public void Blit(string text, string textColors, string backgroundColors);
                [L("CS.cc.dc($0, 'setPaletteColour', $1, $2)")] public void SetPaletteColour(int colour, int rgb);
                [L("CS.cc.dc($0, 'setPaletteColour', $1, $2)")] public void SetPaletteColor(int color, int rgb);
                [L("CS.cc.dc($0, 'setPaletteColour', $1, $2, $3, $4)")] public void SetPaletteColour(int colour, double r, double g, double b);
                [L("CS.cc.dc($0, 'setPaletteColour', $1, $2, $3, $4)")] public void SetPaletteColor(int color, double r, double g, double b);
                [L("CS.cc.dpalette($0, $1)")] public int GetPaletteColour(int colour);
                [L("CS.cc.dpalette($0, $1)")] public int GetPaletteColor(int color);
                [L("CS.cc.dwriteAt($0, $1, $2, CS.str($3))")] public void WriteAt(int x, int y, object text);
                [L("CS.cc.dwriteAt($0, $1, $2, CS.str($3), $4, $5)")] public void WriteAt(int x, int y, object text, int fg, int bg);
            }
            public sealed class Monitor : TerminalDevice {
                private Monitor();
                [L("CS.cc.dfind(CS.Monitor, 'monitor')")] public static Monitor Find();
                [L("CS.cc.dfindAll(CS.Monitor, 'CC.Monitor[]', 'monitor')")] public static Monitor[] FindAll();
                [L("CS.cc.dwrap(CS.Monitor, $1, 'monitor')")] public static Monitor Wrap(string name);
                [L("CS.cc.dc($0, 'setTextScale', $1)")] public void SetTextScale(double scale);
                [L("CS.cc.dc($0, 'getTextScale')")] public double GetTextScale();
            }
            public sealed class Holoprojector : TerminalDevice {
                private Holoprojector();
                [L("CS.cc.dfind(CS.Holoprojector, 'holoprojector')")] public static Holoprojector Find();
                [L("CS.cc.dfindAll(CS.Holoprojector, 'CC.Holoprojector[]', 'holoprojector')")] public static Holoprojector[] FindAll();
                [L("CS.cc.dwrap(CS.Holoprojector, $1, 'holoprojector')")] public static Holoprojector Wrap(string name);
                [L("CS.cc.dc($0, 'setSize', $1, $2)")] public void SetSize(int width, int height);
                [L("CS.cc.dc($0, 'setScale', $1)")] public void SetScale(double scale);
                [L("CS.cc.dc($0, 'getScale')")] public double GetScale();
                [L("CS.cc.dc($0, 'setOpacity', $1)")] public void SetOpacity(double opacity);
                [L("CS.cc.dc($0, 'getOpacity')")] public double GetOpacity();
            }
            public sealed class Printer : Device {
                private Printer();
                [L("CS.cc.dfind(CS.Printer, 'printer')")] public static Printer Find();
                [L("CS.cc.dfindAll(CS.Printer, 'CC.Printer[]', 'printer')")] public static Printer[] FindAll();
                [L("CS.cc.dwrap(CS.Printer, $1, 'printer')")] public static Printer Wrap(string name);
                [L("CS.cc.dbool($0, 'newPage')")] public bool NewPage();
                [L("CS.cc.dbool($0, 'endPage')")] public bool EndPage();
                [L("CS.cc.dc($0, 'write', CS.str($1))")] public void Write(object text);
                [L("CS.cc.dc($0, 'setCursorPos', $1, $2)")] public void SetCursorPos(int x, int y);
                [L("CS.cc.dpair($0, 'getCursorPos')")] public (int X, int Y) GetCursorPos();
                [L("CS.cc.dpair($0, 'getPageSize')")] public (int Width, int Height) GetPageSize();
                [L("CS.cc.dc($0, 'setPageTitle')")] public void SetPageTitle();
                [L("CS.cc.dc($0, 'setPageTitle', $1)")] public void SetPageTitle(string title);
                [L("CS.cc.dc($0, 'getInkLevel')")] public int GetInkLevel();
                [L("CS.cc.dc($0, 'getPaperLevel')")] public int GetPaperLevel();
            }
            public sealed class Speaker : Device {
                private Speaker();
                [L("CS.cc.dfind(CS.Speaker, 'speaker')")] public static Speaker Find();
                [L("CS.cc.dfindAll(CS.Speaker, 'CC.Speaker[]', 'speaker')")] public static Speaker[] FindAll();
                [L("CS.cc.dwrap(CS.Speaker, $1, 'speaker')")] public static Speaker Wrap(string name);
                [L("CS.cc.dbool($0, 'playNote', $1)")] public bool PlayNote(string instrument);
                [L("CS.cc.dbool($0, 'playNote', $1, $2)")] public bool PlayNote(string instrument, double volume);
                [L("CS.cc.dbool($0, 'playNote', $1, $2, $3)")] public bool PlayNote(string instrument, double volume, double pitch);
                [L("CS.cc.dbool($0, 'playSound', $1)")] public bool PlaySound(string name);
                [L("CS.cc.dbool($0, 'playSound', $1, $2)")] public bool PlaySound(string name, double volume);
                [L("CS.cc.dbool($0, 'playSound', $1, $2, $3)")] public bool PlaySound(string name, double volume, double pitch);
                [L("CS.cc.dbool($0, 'playAudio', CS.cc.toLua($1))")] public bool PlayAudio(int[] samples);
                [L("CS.cc.dbool($0, 'playAudio', CS.cc.toLua($1), $2)")] public bool PlayAudio(int[] samples, double volume);
                [L("CS.cc.dbool($0, 'playAudio', CS.cc.toLua($1))")] public bool PlayAudio(sbyte[] samples);
                [L("CS.cc.dbool($0, 'playAudio', CS.cc.toLua($1), $2)")] public bool PlayAudio(sbyte[] samples, double volume);
                [L("CS.cc.dbool($0, 'playAudio', CS.cc.toLua($1))")] public bool PlayAudio(System.Collections.Generic.List<int> samples);
                [L("CS.cc.dbool($0, 'playAudio', CS.cc.toLua($1), $2)")] public bool PlayAudio(System.Collections.Generic.List<int> samples, double volume);
                [L("CS.cc.dc($0, 'stop')")] public void Stop();
            }
            public sealed class DiskDrive : Device {
                private DiskDrive();
                [L("CS.cc.dfind(CS.DiskDrive, 'drive')")] public static DiskDrive Find();
                [L("CS.cc.dfindAll(CS.DiskDrive, 'CC.DiskDrive[]', 'drive')")] public static DiskDrive[] FindAll();
                [L("CS.cc.dwrap(CS.DiskDrive, $1, 'drive')")] public static DiskDrive Wrap(string name);
                [L("CS.cc.dbool($0, 'isDiskPresent')")] public bool IsDiskPresent();
                [L("CS.cc.dstr($0, 'getDiskLabel')")] public string GetDiskLabel();
                [L("CS.cc.dc($0, 'setDiskLabel')")] public void SetDiskLabel();
                [L("CS.cc.dc($0, 'setDiskLabel', $1)")] public void SetDiskLabel(string label);
                [L("CS.cc.dbool($0, 'hasData')")] public bool HasData();
                [L("CS.cc.dstr($0, 'getMountPath')")] public string GetMountPath();
                [L("CS.cc.dbool($0, 'hasAudio')")] public bool HasAudio();
                [L("CS.cc.dstr($0, 'getAudioTitle')")] public string GetAudioTitle();
                [L("CS.cc.dc($0, 'playAudio')")] public void PlayAudio();
                [L("CS.cc.dc($0, 'stopAudio')")] public void StopAudio();
                [L("CS.cc.dc($0, 'ejectDisk')")] public void EjectDisk();
                [L("CS.cc.dnum($0, 'getDiskID')")] public int? GetDiskID();
            }
            public sealed class Modem : Device {
                private Modem();
                [L("CS.cc.dfind(CS.Modem, 'modem')")] public static Modem Find();
                [L("CS.cc.dfindAll(CS.Modem, 'CC.Modem[]', 'modem')")] public static Modem[] FindAll();
                [L("CS.cc.dwrap(CS.Modem, $1, 'modem')")] public static Modem Wrap(string name);
                [L("CS.cc.dc($0, 'open', $1)")] public void Open(int channel);
                [L("CS.cc.dbool($0, 'isOpen', $1)")] public bool IsOpen(int channel);
                [L("CS.cc.dc($0, 'close', $1)")] public void Close(int channel);
                [L("CS.cc.dc($0, 'closeAll')")] public void CloseAll();
                [L("CS.cc.dc($0, 'transmit', $1, $2, CS.cc.toLua($3))")] public void Transmit(int channel, int replyChannel, object message);
                [L("CS.cc.dbool($0, 'isWireless')")] public bool IsWireless();
                [L("CS.cc.stringArray(CS.cc.dc($0, 'getNamesRemote'))")] public string[] GetNamesRemote();
                [L("CS.cc.dbool($0, 'isPresentRemote', $1)")] public bool IsPresentRemote(string name);
                [L("CS.cc.dstr($0, 'getTypeRemote', $1)")] public string GetTypeRemote(string name);
                [L("CS.cc.dbool($0, 'hasTypeRemote', $1, $2)")] public bool HasTypeRemote(string name, string type);
                [L("CS.cc.stringArrayOrNull(CS.cc.dc($0, 'getMethodsRemote', $1))")] public string[] GetMethodsRemote(string name);
                [L("CS.cc.dremote($0, $1, $2, $3)")] public object[] CallRemote(string name, string method, params object[] args);
                [L("CS.cc.dstr($0, 'getNameLocal')")] public string GetNameLocal();
            }
            public sealed class RedstoneRelay : Device {
                private RedstoneRelay();
                [L("CS.cc.dfind(CS.RedstoneRelay, 'redstone_relay')")] public static RedstoneRelay Find();
                [L("CS.cc.dfindAll(CS.RedstoneRelay, 'CC.RedstoneRelay[]', 'redstone_relay')")] public static RedstoneRelay[] FindAll();
                [L("CS.cc.dwrap(CS.RedstoneRelay, $1, 'redstone_relay')")] public static RedstoneRelay Wrap(string name);
                [L("CS.cc.dc($0, 'setOutput', $1, $2)")] public void SetOutput(string side, bool on);
                [L("CS.cc.dbool($0, 'getOutput', $1)")] public bool GetOutput(string side);
                [L("CS.cc.dbool($0, 'getInput', $1)")] public bool GetInput(string side);
                [L("CS.cc.dc($0, 'setAnalogOutput', $1, $2)")] public void SetAnalogOutput(string side, int level);
                [L("CS.cc.dc($0, 'getAnalogOutput', $1)")] public int GetAnalogOutput(string side);
                [L("CS.cc.dc($0, 'getAnalogInput', $1)")] public int GetAnalogInput(string side);
                [L("CS.cc.dc($0, 'setBundledOutput', $1, $2)")] public void SetBundledOutput(string side, int mask);
                [L("CS.cc.dc($0, 'getBundledOutput', $1)")] public int GetBundledOutput(string side);
                [L("CS.cc.dc($0, 'getBundledInput', $1)")] public int GetBundledInput(string side);
                [L("CS.cc.dbool($0, 'testBundledInput', $1, $2)")] public bool TestBundledInput(string side, int mask);
            }
            public sealed class Computer : Device {
                private Computer();
                [L("CS.cc.dfind(CS.Computer, 'computer', 'turtle')")] public static Computer Find();
                [L("CS.cc.dfindAll(CS.Computer, 'CC.Computer[]', 'computer', 'turtle')")] public static Computer[] FindAll();
                [L("CS.cc.dwrap(CS.Computer, $1, 'computer', 'turtle')")] public static Computer Wrap(string name);
                [L("CS.cc.dc($0, 'turnOn')")] public void TurnOn();
                [L("CS.cc.dc($0, 'shutdown')")] public void Shutdown();
                [L("CS.cc.dc($0, 'reboot')")] public void Reboot();
                [L("CS.cc.dc($0, 'getID')")] public int GetID();
                [L("CS.cc.dbool($0, 'isOn')")] public bool IsOn();
                [L("CS.cc.dstr($0, 'getLabel')")] public string GetLabel();
            }
            public sealed class CommandBlock : Device {
                private CommandBlock();
                [L("CS.cc.dfind(CS.CommandBlock, 'command')")] public static CommandBlock Find();
                [L("CS.cc.dfindAll(CS.CommandBlock, 'CC.CommandBlock[]', 'command')")] public static CommandBlock[] FindAll();
                [L("CS.cc.dwrap(CS.CommandBlock, $1, 'command')")] public static CommandBlock Wrap(string name);
                [L("CS.cc.dstr($0, 'getCommand')")] public string GetCommand();
                [L("CS.cc.dc($0, 'setCommand', $1)")] public void SetCommand(string command);
                [L("CS.cc.dokPair($0, 'runCommand')")] public (bool Ok, string Error) RunCommand();
            }
            public sealed class QuantumRelay : Device {
                private QuantumRelay();
                [L("CS.cc.dfind(CS.QuantumRelay, 'quantum_relay')")] public static QuantumRelay Find();
                [L("CS.cc.dfindAll(CS.QuantumRelay, 'CC.QuantumRelay[]', 'quantum_relay')")] public static QuantumRelay[] FindAll();
                [L("CS.cc.dwrap(CS.QuantumRelay, $1, 'quantum_relay')")] public static QuantumRelay Wrap(string name);
                [L("CS.cc.dbool($0, 'isEnabled')")] public bool IsEnabled();
                [L("CS.cc.dc($0, 'setEnabled', $1)")] public void SetEnabled(bool on);
                [L("CS.cc.mapOf(CS.cc.dc($0, 'getStats'))")] public System.Collections.Generic.Dictionary<string, object> GetStats();
            }
            public sealed class Workbench : Device {
                private Workbench();
                [L("CS.cc.dfind(CS.Workbench, 'workbench')")] public static Workbench Find();
                [L("CS.cc.dfindAll(CS.Workbench, 'CC.Workbench[]', 'workbench')")] public static Workbench[] FindAll();
                [L("CS.cc.dwrap(CS.Workbench, $1, 'workbench')")] public static Workbench Wrap(string name);
                [L("CS.cc.dokPair($0, 'craft')")] public (bool Ok, string Error) Craft();
                [L("CS.cc.dokPair($0, 'craft', $1)")] public (bool Ok, string Error) Craft(int count);
            }
            public sealed class Item {
                private Item();
                public string Name { [L("CS.cc.fld($0, 'name')")] get; }
                public int Count { [L("CS.cc.fld($0, 'count')")] get; }
                public int Slot { [L("CS.cc.fld($0, 'slot')")] get; }
                public System.Collections.Generic.Dictionary<string, object> Details { [L("CS.cc.fld($0, 'details')")] get; }
                [L("CS.cc.itemString($0)")] public override string ToString();
            }
            public sealed class Fluid {
                private Fluid();
                public string Name { [L("CS.cc.fld($0, 'name')")] get; }
                public int Amount { [L("CS.cc.fld($0, 'amount')")] get; }
                public System.Collections.Generic.Dictionary<string, object> Details { [L("CS.cc.fld($0, 'details')")] get; }
                [L("CS.cc.fluidString($0)")] public override string ToString();
            }
            public sealed class Inventory : Device {
                private Inventory();
                [L("CS.cc.dfind(CS.Inventory, 'inventory')")] public static Inventory Find();
                [L("CS.cc.dfindAll(CS.Inventory, 'CC.Inventory[]', 'inventory')")] public static Inventory[] FindAll();
                [L("CS.cc.dwrap(CS.Inventory, $1, 'inventory')")] public static Inventory Wrap(string name);
                [L("CS.cc.dc($0, 'size')")] public int Size();
                [L("CS.cc.ditems($0)")] public System.Collections.Generic.Dictionary<int, Item> List();
                [L("CS.cc.ditem($0, $1)")] public Item GetItemDetail(int slot);
                [L("CS.cc.dc($0, 'getItemLimit', $1)")] public int GetItemLimit(int slot);
                [L("CS.cc.dc($0, 'pushItems', $1, $2)")] public int PushItems(string toName, int fromSlot);
                [L("CS.cc.dc($0, 'pushItems', $1, $2, $3)")] public int PushItems(string toName, int fromSlot, int limit);
                [L("CS.cc.dc($0, 'pushItems', $1, $2, $3, $4)")] public int PushItems(string toName, int fromSlot, int limit, int toSlot);
                [L("CS.cc.dc($0, 'pullItems', $1, $2)")] public int PullItems(string fromName, int fromSlot);
                [L("CS.cc.dc($0, 'pullItems', $1, $2, $3)")] public int PullItems(string fromName, int fromSlot, int limit);
                [L("CS.cc.dc($0, 'pullItems', $1, $2, $3, $4)")] public int PullItems(string fromName, int fromSlot, int limit, int toSlot);
            }
            public sealed class FluidStorage : Device {
                private FluidStorage();
                [L("CS.cc.dfind(CS.FluidStorage, 'fluid_storage')")] public static FluidStorage Find();
                [L("CS.cc.dfindAll(CS.FluidStorage, 'CC.FluidStorage[]', 'fluid_storage')")] public static FluidStorage[] FindAll();
                [L("CS.cc.dwrap(CS.FluidStorage, $1, 'fluid_storage')")] public static FluidStorage Wrap(string name);
                [L("CS.cc.dtanks($0)")] public System.Collections.Generic.List<Fluid> Tanks();
                [L("CS.cc.dc($0, 'pushFluid', $1)")] public int PushFluid(string toName);
                [L("CS.cc.dc($0, 'pushFluid', $1, $2)")] public int PushFluid(string toName, int limit);
                [L("CS.cc.dc($0, 'pushFluid', $1, $2, $3)")] public int PushFluid(string toName, int limit, string fluidName);
                [L("CS.cc.dc($0, 'pullFluid', $1)")] public int PullFluid(string fromName);
                [L("CS.cc.dc($0, 'pullFluid', $1, $2)")] public int PullFluid(string fromName, int limit);
                [L("CS.cc.dc($0, 'pullFluid', $1, $2, $3)")] public int PullFluid(string fromName, int limit, string fluidName);
            }
            public sealed class EnergyStorage : Device {
                private EnergyStorage();
                [L("CS.cc.dfind(CS.EnergyStorage, 'energy_storage')")] public static EnergyStorage Find();
                [L("CS.cc.dfindAll(CS.EnergyStorage, 'CC.EnergyStorage[]', 'energy_storage')")] public static EnergyStorage[] FindAll();
                [L("CS.cc.dwrap(CS.EnergyStorage, $1, 'energy_storage')")] public static EnergyStorage Wrap(string name);
                [L("CS.cc.dc($0, 'getEnergy')")] public int GetEnergy();
                [L("CS.cc.dc($0, 'getEnergyCapacity')")] public int GetEnergyCapacity();
            }
        """;

    private static final String CC_UNLEASHED = """
            public sealed class SolarPanel : Device {
                private SolarPanel();
                [L("CS.cc.dfind(CS.SolarPanel, 'solar_panel')")] public static SolarPanel Find();
                [L("CS.cc.dfindAll(CS.SolarPanel, 'CC.SolarPanel[]', 'solar_panel')")] public static SolarPanel[] FindAll();
                [L("CS.cc.dwrap(CS.SolarPanel, $1, 'solar_panel')")] public static SolarPanel Wrap(string name);
                [L("CS.cc.dint($0, 'getOutput')")] public int GetOutput();
                [L("CS.cc.dint($0, 'getLight')")] public int GetLight();
                [L("CS.cc.dbool($0, 'canSeeSky')")] public bool CanSeeSky();
                [L("CS.cc.dlong($0, 'getEnergy')")] public long GetEnergy();
                [L("CS.cc.dlong($0, 'getEnergyCapacity')")] public long GetEnergyCapacity();
            }
            public sealed class Capacitor : Device {
                private Capacitor();
                [L("CS.cc.dfind(CS.Capacitor, 'capacitor')")] public static Capacitor Find();
                [L("CS.cc.dfindAll(CS.Capacitor, 'CC.Capacitor[]', 'capacitor')")] public static Capacitor[] FindAll();
                [L("CS.cc.dwrap(CS.Capacitor, $1, 'capacitor')")] public static Capacitor Wrap(string name);
                [L("CS.cc.dlong($0, 'getEnergy')")] public long GetEnergy();
                [L("CS.cc.dlong($0, 'getEnergyCapacity')")] public long GetEnergyCapacity();
                [L("CS.cc.dnumber($0, 'getFill')")] public double GetFill();
                [L("CS.cc.dlong($0, 'getInputRate')")] public long GetInputRate();
                [L("CS.cc.dlong($0, 'getOutputRate')")] public long GetOutputRate();
                [L("CS.cc.dc($0, 'setOutput', $1, $2)")] public void SetOutput(string side, bool on);
                [L("CS.cc.dbool($0, 'getOutput', $1)")] public bool GetOutput(string side);
                [L("CS.cc.dboolMap($0, 'getOutputs')")] public System.Collections.Generic.Dictionary<string, bool> GetOutputs();
            }
            public sealed class FusionReactor : Device {
                private FusionReactor();
                [L("CS.cc.dfind(CS.FusionReactor, 'fusion_reactor')")] public static FusionReactor Find();
                [L("CS.cc.dfindAll(CS.FusionReactor, 'CC.FusionReactor[]', 'fusion_reactor')")] public static FusionReactor[] FindAll();
                [L("CS.cc.dwrap(CS.FusionReactor, $1, 'fusion_reactor')")] public static FusionReactor Wrap(string name);
                [L("CS.cc.dokPair($0, 'ignite')")] public (bool Ok, string Error) Ignite();
                [L("CS.cc.dc($0, 'scram')")] public void Scram();
                [L("CS.cc.dbool($0, 'isIgnited')")] public bool IsIgnited();
                [L("CS.cc.dnumber($0, 'getTemperature')")] public double GetTemperature();
                [L("CS.cc.dnumber($0, 'getDensity')")] public double GetDensity();
                [L("CS.cc.dnumber($0, 'getFieldStrength')")] public double GetFieldStrength();
                [L("CS.cc.dnumber($0, 'getFieldTarget')")] public double GetFieldTarget();
                [L("CS.cc.dc($0, 'setFieldStrength', $1)")] public void SetFieldStrength(double value);
                [L("CS.cc.dnumber($0, 'getRequiredField')")] public double GetRequiredField();
                [L("CS.cc.dnumber($0, 'getStability')")] public double GetStability();
                [L("CS.cc.dnumber($0, 'getHeating')")] public double GetHeating();
                [L("CS.cc.dc($0, 'setHeating', $1)")] public void SetHeating(double value);
                [L("CS.cc.dnumber($0, 'getInjectionRate')")] public double GetInjectionRate();
                [L("CS.cc.dc($0, 'setInjectionRate', $1)")] public void SetInjectionRate(double value);
                [L("CS.cc.dnumber($0, 'getReactionRate')")] public double GetReactionRate();
                [L("CS.cc.dnumber($0, 'getPowerOutput')")] public double GetPowerOutput();
                [L("CS.cc.dnumber($0, 'getNetOutput')")] public double GetNetOutput();
                [L("CS.cc.dlong($0, 'getEnergy')")] public long GetEnergy();
                [L("CS.cc.dlong($0, 'getEnergyCapacity')")] public long GetEnergyCapacity();
                [L("CS.cc.dlong($0, 'getFuel')")] public long GetFuel();
                [L("CS.cc.dint($0, 'getCoils')")] public int GetCoils();
            }
            public sealed class Amplitude {
                private Amplitude();
                public double Re { [L("CS.cc.fld($0, 're')")] get; }
                public double Im { [L("CS.cc.fld($0, 'im')")] get; }
                [L("CS.ToString($0)")] public override string ToString();
            }
            public sealed class CircuitResult {
                private CircuitResult();
                public System.Collections.Generic.List<object> Measurements { [L("CS.cc.fld($0, 'measurements')")] get; }
                public int Gates { [L("CS.cc.fld($0, 'gates')")] get; }
                [L("CS.ToString($0)")] public override string ToString();
            }
            public sealed class QuantumProcessor : Device {
                private QuantumProcessor();
                [L("CS.cc.dfind(CS.QuantumProcessor, 'quantum_processor')")] public static QuantumProcessor Find();
                [L("CS.cc.dfindAll(CS.QuantumProcessor, 'CC.QuantumProcessor[]', 'quantum_processor')")] public static QuantumProcessor[] FindAll();
                [L("CS.cc.dwrap(CS.QuantumProcessor, $1, 'quantum_processor')")] public static QuantumProcessor Wrap(string name);
                [L("CS.cc.dc($0, 'reset', $1)")] public void Reset(int qubits);
                [L("CS.cc.dint($0, 'getQubits')")] public int GetQubits();
                [L("CS.cc.dc($0, 'h', $1)")] public void H(int qubit);
                [L("CS.cc.dc($0, 'x', $1)")] public void X(int qubit);
                [L("CS.cc.dc($0, 'y', $1)")] public void Y(int qubit);
                [L("CS.cc.dc($0, 'z', $1)")] public void Z(int qubit);
                [L("CS.cc.dc($0, 's', $1)")] public void S(int qubit);
                [L("CS.cc.dc($0, 't', $1)")] public void T(int qubit);
                [L("CS.cc.dc($0, 'rx', $1, $2)")] public void Rx(int qubit, double angle);
                [L("CS.cc.dc($0, 'ry', $1, $2)")] public void Ry(int qubit, double angle);
                [L("CS.cc.dc($0, 'rz', $1, $2)")] public void Rz(int qubit, double angle);
                [L("CS.cc.dc($0, 'cnot', $1, $2)")] public void Cnot(int control, int target);
                [L("CS.cc.dc($0, 'cz', $1, $2)")] public void Cz(int a, int b);
                [L("CS.cc.dc($0, 'swap', $1, $2)")] public void Swap(int a, int b);
                [L("CS.cc.dc($0, 'toffoli', $1, $2, $3)")] public void Toffoli(int a, int b, int target);
                [L("CS.cc.dint($0, 'measure', $1)")] public int Measure(int qubit);
                [L("CS.cc.dstr($0, 'measureAll')")] public string MeasureAll();
                [L("CS.cc.dnumber($0, 'getProbability', $1)")] public double GetProbability(int qubit);
                [L("CS.cc.dnumbers($0, 'getProbabilities')")] public double[] GetProbabilities();
                [L("CS.cc.damplitudes($0)")] public System.Collections.Generic.List<Amplitude> GetAmplitudes();
                [L("CS.cc.drun($0, $1)")] public CircuitResult Run(string circuit);
                [L("CS.cc.dlong($0, 'random', $1)")] public long Random(int bits);
                [L("CS.cc.dlong($0, 'getEnergy')")] public long GetEnergy();
                [L("CS.cc.dlong($0, 'getEnergyCapacity')")] public long GetEnergyCapacity();
            }
            public sealed class Partner {
                private Partner();
                public int X { [L("CS.cc.fld($0, 'x')")] get; }
                public int Y { [L("CS.cc.fld($0, 'y')")] get; }
                public int Z { [L("CS.cc.fld($0, 'z')")] get; }
                public string Dimension { [L("CS.cc.fld($0, 'dimension')")] get; }
                [L("CS.ToString($0)")] public override string ToString();
            }
            public sealed class QuantumLink : Device {
                private QuantumLink();
                [L("CS.cc.dfind(CS.QuantumLink, 'quantum_link')")] public static QuantumLink Find();
                [L("CS.cc.dfindAll(CS.QuantumLink, 'CC.QuantumLink[]', 'quantum_link')")] public static QuantumLink[] FindAll();
                [L("CS.cc.dwrap(CS.QuantumLink, $1, 'quantum_link')")] public static QuantumLink Wrap(string name);
                [L("CS.cc.dbool($0, 'isLinked')")] public bool IsLinked();
                [L("CS.cc.dpartner($0)")] public Partner GetPartner();
                [L("CS.cc.dbool($0, 'send', CS.cc.toLua($1))")] public bool Send(object message);
                [L("CS.cc.dcountPair($0, 'transferItems')")] public (int Count, string Error) TransferItems();
                [L("CS.cc.dcountPair($0, 'transferItems', $1)")] public (int Count, string Error) TransferItems(int limit);
                [L("CS.cc.dlong($0, 'transferEnergy', CS.cc.l2n($1))")] public long TransferEnergy(long amount);
                [L("CS.cc.ditemList($0, 'getItems')")] public System.Collections.Generic.List<Item> GetItems();
                [L("CS.cc.dlong($0, 'getEnergy')")] public long GetEnergy();
                [L("CS.cc.dlong($0, 'getEnergyCapacity')")] public long GetEnergyCapacity();
            }
            public sealed class Particle {
                private Particle();
                public string Name { [L("CS.cc.fld($0, 'name')")] get; }
                public double Px { [L("CS.cc.fld($0, 'px')")] get; }
                public double Py { [L("CS.cc.fld($0, 'py')")] get; }
                public double Pz { [L("CS.cc.fld($0, 'pz')")] get; }
                public double Energy { [L("CS.cc.fld($0, 'energy')")] get; }
                [L("CS.ToString($0)")] public override string ToString();
            }
            public sealed class Collision {
                private Collision();
                public double Energy { [L("CS.cc.fld($0, 'energy')")] get; }
                public string Kind { [L("CS.cc.fld($0, 'kind')")] get; }
                public string Product { [L("CS.cc.fld($0, 'product')")] get; }
                public bool Consumed { [L("CS.cc.fld($0, 'consumed')")] get; }
                public System.Collections.Generic.List<Particle> Particles { [L("CS.cc.fld($0, 'particles')")] get; }
                public System.Collections.Generic.Dictionary<string, object> Details { [L("CS.cc.fld($0, 'details')")] get; }
                [L("CS.ToString($0)")] public override string ToString();
            }
            public sealed class ParticleCollider : Device {
                private ParticleCollider();
                [L("CS.cc.dfind(CS.ParticleCollider, 'particle_collider')")] public static ParticleCollider Find();
                [L("CS.cc.dfindAll(CS.ParticleCollider, 'CC.ParticleCollider[]', 'particle_collider')")] public static ParticleCollider[] FindAll();
                [L("CS.cc.dwrap(CS.ParticleCollider, $1, 'particle_collider')")] public static ParticleCollider Wrap(string name);
                [L("CS.cc.dokPair($0, 'isRingComplete')")] public (bool Ok, string Problem) IsRingComplete();
                [L("CS.cc.dint($0, 'getRingLength')")] public int GetRingLength();
                [L("CS.cc.dnumber($0, 'getMaxEnergy')")] public double GetMaxEnergy();
                [L("CS.cc.dnumber($0, 'getBeamEnergy')")] public double GetBeamEnergy();
                [L("CS.cc.dc($0, 'setBeamEnergy', $1)")] public void SetBeamEnergy(double tev);
                [L("CS.cc.dlong($0, 'getCollisionCost')")] public long GetCollisionCost();
                [L("CS.cc.dbool($0, 'isBusy')")] public bool IsBusy();
                [L("CS.cc.dokPair($0, 'collide')")] public (bool Ok, string Error) Collide();
                [L("CS.cc.collisionOf(CS.cc.dc($0, 'getLastCollision'))")] public Collision GetLastCollision();
                [L("CS.cc.dlong($0, 'getEnergy')")] public long GetEnergy();
                [L("CS.cc.dlong($0, 'getEnergyCapacity')")] public long GetEnergyCapacity();
            }
            public sealed class FieldTargets {
                private FieldTargets();
                public bool Items { [L("CS.cc.fld($0, 'items')")] get; }
                public bool Mobs { [L("CS.cc.fld($0, 'mobs')")] get; }
                public bool Players { [L("CS.cc.fld($0, 'players')")] get; }
                [L("CS.ToString($0)")] public override string ToString();
            }
            public sealed class FieldEntity {
                private FieldEntity();
                public string Name { [L("CS.cc.fld($0, 'name')")] get; }
                public string Type { [L("CS.cc.fld($0, 'type')")] get; }
                public double X { [L("CS.cc.fld($0, 'x')")] get; }
                public double Y { [L("CS.cc.fld($0, 'y')")] get; }
                public double Z { [L("CS.cc.fld($0, 'z')")] get; }
                public double Distance { [L("CS.cc.fld($0, 'distance')")] get; }
                [L("CS.ToString($0)")] public override string ToString();
            }
            public sealed class FieldGenerator : Device {
                private FieldGenerator();
                [L("CS.cc.dfind(CS.FieldGenerator, 'field_generator')")] public static FieldGenerator Find();
                [L("CS.cc.dfindAll(CS.FieldGenerator, 'CC.FieldGenerator[]', 'field_generator')")] public static FieldGenerator[] FindAll();
                [L("CS.cc.dwrap(CS.FieldGenerator, $1, 'field_generator')")] public static FieldGenerator Wrap(string name);
                [L("CS.cc.dc($0, 'setMode', $1)")] public void SetMode(string mode);
                [L("CS.cc.dstr($0, 'getMode')")] public string GetMode();
                [L("CS.cc.dc($0, 'setRadius', $1)")] public void SetRadius(int blocks);
                [L("CS.cc.dint($0, 'getRadius')")] public int GetRadius();
                [L("CS.cc.dc($0, 'setStrength', $1)")] public void SetStrength(double value);
                [L("CS.cc.dnumber($0, 'getStrength')")] public double GetStrength();
                [L("CS.cc.dc($0, 'setTargets', $1, $2, $3)")] public void SetTargets(bool items, bool mobs, bool players);
                [L("CS.cc.dtargets($0)")] public FieldTargets GetTargets();
                [L("CS.cc.dbool($0, 'isActive')")] public bool IsActive();
                [L("CS.cc.dlong($0, 'getCost')")] public long GetCost();
                [L("CS.cc.dentities($0)")] public System.Collections.Generic.List<FieldEntity> GetEntities();
                [L("CS.cc.dlong($0, 'getEnergy')")] public long GetEnergy();
                [L("CS.cc.dlong($0, 'getEnergyCapacity')")] public long GetEnergyCapacity();
            }
            public sealed class ArController : Device {
                private ArController();
                [L("CS.cc.dfind(CS.ArController, 'ar_controller')")] public static ArController Find();
                [L("CS.cc.dfindAll(CS.ArController, 'CC.ArController[]', 'ar_controller')")] public static ArController[] FindAll();
                [L("CS.cc.dwrap(CS.ArController, $1, 'ar_controller')")] public static ArController Wrap(string name);
                [L("CS.cc.dc($0, 'clear')")] public void Clear();
                [L("CS.cc.dint($0, 'addText', $1, $2, CS.str($3))")] public int AddText(double x, double y, object text);
                [L("CS.cc.dint($0, 'addText', $1, $2, CS.str($3), $4)")] public int AddText(double x, double y, object text, int colour);
                [L("CS.cc.dint($0, 'addText', $1, $2, CS.str($3), $4, $5)")] public int AddText(double x, double y, object text, int colour, double scale);
                [L("CS.cc.dint($0, 'addRect', $1, $2, $3, $4)")] public int AddRect(double x, double y, double width, double height);
                [L("CS.cc.dint($0, 'addRect', $1, $2, $3, $4, $5)")] public int AddRect(double x, double y, double width, double height, int colour);
                [L("CS.cc.dint($0, 'addRect', $1, $2, $3, $4, $5, $6)")] public int AddRect(double x, double y, double width, double height, int colour, double alpha);
                [L("CS.cc.dint($0, 'addLine', $1, $2, $3, $4)")] public int AddLine(double x1, double y1, double x2, double y2);
                [L("CS.cc.dint($0, 'addLine', $1, $2, $3, $4, $5)")] public int AddLine(double x1, double y1, double x2, double y2, int colour);
                [L("CS.cc.dint($0, 'addBar', $1, $2, $3, $4, $5)")] public int AddBar(double x, double y, double width, double height, double value);
                [L("CS.cc.dint($0, 'addBar', $1, $2, $3, $4, $5, $6)")] public int AddBar(double x, double y, double width, double height, double value, int colour);
                [L("CS.cc.dint($0, 'addBar', $1, $2, $3, $4, $5, $6, $7)")] public int AddBar(double x, double y, double width, double height, double value, int colour, int background);
                [L("CS.cc.dc($0, 'setText', $1, CS.str($2))")] public void SetText(int id, object text);
                [L("CS.cc.dc($0, 'setValue', $1, $2)")] public void SetValue(int id, double value);
                [L("CS.cc.dc($0, 'setColour', $1, $2)")] public void SetColour(int id, int colour);
                [L("CS.cc.dc($0, 'setColour', $1, $2)")] public void SetColor(int id, int color);
                [L("CS.cc.dc($0, 'move', $1, $2, $3)")] public void Move(int id, double x, double y);
                [L("CS.cc.dbool($0, 'remove', $1)")] public bool Remove(int id);
                [L("CS.cc.dc($0, 'setVisible', $1)")] public void SetVisible(bool on);
                [L("CS.cc.dbool($0, 'isVisible')")] public bool IsVisible();
                [L("CS.cc.stringArray(CS.cc.dc($0, 'getPlayers'))")] public string[] GetPlayers();
                [L("CS.cc.dpair($0, 'getSize')")] public (int Width, int Height) GetSize();
                [L("CS.cc.dint($0, 'getElementCount')")] public int GetElementCount();
            }
        """;

    private static final String CC_POWER = """
            public sealed class Boiler : Device {
                private Boiler();
                [L("CS.cc.dfind(CS.Boiler, 'boiler')")] public static Boiler Find();
                [L("CS.cc.dfindAll(CS.Boiler, 'CC.Boiler[]', 'boiler')")] public static Boiler[] FindAll();
                [L("CS.cc.dwrap(CS.Boiler, $1, 'boiler')")] public static Boiler Wrap(string name);
                [L("CS.cc.dnumber($0, 'getTemperature')")] public double GetTemperature();
                [L("CS.cc.dint($0, 'getSteamRate')")] public int GetSteamRate();
                [L("CS.cc.dnumber($0, 'getBurnRate')")] public double GetBurnRate();
                [L("CS.cc.dc($0, 'setBurnRate', $1)")] public void SetBurnRate(double rate);
                [L("CS.cc.dint($0, 'getWaterSources')")] public int GetWaterSources();
                [L("CS.cc.dint($0, 'getLavaSources')")] public int GetLavaSources();
                [L("CS.cc.ditemOf($0, 'getFuel')")] public Item GetFuel();
                [L("CS.cc.dint($0, 'getBurnTime')")] public int GetBurnTime();
            }
            public sealed class SteamTurbine : Device {
                private SteamTurbine();
                [L("CS.cc.dfind(CS.SteamTurbine, 'steam_turbine')")] public static SteamTurbine Find();
                [L("CS.cc.dfindAll(CS.SteamTurbine, 'CC.SteamTurbine[]', 'steam_turbine')")] public static SteamTurbine[] FindAll();
                [L("CS.cc.dwrap(CS.SteamTurbine, $1, 'steam_turbine')")] public static SteamTurbine Wrap(string name);
                [L("CS.cc.dnumber($0, 'getRotorSpeed')")] public double GetRotorSpeed();
                [L("CS.cc.dint($0, 'getSteamRate')")] public int GetSteamRate();
                [L("CS.cc.dnumber($0, 'getValve')")] public double GetValve();
                [L("CS.cc.dc($0, 'setValve', $1)")] public void SetValve(double value);
                [L("CS.cc.dnumber($0, 'getLoad')")] public double GetLoad();
                [L("CS.cc.dc($0, 'setLoad', $1)")] public void SetLoad(double value);
                [L("CS.cc.dnumber($0, 'getEfficiency')")] public double GetEfficiency();
                [L("CS.cc.dint($0, 'getOutput')")] public int GetOutput();
                [L("CS.cc.dbool($0, 'isTripped')")] public bool IsTripped();
                [L("CS.cc.dbool($0, 'reset')")] public bool Reset();
                [L("CS.cc.dlong($0, 'getEnergy')")] public long GetEnergy();
                [L("CS.cc.dlong($0, 'getEnergyCapacity')")] public long GetEnergyCapacity();
            }
            public sealed class WindTurbine : Device {
                private WindTurbine();
                [L("CS.cc.dfind(CS.WindTurbine, 'wind_turbine')")] public static WindTurbine Find();
                [L("CS.cc.dfindAll(CS.WindTurbine, 'CC.WindTurbine[]', 'wind_turbine')")] public static WindTurbine[] FindAll();
                [L("CS.cc.dwrap(CS.WindTurbine, $1, 'wind_turbine')")] public static WindTurbine Wrap(string name);
                [L("CS.cc.dnumber($0, 'getWindSpeed')")] public double GetWindSpeed();
                [L("CS.cc.dnumber($0, 'getRotorSpeed')")] public double GetRotorSpeed();
                [L("CS.cc.dnumber($0, 'getPitch')")] public double GetPitch();
                [L("CS.cc.dc($0, 'setPitch', $1)")] public void SetPitch(double degrees);
                [L("CS.cc.dbool($0, 'getBrake')")] public bool GetBrake();
                [L("CS.cc.dc($0, 'setBrake', $1)")] public void SetBrake(bool on);
                [L("CS.cc.dint($0, 'getOutput')")] public int GetOutput();
                [L("CS.cc.dnumber($0, 'getDamage')")] public double GetDamage();
                [L("CS.cc.dbool($0, 'isBroken')")] public bool IsBroken();
                [L("CS.cc.dnumber($0, 'getObstruction')")] public double GetObstruction();
                [L("CS.cc.dlong($0, 'getEnergy')")] public long GetEnergy();
                [L("CS.cc.dlong($0, 'getEnergyCapacity')")] public long GetEnergyCapacity();
                [L("CS.cc.dnumber($0, 'getBladeLength')")] public double GetBladeLength();
                [L("CS.cc.dnumber($0, 'getRatedSpeed')")] public double GetRatedSpeed();
                [L("CS.cc.dint($0, 'getRatedPower')")] public int GetRatedPower();
            }
            public sealed class HydroTurbine : Device {
                private HydroTurbine();
                [L("CS.cc.dfind(CS.HydroTurbine, 'hydro_turbine')")] public static HydroTurbine Find();
                [L("CS.cc.dfindAll(CS.HydroTurbine, 'CC.HydroTurbine[]', 'hydro_turbine')")] public static HydroTurbine[] FindAll();
                [L("CS.cc.dwrap(CS.HydroTurbine, $1, 'hydro_turbine')")] public static HydroTurbine Wrap(string name);
                [L("CS.cc.dint($0, 'getFlow')")] public int GetFlow();
                [L("CS.cc.dnumber($0, 'getGate')")] public double GetGate();
                [L("CS.cc.dc($0, 'setGate', $1)")] public void SetGate(double value);
                [L("CS.cc.dint($0, 'getOutput')")] public int GetOutput();
                [L("CS.cc.dlong($0, 'getEnergy')")] public long GetEnergy();
                [L("CS.cc.dlong($0, 'getEnergyCapacity')")] public long GetEnergyCapacity();
            }
            public sealed class FuelRod {
                private FuelRod();
                public int Slot { [L("CS.cc.fld($0, 'slot')")] get; }
                public double Burnup { [L("CS.cc.fld($0, 'burnup')")] get; }
                [L("CS.ToString($0)")] public override string ToString();
            }
            public sealed class FissionReactor : Device {
                private FissionReactor();
                [L("CS.cc.dfind(CS.FissionReactor, 'fission_reactor')")] public static FissionReactor Find();
                [L("CS.cc.dfindAll(CS.FissionReactor, 'CC.FissionReactor[]', 'fission_reactor')")] public static FissionReactor[] FindAll();
                [L("CS.cc.dwrap(CS.FissionReactor, $1, 'fission_reactor')")] public static FissionReactor Wrap(string name);
                [L("CS.cc.dnumber($0, 'getControlRods')")] public double GetControlRods();
                [L("CS.cc.dc($0, 'setControlRods', $1)")] public void SetControlRods(double value);
                [L("CS.cc.dc($0, 'scram')")] public void Scram();
                [L("CS.cc.dnumber($0, 'getPower')")] public double GetPower();
                [L("CS.cc.dnumber($0, 'getReactivity')")] public double GetReactivity();
                [L("CS.cc.dnumber($0, 'getTemperature')")] public double GetTemperature();
                [L("CS.cc.dnumber($0, 'getMaxTemperature')")] public double GetMaxTemperature();
                [L("CS.cc.dint($0, 'getSteamRate')")] public int GetSteamRate();
                [L("CS.cc.dnumber($0, 'getXenon')")] public double GetXenon();
                [L("CS.cc.dint($0, 'getFuelRods')")] public int GetFuelRods();
                [L("CS.cc.dfuelRods($0)")] public System.Collections.Generic.List<FuelRod> GetFuel();
                [L("CS.cc.dint($0, 'getCoolant')")] public int GetCoolant();
                [L("CS.cc.dint($0, 'getModerators')")] public int GetModerators();
                [L("CS.cc.dnumber($0, 'getShielding')")] public double GetShielding();
                [L("CS.cc.dnumber($0, 'getRadiation')")] public double GetRadiation();
            }
            public sealed class Rtg : Device {
                private Rtg();
                [L("CS.cc.dfind(CS.Rtg, 'rtg')")] public static Rtg Find();
                [L("CS.cc.dfindAll(CS.Rtg, 'CC.Rtg[]', 'rtg')")] public static Rtg[] FindAll();
                [L("CS.cc.dwrap(CS.Rtg, $1, 'rtg')")] public static Rtg Wrap(string name);
                [L("CS.cc.dint($0, 'getOutput')")] public int GetOutput();
                [L("CS.cc.dint($0, 'getFuelRods')")] public int GetFuelRods();
                [L("CS.cc.dnumber($0, 'getFuelLeft')")] public double GetFuelLeft();
                [L("CS.cc.dlong($0, 'getEnergy')")] public long GetEnergy();
                [L("CS.cc.dlong($0, 'getEnergyCapacity')")] public long GetEnergyCapacity();
            }
            public sealed class BatteryBank : Device {
                private BatteryBank();
                [L("CS.cc.dfind(CS.BatteryBank, 'battery_bank')")] public static BatteryBank Find();
                [L("CS.cc.dfindAll(CS.BatteryBank, 'CC.BatteryBank[]', 'battery_bank')")] public static BatteryBank[] FindAll();
                [L("CS.cc.dwrap(CS.BatteryBank, $1, 'battery_bank')")] public static BatteryBank Wrap(string name);
                [L("CS.cc.dlong($0, 'getEnergy')")] public long GetEnergy();
                [L("CS.cc.dlong($0, 'getEnergyCapacity')")] public long GetEnergyCapacity();
                [L("CS.cc.dnumber($0, 'getFill')")] public double GetFill();
                [L("CS.cc.dlong($0, 'getInputRate')")] public long GetInputRate();
                [L("CS.cc.dlong($0, 'getOutputRate')")] public long GetOutputRate();
                [L("CS.cc.dstr($0, 'getMode')")] public string GetMode();
                [L("CS.cc.dc($0, 'setMode', $1)")] public void SetMode(string mode);
            }
            public sealed class GridDevice {
                private GridDevice();
                public string Name { [L("CS.cc.fld($0, 'name')")] get; }
                public string Type { [L("CS.cc.fld($0, 'type')")] get; }
                [L("CS.ToString($0)")] public override string ToString();
            }
            public sealed class GridInterface : Device {
                private GridInterface();
                [L("CS.cc.dfind(CS.GridInterface, 'grid_interface')")] public static GridInterface Find();
                [L("CS.cc.dfindAll(CS.GridInterface, 'CC.GridInterface[]', 'grid_interface')")] public static GridInterface[] FindAll();
                [L("CS.cc.dwrap(CS.GridInterface, $1, 'grid_interface')")] public static GridInterface Wrap(string name);
                [L("CS.cc.dgridDevices($0)")] public System.Collections.Generic.List<GridDevice> GetDevices();
                [L("CS.cc.dlong($0, 'getSupply')")] public long GetSupply();
                [L("CS.cc.dlong($0, 'getDemand')")] public long GetDemand();
                [L("CS.cc.dlong($0, 'getTransfer')")] public long GetTransfer();
                [L("CS.cc.dlong($0, 'getStored')")] public long GetStored();
                [L("CS.cc.dlong($0, 'getStorageCapacity')")] public long GetStorageCapacity();
                [L("CS.cc.dlong($0, 'getLimit')")] public long GetLimit();
                [L("CS.cc.dbool($0, 'isPowered')")] public bool IsPowered();
                [L("CS.cc.dint($0, 'getCableCount')")] public int GetCableCount();
            }
            public sealed class Lamp : Device {
                private Lamp();
                [L("CS.cc.dfind(CS.Lamp, 'lamp')")] public static Lamp Find();
                [L("CS.cc.dfindAll(CS.Lamp, 'CC.Lamp[]', 'lamp')")] public static Lamp[] FindAll();
                [L("CS.cc.dwrap(CS.Lamp, $1, 'lamp')")] public static Lamp Wrap(string name);
                [L("CS.cc.dc($0, 'setOn', $1)")] public void SetOn(bool on);
                [L("CS.cc.dbool($0, 'isOn')")] public bool IsOn();
                [L("CS.cc.dc($0, 'setBrightness', $1)")] public void SetBrightness(int level);
                [L("CS.cc.dint($0, 'getBrightness')")] public int GetBrightness();
                [L("CS.cc.dc($0, 'setColour', $1)")] public void SetColour(int rgb);
                [L("CS.cc.dc($0, 'setColour', $1)")] public void SetColor(int rgb);
                [L("CS.cc.dint($0, 'getColour')")] public int GetColour();
                [L("CS.cc.dint($0, 'getColour')")] public int GetColor();
                [L("CS.cc.dbool($0, 'isPowered')")] public bool IsPowered();
                [L("CS.cc.dbool($0, 'isLit')")] public bool IsLit();
                [L("CS.cc.dstr($0, 'getKind')")] public string GetKind();
                [L("CS.cc.dlong($0, 'getPowerUse')")] public long GetPowerUse();
            }
            public sealed class Recipe {
                private Recipe();
                public System.Collections.Generic.List<Item> Inputs { [L("CS.cc.fld($0, 'inputs')")] get; }
                public Item Output { [L("CS.cc.fld($0, 'output')")] get; }
                public long Energy { [L("CS.cc.fld($0, 'energy')")] get; }
                public int Time { [L("CS.cc.fld($0, 'time')")] get; }
                [L("CS.ToString($0)")] public override string ToString();
            }
            public class Machine : Device {
                private Machine();
                [L("CS.cc.dfind(CS.Machine, 'machine', 'electric_furnace', 'crusher', 'arc_furnace')")] public static Machine Find();
                [L("CS.cc.dfindAll(CS.Machine, 'CC.Machine[]', 'machine', 'electric_furnace', 'crusher', 'arc_furnace')")] public static Machine[] FindAll();
                [L("CS.cc.dwrap(CS.Machine, $1, 'machine', 'electric_furnace', 'crusher', 'arc_furnace')")] public static Machine Wrap(string name);
                [L("CS.cc.dokPair($0, 'start')")] public (bool Ok, string Reason) Start();
                [L("CS.cc.dokPair($0, 'start', $1)")] public (bool Ok, string Reason) Start(int count);
                [L("CS.cc.dc($0, 'stop')")] public void Stop();
                [L("CS.cc.dbool($0, 'isRunning')")] public bool IsRunning();
                [L("CS.cc.dnum($0, 'getRemaining')")] public int? GetRemaining();
                [L("CS.cc.dnumber($0, 'getProgress')")] public double GetProgress();
                [L("CS.cc.drecipe($0)")] public Recipe GetRecipe();
                [L("CS.cc.ditemList($0, 'getItems')")] public System.Collections.Generic.List<Item> GetItems();
                [L("CS.cc.dint($0, 'getMade')")] public int GetMade();
                [L("CS.cc.dlong($0, 'getEnergyUse')")] public long GetEnergyUse();
                [L("CS.cc.dlong($0, 'getEnergy')")] public long GetEnergy();
                [L("CS.cc.dlong($0, 'getEnergyCapacity')")] public long GetEnergyCapacity();
            }
            public sealed class Centrifuge : Machine {
                private Centrifuge();
                [L("CS.cc.dfind(CS.Centrifuge, 'centrifuge')")] public static new Centrifuge Find();
                [L("CS.cc.dfindAll(CS.Centrifuge, 'CC.Centrifuge[]', 'centrifuge')")] public static new Centrifuge[] FindAll();
                [L("CS.cc.dwrap(CS.Centrifuge, $1, 'centrifuge')")] public static new Centrifuge Wrap(string name);
                [L("CS.cc.dc($0, 'setSpeed', $1)")] public void SetSpeed(double rpm);
                [L("CS.cc.dnumber($0, 'getSpeed')")] public double GetSpeed();
                [L("CS.cc.dnumber($0, 'getTargetSpeed')")] public double GetTargetSpeed();
                [L("CS.cc.dnumber($0, 'getVibration')")] public double GetVibration();
                [L("CS.cc.dbool($0, 'isCrashed')")] public bool IsCrashed();
                [L("CS.cc.dokPair($0, 'repair')")] public (bool Ok, string Reason) Repair();
            }
        """;

    private static final String CC_EVENTS = """
            public sealed class Event {
                private Event();
                [L("CS.cc.pull(false, nil)")] public static Event Pull();
                [L("CS.cc.pull(false, $1)")] public static Event Pull(string filter);
                [L("CS.cc.pull(true, nil)")] public static Event PullRaw();
                [L("CS.cc.pull(true, $1)")] public static Event PullRaw(string filter);
                public string Name { [L("CS.cc.fld($0, 'name')")] get; }
                public object[] Values { [L("CS.cc.fld($0, 'values')")] get; }
                public string Ch { [L("CS.cc.fld($0, 'ch')")] get; }
                public int Key { [L("CS.cc.fld($0, 'key')")] get; }
                public bool Held { [L("CS.cc.fld($0, 'held')")] get; }
                public string Text { [L("CS.cc.fld($0, 'text')")] get; }
                public int Button { [L("CS.cc.fld($0, 'button')")] get; }
                public int X { [L("CS.cc.fld($0, 'x')")] get; }
                public int Y { [L("CS.cc.fld($0, 'y')")] get; }
                public int Direction { [L("CS.cc.fld($0, 'direction')")] get; }
                public string Side { [L("CS.cc.fld($0, 'side')")] get; }
                public int Id { [L("CS.cc.fld($0, 'id')")] get; }
                public int Sender { [L("CS.cc.fld($0, 'sender')")] get; }
                public object Message { [L("CS.cc.fld($0, 'message')")] get; }
                public string Protocol { [L("CS.cc.fld($0, 'protocol')")] get; }
                public int Channel { [L("CS.cc.fld($0, 'channel')")] get; }
                public int ReplyChannel { [L("CS.cc.fld($0, 'replyChannel')")] get; }
                public double? Distance { [L("CS.cc.fld($0, 'distance')")] get; }
                public bool Success { [L("CS.cc.fld($0, 'success')")] get; }
                public string Reason { [L("CS.cc.fld($0, 'reason')")] get; }
                public long Fuel { [L("CS.cc.fld($0, 'fuel')")] get; }
                public Collision Result { [L("CS.cc.fld($0, 'result')")] get; }
                public string Player { [L("CS.cc.fld($0, 'player')")] get; }
                public bool Wearing { [L("CS.cc.fld($0, 'wearing')")] get; }
                public double Damage { [L("CS.cc.fld($0, 'damage')")] get; }
                public int Made { [L("CS.cc.fld($0, 'made')")] get; }
                [L("(CS.cc.fld($0, 'name') == $1)")] public bool Is(string name);
                [L("CS.cc.eventString($0)")] public override string ToString();
            }
        }
        """;

    static final String CC = String.join("", CC_APIS, CC_DEVICES, CC_UNLEASHED, CC_POWER, CC_EVENTS);
}
