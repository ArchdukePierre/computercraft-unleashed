// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

final class CsStubs {
    private CsStubs() {
    }

    static final String SYSTEM = """
        namespace System {
            [R("CS.Object")]
            public class Object {
                public Object();
                [L("CS.ToString($0)")] public virtual string ToString();
                [L("CS.Equals($0, $1)")] public virtual bool Equals(object obj);
                [L("CS.GetHashCode($0)")] public virtual int GetHashCode();
                [L("CS.GetType($0)")] public Type GetType();
                [L("rawequal($1, $2)")] public static bool ReferenceEquals(object a, object b);
                [L("CS.Equals2($1, $2)")] public static bool Equals(object a, object b);
                [L("CS.MemberwiseClone($0)")] protected object MemberwiseClone();
            }
            public class ValueType { }
            public abstract class Enum : IComparable {
                [L("CS.EnumHasFlag($0, $1)")] public bool HasFlag(Enum flag);
                [L("CS.EnumGetValues(typeof(TEnum))")] public static TEnum[] GetValues<TEnum>();
                [L("CS.EnumGetNames(typeof(TEnum))")] public static string[] GetNames<TEnum>();
                [L("CS.EnumGetName(typeof(TEnum), $1)")] public static string GetName<TEnum>(TEnum value);
                [L("CS.EnumParse(typeof(TEnum), $1, false)")] public static TEnum Parse<TEnum>(string value);
                [L("CS.EnumParse(typeof(TEnum), $1, $2)")] public static TEnum Parse<TEnum>(string value, bool ignoreCase);
                [L("CS.EnumTryParse(typeof(TEnum), $1, $2)")] public static bool TryParse<TEnum>(string value, out TEnum result);
                [L("CS.EnumIsDefined(typeof(TEnum), $1)")] public static bool IsDefined<TEnum>(TEnum value);
                [L("CS.EnumCompare($0, $1)")] public int CompareTo(object other);
                [L("CS.EnumGetValuesT($1)")] public static Array GetValues(Type enumType);
                [L("CS.EnumGetNames($1)")] public static string[] GetNames(Type enumType);
                [L("CS.EnumIsDefined($1, $2)")] public static bool IsDefined(Type enumType, object value);
                [L("CS.EnumGetName($1, $2)")] public static string GetName(Type enumType, object value);
                [L("CS.boxEnum(CS.EnumParse($1, $2, false), $1.cls)")] public static object Parse(Type enumType, string value);
                [L("CS.boxEnum(CS.EnumParse($1, $2, $3), $1.cls)")] public static object Parse(Type enumType, string value, bool ignoreCase);
                [L("CS.fmtValue(CS.boxEnum($0, $E), $1, nil)")] public string ToString(string format);
            }
            public interface IComparable { int CompareTo(object obj); }
            public interface IComparable<in T> { int CompareTo(T other); }
            public interface IEquatable<T> { bool Equals(T other); }
            public interface IDisposable { void Dispose(); }
            public interface ICloneable { object Clone(); }
            public interface IFormattable { string ToString(string format, IFormatProvider provider); }
            public interface IFormatProvider { }

            [R("CS.String")] [D]
            public sealed class String : IComparable, IComparable<string>, IEquatable<string>, System.Collections.Generic.IEnumerable<char> {
                [L("''")] public static readonly string Empty;
                [L("CS.String.rep($1, $2)")] public String(char c, int count);
                [L("CS.String.fromChars($1)")] public String(char[] value);
                [L("CS.String.fromChars3($1, $2, $3)")] public String(char[] value, int start, int length);
                [L("#$0")] public int Length { get; }
                [L("CS.String.charAt($0, $1)")] public char this[int index] { get; }
                public string Substring(int start);
                [N("Substring2")] public string Substring(int start, int length);
                [N("IndexOfChar")] public int IndexOf(char c);
                [N("IndexOfChar2")] public int IndexOf(char c, int start);
                public int IndexOf(string s);
                [N("IndexOf2")] public int IndexOf(string s, int start);
                [N("IndexOfCmp")] public int IndexOf(string s, StringComparison cmp);
                [N("LastIndexOfChar")] public int LastIndexOf(char c);
                public int LastIndexOf(string s);
                public int IndexOfAny(char[] chars);
                [N("ContainsChar")] public bool Contains(char c);
                public bool Contains(string s);
                [N("ContainsCmp")] public bool Contains(string s, StringComparison cmp);
                public bool StartsWith(string s);
                [N("StartsWithChar")] public bool StartsWith(char c);
                [N("StartsWithCmp")] public bool StartsWith(string s, StringComparison cmp);
                public bool EndsWith(string s);
                [N("EndsWithChar")] public bool EndsWith(char c);
                [N("EndsWithCmp")] public bool EndsWith(string s, StringComparison cmp);
                public string ToUpper();
                public string ToLower();
                [N("ToUpper")] public string ToUpperInvariant();
                [N("ToLower")] public string ToLowerInvariant();
                public string Trim();
                [N("TrimChars")] public string Trim(params char[] chars);
                public string TrimStart();
                [N("TrimStartChars")] public string TrimStart(params char[] chars);
                public string TrimEnd();
                [N("TrimEndChars")] public string TrimEnd(params char[] chars);
                public string Replace(string a, string b);
                [N("ReplaceChar")] public string Replace(char a, char b);
                [N("SplitChars")] public string[] Split(params char[] separators);
                [N("SplitCharOpt")] public string[] Split(char separator, StringSplitOptions options);
                [N("SplitCharCount")] public string[] Split(char separator, int count);
                [N("SplitCharsOpt")] public string[] Split(char[] separators, StringSplitOptions options);
                [N("SplitString")] public string[] Split(string separator);
                [N("SplitStringOpt")] public string[] Split(string separator, StringSplitOptions options);
                [N("SplitStringsOpt")] public string[] Split(string[] separators, StringSplitOptions options);
                public string PadLeft(int width);
                [N("PadLeftChar")] public string PadLeft(int width, char c);
                public string PadRight(int width);
                [N("PadRightChar")] public string PadRight(int width, char c);
                public string Insert(int index, string value);
                public string Remove(int start);
                [N("Remove2")] public string Remove(int start, int count);
                public char[] ToCharArray();
                [L("($0 == $1)")] public bool Equals(string other);
                [L("CS.String.equalsCmp($0, $1, $2)")] public bool Equals(string other, StringComparison cmp);
                [L("CS.String.equalsObj($0, $1)")] public override bool Equals(object other);
                [L("CS.String.hash($0)")] public override int GetHashCode();
                [L("$0")] public override string ToString();
                public int CompareTo(string other);
                [L("CS.String.Compare($1, $2)")] public static int Compare(string a, string b);
                [L("CS.String.CompareIgnore($1, $2, $3)")] public static int Compare(string a, string b, bool ignoreCase);
                [L("CS.String.CompareCmp($1, $2, $3)")] public static int Compare(string a, string b, StringComparison cmp);
                [L("CS.String.CompareOrdinal($1, $2)")] public static int CompareOrdinal(string a, string b);
                [L("($1 == $2)")] public static bool Equals(string a, string b);
                [L("CS.String.equals3($1, $2, $3)")] public static bool Equals(string a, string b, StringComparison cmp);
                [L("CS.String.isNullOrEmpty($1)")] public static bool IsNullOrEmpty(string s);
                [L("CS.String.isNullOrWhiteSpace($1)")] public static bool IsNullOrWhiteSpace(string s);
                [L("CS.String.join($1, $2)")] public static string Join(string separator, params string[] values);
                [L("CS.String.join($1, $2)")] public static string Join(string separator, params object[] values);
                [L("CS.String.joinEnum($1, $2, $K1)")] public static string Join<T>(string separator, System.Collections.Generic.IEnumerable<T> values);
                [L("CS.String.join(CS.chr($1), $2)")] public static string Join(char separator, params string[] values);
                [L("CS.String.joinEnum(CS.chr($1), $2, $K1)")] public static string Join<T>(char separator, System.Collections.Generic.IEnumerable<T> values);
                [L("CS.String.concat($1)")] public static string Concat(params object[] values);
                [L("CS.String.concat($1)")] public static string Concat(params string[] values);
                [L("CS.String.concatEnum($1, $K1)")] public static string Concat<T>(System.Collections.Generic.IEnumerable<T> values);
                [L("CS.format($1, $2)")] public static string Format(string format, params object[] args);
                [L("CS.String.iter($0)")] public System.Collections.Generic.IEnumerator<char> GetEnumerator();
            }
            [R("CS.StringComparer")]
            public abstract class StringComparer : System.Collections.Generic.IComparer<string>, System.Collections.Generic.IEqualityComparer<string> {
                [L("CS.StringComparer.Ordinal")] public static StringComparer Ordinal { get; }
                [L("CS.StringComparer.OrdinalIgnoreCase")] public static StringComparer OrdinalIgnoreCase { get; }
                [L("CS.StringComparer.CurrentCulture")] public static StringComparer CurrentCulture { get; }
                [L("CS.StringComparer.CurrentCultureIgnoreCase")] public static StringComparer CurrentCultureIgnoreCase { get; }
                [L("CS.StringComparer.CurrentCulture")] public static StringComparer InvariantCulture { get; }
                [L("CS.StringComparer.CurrentCultureIgnoreCase")] public static StringComparer InvariantCultureIgnoreCase { get; }
                public int Compare(string x, string y);
                public bool Equals(string x, string y);
                public int GetHashCode(string obj);
            }
            public enum StringComparison { CurrentCulture, CurrentCultureIgnoreCase, InvariantCulture, InvariantCultureIgnoreCase, Ordinal, OrdinalIgnoreCase }
            [Flags] public enum StringSplitOptions { None = 0, RemoveEmptyEntries = 1, TrimEntries = 2 }
            public enum MidpointRounding { ToEven, AwayFromZero, ToZero, ToNegativeInfinity, ToPositiveInfinity }
            public enum DayOfWeek { Sunday, Monday, Tuesday, Wednesday, Thursday, Friday, Saturday }
            public enum ConsoleColor { Black, DarkBlue, DarkGreen, DarkCyan, DarkRed, DarkMagenta, DarkYellow, Gray, DarkGray, Blue, Green, Cyan, Red, Magenta, Yellow, White }
            public sealed class FlagsAttribute { }
            public sealed class ObsoleteAttribute { }
            public sealed class SerializableAttribute { }

            [R("CS.Char")] [D]
            public struct Char : IComparable, IComparable<char>, IEquatable<char> {
                [L("0")] public const char MinValue;
                [L("65535")] public const char MaxValue;
                [L("CS.Char.IsDigit($1)")] public static bool IsDigit(char c);
                [L("CS.Char.IsLetter($1)")] public static bool IsLetter(char c);
                [L("CS.Char.IsLetterOrDigit($1)")] public static bool IsLetterOrDigit(char c);
                [L("CS.Char.IsUpper($1)")] public static bool IsUpper(char c);
                [L("CS.Char.IsLower($1)")] public static bool IsLower(char c);
                [L("CS.Char.IsWhiteSpace($1)")] public static bool IsWhiteSpace(char c);
                [L("CS.Char.IsPunctuation($1)")] public static bool IsPunctuation(char c);
                [L("CS.Char.IsSymbol($1)")] public static bool IsSymbol(char c);
                [L("CS.Char.IsControl($1)")] public static bool IsControl(char c);
                [L("CS.Char.IsSeparator($1)")] public static bool IsSeparator(char c);
                [L("CS.Char.IsAscii($1)")] public static bool IsAscii(char c);
                [L("CS.Char.IsAsciiDigit($1)")] public static bool IsAsciiDigit(char c);
                [L("CS.Char.IsAsciiLetter($1)")] public static bool IsAsciiLetter(char c);
                [L("CS.Char.IsNumber($1)")] public static bool IsNumber(char c);
                [L("CS.Char.ToUpper($1)")] public static char ToUpper(char c);
                [L("CS.Char.ToLower($1)")] public static char ToLower(char c);
                [L("CS.Char.ToUpper($1)")] public static char ToUpperInvariant(char c);
                [L("CS.Char.ToLower($1)")] public static char ToLowerInvariant(char c);
                [L("CS.Char.GetNumericValue($1)")] public static double GetNumericValue(char c);
                [L("CS.Char.Parse($1)")] public static char Parse(string s);
                [L("CS.Char.TryParse($1, $2)")] public static bool TryParse(string s, out char result);
                [L("CS.chr($0)")] public override string ToString();
                [L("CS.chr($1)")] public static string ToString(char c);
                [L("CS.icompare($0, $1)")] public int CompareTo(char other);
                [L("($0 == $1)")] public bool Equals(char other);
                [L("$0")] public override int GetHashCode();
            }

            [R("CS.Boolean")] [D]
            public struct Boolean : IComparable, IComparable<bool>, IEquatable<bool> {
                [L("'True'")] public static readonly string TrueString;
                [L("'False'")] public static readonly string FalseString;
                [L("CS.Boolean.Parse($1)")] public static bool Parse(string s);
                [L("CS.Boolean.TryParse($1, $2)")] public static bool TryParse(string s, out bool result);
                [L("($0 and 'True' or 'False')")] public override string ToString();
                [L("CS.Boolean.CompareTo($0, $1)")] public int CompareTo(bool other);
                [L("($0 == $1)")] public bool Equals(bool other);
                [L("($0 and 1 or 0)")] public override int GetHashCode();
            }

            [R("CS.Int32")] [D]
            public struct Int32 : IComparable, IComparable<int>, IEquatable<int>, IFormattable {
                [L("2147483647")] public const int MaxValue;
                [L("-2147483648")] public const int MinValue;
                [L("CS.Int32.Parse($1)")] public static int Parse(string s);
                [L("CS.Int32.TryParse($1, $2)")] public static bool TryParse(string s, out int result);
                [L("CS.Int32.ParseStyle($1, $2)")] public static int Parse(string s, System.Globalization.NumberStyles style);
                [L("CS.Int32.Parse($1)")] public static int Parse(string s, IFormatProvider provider);
                [L("CS.Int32.ParseStyle($1, $2)")] public static int Parse(string s, System.Globalization.NumberStyles style, IFormatProvider provider);
                [L("CS.Int32.TryParse($1, $4)")] public static bool TryParse(string s, System.Globalization.NumberStyles style, IFormatProvider provider, out int result);
                [L("CS.itostr($0)")] public override string ToString();
                [L("CS.fmtInt($0, $1)")] public string ToString(string format);
                [L("CS.fmtInt($0, $1)")] public string ToString(string format, IFormatProvider provider);
                [L("CS.icompare($0, $1)")] public int CompareTo(int other);
                [L("($0 == $1)")] public bool Equals(int other);
                [L("$0")] public override int GetHashCode();
                [L("CS.Int32.Abs($1)")] public static int Abs(int v);
                [L("CS.imax($1, $2)")] public static int Max(int a, int b);
                [L("CS.imin($1, $2)")] public static int Min(int a, int b);
                [L("CS.Int32.IsPow2($1)")] public static bool IsPow2(int v);
                [L("CS.Int32.PopCount($1)")] public static int PopCount(int v);
                [L("CS.Int32.Sign($1)")] public static int Sign(int v);
                [L("(($1) % 2 == 0)")] public static bool IsEvenInteger(int v);
                [L("(($1) % 2 ~= 0)")] public static bool IsOddInteger(int v);
            }
            [R("CS.Int64")] [D]
            public struct Int64 : IComparable, IComparable<long>, IEquatable<long>, IFormattable {
                [L("CS.int64.MAX")] public const long MaxValue;
                [L("CS.int64.MIN")] public const long MinValue;
                [L("CS.Int64.Parse($1)")] public static long Parse(string s);
                [L("CS.Int64.TryParse($1, $2)")] public static bool TryParse(string s, out long result);
                [L("CS.ltostr($0)")] public override string ToString();
                [L("CS.fmtLong($0, $1)")] public string ToString(string format);
                [L("CS.lcompare($0, $1)")] public int CompareTo(long other);
                [L("CS.leq($0, $1)")] public bool Equals(long other);
                [L("CS.Int64.hash($0)")] public override int GetHashCode();
            }
            [R("CS.Int16")] [D]
            public struct Int16 : IComparable, IComparable<short>, IEquatable<short>, IFormattable {
                [L("32767")] public const short MaxValue;
                [L("-32768")] public const short MinValue;
                [L("CS.Int16.Parse($1)")] public static short Parse(string s);
                [L("CS.Int16.TryParse($1, $2)")] public static bool TryParse(string s, out short result);
                [L("CS.itostr($0)")] public override string ToString();
                [L("CS.fmtInt($0, $1, 16)")] public string ToString(string format);
                [L("CS.icompare($0, $1)")] public int CompareTo(short other);
                [L("($0 == $1)")] public bool Equals(short other);
            }
            [R("CS.Byte")] [D]
            public struct Byte : IComparable, IComparable<byte>, IEquatable<byte>, IFormattable {
                [L("255")] public const byte MaxValue;
                [L("0")] public const byte MinValue;
                [L("CS.Byte.Parse($1)")] public static byte Parse(string s);
                [L("CS.Byte.TryParse($1, $2)")] public static bool TryParse(string s, out byte result);
                [L("CS.itostr($0)")] public override string ToString();
                [L("CS.fmtInt($0, $1)")] public string ToString(string format);
                [L("CS.icompare($0, $1)")] public int CompareTo(byte other);
                [L("($0 == $1)")] public bool Equals(byte other);
            }
            [R("CS.SByte")] [D]
            public struct SByte : IComparable, IComparable<sbyte>, IFormattable {
                [L("127")] public const sbyte MaxValue;
                [L("-128")] public const sbyte MinValue;
                [L("CS.SByte.Parse($1)")] public static sbyte Parse(string s);
                [L("CS.itostr($0)")] public override string ToString();
                [L("CS.fmtInt($0, $1, 8)")] public string ToString(string format);
                [L("CS.icompare($0, $1)")] public int CompareTo(sbyte other);
            }
            [R("CS.UInt16")] [D]
            public struct UInt16 : IComparable, IComparable<ushort>, IFormattable {
                [L("65535")] public const ushort MaxValue;
                [L("0")] public const ushort MinValue;
                [L("CS.UInt16.Parse($1)")] public static ushort Parse(string s);
                [L("CS.itostr($0)")] public override string ToString();
                [L("CS.fmtInt($0, $1)")] public string ToString(string format);
                [L("CS.icompare($0, $1)")] public int CompareTo(ushort other);
            }
            [R("CS.UInt32")] [D]
            public struct UInt32 : IComparable, IComparable<uint>, IEquatable<uint>, IFormattable {
                [L("4294967295")] public const uint MaxValue;
                [L("0")] public const uint MinValue;
                [L("CS.UInt32.Parse($1)")] public static uint Parse(string s);
                [L("CS.UInt32.TryParse($1, $2)")] public static bool TryParse(string s, out uint result);
                [L("CS.itostr($0)")] public override string ToString();
                [L("CS.fmtInt($0, $1)")] public string ToString(string format);
                [L("CS.icompare($0, $1)")] public int CompareTo(uint other);
                [L("($0 == $1)")] public bool Equals(uint other);
            }
            [R("CS.UInt64")] [D]
            public struct UInt64 : IComparable, IComparable<ulong>, IEquatable<ulong>, IFormattable {
                [L("CS.ULONG_MAX")] public const ulong MaxValue;
                [L("0")] public const ulong MinValue;
                [L("CS.UInt64.Parse($1)")] public static ulong Parse(string s);
                [L("CS.ultostr($0)")] public override string ToString();
                [L("CS.fmtULong($0, $1)")] public string ToString(string format);
                [L("CS.ulcompare($0, $1)")] public int CompareTo(ulong other);
                [L("CS.leq($0, $1)")] public bool Equals(ulong other);
            }
            [R("CS.Double")] [D]
            public struct Double : IComparable, IComparable<double>, IEquatable<double>, IFormattable {
                [L("1.7976931348623157e308")] public const double MaxValue;
                [L("-1.7976931348623157e308")] public const double MinValue;
                [L("4.9406564584124654e-324")] public const double Epsilon;
                [L("(0/0)")] public const double NaN;
                [L("(1/0)")] public const double PositiveInfinity;
                [L("(-1/0)")] public const double NegativeInfinity;
                [L("CS.Double.Parse($1)")] public static double Parse(string s);
                [L("CS.Double.TryParse($1, $2)")] public static bool TryParse(string s, out double result);
                [L("CS.Double.ParseProvider($1)")] public static double Parse(string s, IFormatProvider provider);
                [L("CS.Double.Parse($1)")] public static double Parse(string s, System.Globalization.NumberStyles style, IFormatProvider provider);
                [L("CS.Double.TryParse($1, $4)")] public static bool TryParse(string s, System.Globalization.NumberStyles style, IFormatProvider provider, out double result);
                [L("CS.Double.TryParse($1, $3)")] public static bool TryParse(string s, IFormatProvider provider, out double result);
                [L("(($1) ~= ($1))")] public static bool IsNaN(double d);
                [L("CS.Double.IsInfinity($1)")] public static bool IsInfinity(double d);
                [L("(($1) == 1/0)")] public static bool IsPositiveInfinity(double d);
                [L("(($1) == -1/0)")] public static bool IsNegativeInfinity(double d);
                [L("CS.Double.IsFinite($1)")] public static bool IsFinite(double d);
                [L("CS.Double.IsInteger($1)")] public static bool IsInteger(double d);
                [L("CS.dtostr($0)")] public override string ToString();
                [L("CS.fmtDouble($0, $1)")] public string ToString(string format);
                [L("CS.fmtDouble($0, $1)")] public string ToString(string format, IFormatProvider provider);
                [L("CS.dtostr($0)")] public string ToString(IFormatProvider provider);
                [L("CS.dcompare($0, $1)")] public int CompareTo(double other);
                [L("CS.deq($0, $1)")] public bool Equals(double other);
                [L("CS.Double.hash($0)")] public override int GetHashCode();
            }
            [R("CS.Single")] [D]
            public struct Single : IComparable, IComparable<float>, IEquatable<float>, IFormattable {
                [L("3.4028234663852886e38")] public const float MaxValue;
                [L("-3.4028234663852886e38")] public const float MinValue;
                [L("1.4012984643248171e-45")] public const float Epsilon;
                [L("(0/0)")] public const float NaN;
                [L("(1/0)")] public const float PositiveInfinity;
                [L("(-1/0)")] public const float NegativeInfinity;
                [L("CS.Single.Parse($1)")] public static float Parse(string s);
                [L("CS.Single.TryParse($1, $2)")] public static bool TryParse(string s, out float result);
                [L("(($1) ~= ($1))")] public static bool IsNaN(float d);
                [L("CS.Double.IsInfinity($1)")] public static bool IsInfinity(float d);
                [L("CS.ftostr($0)")] public override string ToString();
                [L("CS.fmtFloat($0, $1)")] public string ToString(string format);
                [L("CS.dcompare($0, $1)")] public int CompareTo(float other);
                [L("CS.deq($0, $1)")] public bool Equals(float other);
            }
            [R("CS.Decimal")]
            public struct Decimal : IComparable, IComparable<decimal>, IEquatable<decimal>, IFormattable {
                [L("CS.Decimal.MaxValue")] public static readonly decimal MaxValue;
                [L("CS.Decimal.MinValue")] public static readonly decimal MinValue;
                [L("CS.Decimal.Zero")] public static readonly decimal Zero;
                [L("CS.Decimal.One")] public static readonly decimal One;
                [L("CS.Decimal.MinusOne")] public static readonly decimal MinusOne;
                [L("CS.Decimal.Parse($1)")] public static decimal Parse(string s);
                [L("CS.Decimal.TryParse($1, $2)")] public static bool TryParse(string s, out decimal result);
                [L("CS.Decimal.Parse($1)")] public static decimal Parse(string s, IFormatProvider provider);
                [L("CS.Decimal.Round($1, 0)")] public static decimal Round(decimal d);
                [L("CS.Decimal.Round($1, $2)")] public static decimal Round(decimal d, int decimals);
                [L("CS.Decimal.Floor($1)")] public static decimal Floor(decimal d);
                [L("CS.Decimal.Ceiling($1)")] public static decimal Ceiling(decimal d);
                [L("CS.Decimal.Truncate($1)")] public static decimal Truncate(decimal d);
                [L("CS.Decimal.tostr($0)")] public override string ToString();
                [L("CS.fmtDecimal($0, $1)")] public string ToString(string format);
                [L("CS.Decimal.CompareTo($0, $1)")] public int CompareTo(decimal other);
                [L("CS.Decimal.Equals($0, $1)")] public bool Equals(decimal other);
                [L("CS.Decimal.hash($0)")] public override int GetHashCode();
            }
            public struct IntPtr { }

            public struct Nullable<T> where T : struct {
                [L("($0 ~= nil)")] public bool HasValue { get; }
                [L("CS.nullableValue($0)")] public T Value { get; }
                [L("CS.nullableOr($0, $1)")] public T GetValueOrDefault(T defaultValue);
                [L("CS.nullableOr($0, $D)")] public T GetValueOrDefault();
            }

            [R("CS.Math")]
            public static class Math {
                [L("math.pi")] public const double PI;
                [L("math.exp(1)")] public const double E;
                [L("(2 * math.pi)")] public const double Tau;
                [L("CS.Math.iabs($1)")] public static int Abs(int v);
                [L("CS.Math.labs($1)")] public static long Abs(long v);
                [L("math.abs($1)")] public static double Abs(double v);
                [L("math.abs($1)")] public static float Abs(float v);
                [L("CS.Decimal.Abs($1)")] public static decimal Abs(decimal v);
                [L("CS.Math.iabs($1)")] public static short Abs(short v);
                [L("CS.imax($1, $2)")] public static int Max(int a, int b);
                [L("CS.lmax($1, $2)")] public static long Max(long a, long b);
                [L("CS.dmax($1, $2)")] public static double Max(double a, double b);
                [L("CS.dmax($1, $2)")] public static float Max(float a, float b);
                [L("CS.Decimal.Max($1, $2)")] public static decimal Max(decimal a, decimal b);
                [L("CS.imax($1, $2)")] public static uint Max(uint a, uint b);
                [L("CS.imax($1, $2)")] public static byte Max(byte a, byte b);
                [L("CS.imin($1, $2)")] public static int Min(int a, int b);
                [L("CS.lmin($1, $2)")] public static long Min(long a, long b);
                [L("CS.dmin($1, $2)")] public static double Min(double a, double b);
                [L("CS.dmin($1, $2)")] public static float Min(float a, float b);
                [L("CS.Decimal.Min($1, $2)")] public static decimal Min(decimal a, decimal b);
                [L("CS.imin($1, $2)")] public static uint Min(uint a, uint b);
                [L("CS.imin($1, $2)")] public static byte Min(byte a, byte b);
                [L("CS.Math.Pow($1, $2)")] public static double Pow(double x, double y);
                [L("CS.Math.Sqrt($1)")] public static double Sqrt(double x);
                [L("CS.Math.Cbrt($1)")] public static double Cbrt(double x);
                [L("math.floor($1)")] public static double Floor(double x);
                [L("math.ceil($1)")] public static double Ceiling(double x);
                [L("CS.Decimal.Floor($1)")] public static decimal Floor(decimal x);
                [L("CS.Decimal.Ceiling($1)")] public static decimal Ceiling(decimal x);
                [L("CS.Math.Round($1)")] public static double Round(double x);
                [L("CS.Math.RoundDigits($1, $2)")] public static double Round(double x, int digits);
                [L("CS.Math.RoundMode($1, $2)")] public static double Round(double x, MidpointRounding mode);
                [L("CS.Math.RoundDigitsMode($1, $2, $3)")] public static double Round(double x, int digits, MidpointRounding mode);
                [L("CS.Decimal.Round($1, 0)")] public static decimal Round(decimal x);
                [L("CS.Decimal.Round($1, $2)")] public static decimal Round(decimal x, int digits);
                [L("CS.Decimal.RoundMode($1, $2, $3)")] public static decimal Round(decimal x, int digits, MidpointRounding mode);
                [L("CS.Math.Truncate($1)")] public static double Truncate(double x);
                [L("CS.Decimal.Truncate($1)")] public static decimal Truncate(decimal x);
                [L("CS.Math.Sign($1)")] public static int Sign(double x);
                [L("CS.Math.Sign($1)")] public static int Sign(int x);
                [L("CS.Math.lsign($1)")] public static int Sign(long x);
                [L("CS.Decimal.Sign($1)")] public static int Sign(decimal x);
                [L("math.sin($1)")] public static double Sin(double x);
                [L("math.cos($1)")] public static double Cos(double x);
                [L("math.tan($1)")] public static double Tan(double x);
                [L("math.asin($1)")] public static double Asin(double x);
                [L("math.acos($1)")] public static double Acos(double x);
                [L("math.atan($1)")] public static double Atan(double x);
                [L("math.atan2($1, $2)")] public static double Atan2(double y, double x);
                [L("CS.Math.Sinh($1)")] public static double Sinh(double x);
                [L("CS.Math.Cosh($1)")] public static double Cosh(double x);
                [L("CS.Math.Tanh($1)")] public static double Tanh(double x);
                [L("math.exp($1)")] public static double Exp(double x);
                [L("CS.Math.Log($1)")] public static double Log(double x);
                [L("CS.Math.LogBase($1, $2)")] public static double Log(double x, double b);
                [L("CS.Math.Log10($1)")] public static double Log10(double x);
                [L("CS.Math.Log2($1)")] public static double Log2(double x);
                [L("CS.Math.iclamp($1, $2, $3)")] public static int Clamp(int v, int lo, int hi);
                [L("CS.Math.dclamp($1, $2, $3)")] public static double Clamp(double v, double lo, double hi);
                [L("CS.Math.lclamp($1, $2, $3)")] public static long Clamp(long v, long lo, long hi);
                [L("CS.Math.BigMul($1, $2)")] public static long BigMul(int a, int b);
                [L("CS.Math.DivRem($1, $2)")] public static (int Quotient, int Remainder) DivRem(int a, int b);
                [L("CS.Math.DivRemOut($1, $2, $3)")] public static int DivRem(int a, int b, out int result);
                [L("CS.Math.Hypot($1, $2)")] public static double Hypot(double x, double y);
                [L("CS.Math.IEEERemainder($1, $2)")] public static double IEEERemainder(double x, double y);
            }

            [R("CS.Console")]
            public static class Console {
                [L("CS.Console.WriteLine0()")] public static void WriteLine();
                [L("CS.Console.WriteLineS($1)")] public static void WriteLine(string value);
                [L("CS.Console.WriteLineS(CS.itostr($1))")] public static void WriteLine(int value);
                [L("CS.Console.WriteLineS(CS.itostr($1))")] public static void WriteLine(uint value);
                [L("CS.Console.WriteLineS(CS.ltostr($1))")] public static void WriteLine(long value);
                [L("CS.Console.WriteLineS(CS.ultostr($1))")] public static void WriteLine(ulong value);
                [L("CS.Console.WriteLineS(CS.dtostr($1))")] public static void WriteLine(double value);
                [L("CS.Console.WriteLineS(CS.ftostr($1))")] public static void WriteLine(float value);
                [L("CS.Console.WriteLineS(CS.Decimal.tostr($1))")] public static void WriteLine(decimal value);
                [L("CS.Console.WriteLineS(($1) and 'True' or 'False')")] public static void WriteLine(bool value);
                [L("CS.Console.WriteLineS(CS.chr($1))")] public static void WriteLine(char value);
                [L("CS.Console.WriteLineS(CS.String.fromChars($1))")] public static void WriteLine(char[] value);
                [L("CS.Console.WriteLineS(CS.str($1))")] public static void WriteLine(object value);
                [L("CS.Console.WriteLineS(CS.format($1, $2))")] public static void WriteLine(string format, params object[] args);
                [L("CS.Console.WriteS($1)")] public static void Write(string value);
                [L("CS.Console.WriteS(CS.itostr($1))")] public static void Write(int value);
                [L("CS.Console.WriteS(CS.itostr($1))")] public static void Write(uint value);
                [L("CS.Console.WriteS(CS.ltostr($1))")] public static void Write(long value);
                [L("CS.Console.WriteS(CS.dtostr($1))")] public static void Write(double value);
                [L("CS.Console.WriteS(CS.ftostr($1))")] public static void Write(float value);
                [L("CS.Console.WriteS(CS.Decimal.tostr($1))")] public static void Write(decimal value);
                [L("CS.Console.WriteS(($1) and 'True' or 'False')")] public static void Write(bool value);
                [L("CS.Console.WriteS(CS.chr($1))")] public static void Write(char value);
                [L("CS.Console.WriteS(CS.String.fromChars($1))")] public static void Write(char[] value);
                [L("CS.Console.WriteS(CS.str($1))")] public static void Write(object value);
                [L("CS.Console.WriteS(CS.format($1, $2))")] public static void Write(string format, params object[] args);
                [L("CS.Console.ReadLine()")] public static string ReadLine();
                [L("CS.Console.Read()")] public static int Read();
                [L("CS.Console.ReadKey()")] public static ConsoleKeyInfo ReadKey();
                [L("CS.Console.ReadKey()")] public static ConsoleKeyInfo ReadKey(bool intercept);
                [L("CS.Console.Clear()")] public static void Clear();
                [L("CS.Console.ResetColor()")] public static void ResetColor();
                [L("CS.Console.SetCursorPosition($1, $2)")] public static void SetCursorPosition(int left, int top);
                [L("CS.Console.Beep()")] public static void Beep();
                public static ConsoleColor ForegroundColor { [L("CS.Console.getFg()")] get; [L("CS.Console.setFg($1)")] set; }
                public static ConsoleColor BackgroundColor { [L("CS.Console.getBg()")] get; [L("CS.Console.setBg($1)")] set; }
                public static int CursorLeft { [L("CS.Console.getLeft()")] get; [L("CS.Console.setLeft($1)")] set; }
                public static int CursorTop { [L("CS.Console.getTop()")] get; [L("CS.Console.setTop($1)")] set; }
                public static bool CursorVisible { [L("CS.Console.getCursorVisible()")] get; [L("CS.Console.setCursorVisible($1)")] set; }
                public static int WindowWidth { [L("CS.Console.width()")] get; }
                public static int WindowHeight { [L("CS.Console.height()")] get; }
                public static int BufferWidth { [L("CS.Console.width()")] get; }
                public static int BufferHeight { [L("CS.Console.height()")] get; }
                public static string Title { [L("''")] get; [L("nil")] set; }
                public static bool KeyAvailable { [L("false")] get; }
                public static System.IO.TextWriter Out { [L("CS.Console.Out")] get; }
                public static System.IO.TextWriter Error { [L("CS.Console.Error")] get; }
                public static System.IO.TextReader In { [L("CS.Console.In")] get; }
            }
            public struct ConsoleKeyInfo {
                [L("$0.KeyChar")] public char KeyChar { get; }
                [L("$0.Key")] public ConsoleKey Key { get; }
            }
            public enum ConsoleKey { Backspace = 8, Tab = 9, Enter = 13, Escape = 27, Spacebar = 32, LeftArrow = 37, UpArrow = 38, RightArrow = 39, DownArrow = 40, A = 65, B, C, D, E, F, G, H, I, J, K, L, M, N, O, P, Q, R, S, T, U, V, W, X, Y, Z }

            [R("CS.Convert")]
            public static class Convert {
                [L("CS.Convert.ToInt32S($1)")] public static int ToInt32(string s);
                [L("CS.Convert.ToInt32D($1)")] public static int ToInt32(double d);
                [L("CS.Convert.ToInt32D($1)")] public static int ToInt32(float d);
                [L("CS.Convert.ToInt32M($1)")] public static int ToInt32(decimal d);
                [L("CS.Convert.ToInt32L($1)")] public static int ToInt32(long d);
                [L("($1)")] public static int ToInt32(char c);
                [L("($1)")] public static int ToInt32(int c);
                [L("(($1) and 1 or 0)")] public static int ToInt32(bool b);
                [L("CS.Convert.ToInt32O($1)")] public static int ToInt32(object o);
                [L("CS.Convert.ToInt32Base($1, $2)")] public static int ToInt32(string s, int fromBase);
                [L("CS.Convert.ToInt64S($1)")] public static long ToInt64(string s);
                [L("CS.Convert.ToInt64D($1)")] public static long ToInt64(double d);
                [L("($1)")] public static long ToInt64(int i);
                [L("CS.Convert.ToInt64Base($1, $2)")] public static long ToInt64(string s, int fromBase);
                [L("CS.Convert.ToDoubleS($1)")] public static double ToDouble(string s);
                [L("($1)")] public static double ToDouble(int i);
                [L("CS.int64.todouble($1)")] public static double ToDouble(long i);
                [L("($1)")] public static double ToDouble(double i);
                [L("CS.Decimal.todouble($1)")] public static double ToDouble(decimal d);
                [L("CS.Convert.ToDoubleO($1)")] public static double ToDouble(object o);
                [L("CS.Decimal.Parse($1)")] public static decimal ToDecimal(string s);
                [L("CS.Decimal.fromdouble($1)")] public static decimal ToDecimal(double d);
                [L("CS.Decimal.fromint($1)")] public static decimal ToDecimal(int d);
                [L("CS.Convert.ToBooleanS($1)")] public static bool ToBoolean(string s);
                [L("(($1) ~= 0)")] public static bool ToBoolean(int i);
                [L("CS.Convert.ToCharI($1)")] public static char ToChar(int i);
                [L("CS.Convert.ToCharS($1)")] public static char ToChar(string s);
                [L("CS.str($1)")] public static string ToString(object o);
                [L("CS.itostr($1)")] public static string ToString(int i);
                [L("CS.dtostr($1)")] public static string ToString(double d);
                [L("CS.Convert.ToStringBase($1, $2)")] public static string ToString(int value, int toBase);
                [L("CS.Convert.ToStringBaseL($1, $2)")] public static string ToString(long value, int toBase);
                [L("CS.Convert.ToByteI($1)")] public static byte ToByte(int i);
                [L("CS.Convert.ToByteS($1)")] public static byte ToByte(string s);
                [L("CS.Convert.ToHexString($1)")] public static string ToHexString(byte[] b);
            }

            public class Exception : System.Runtime.Serialization.ISerializable {
                [N("init")] public Exception();
                [N("initMsg")] public Exception(string message);
                [N("initMsgInner")] public Exception(string message, Exception inner);
                public virtual string Message { [N("get_Message")] get; }
                public Exception InnerException { [N("get_InnerException")] get; }
                public virtual string StackTrace { [N("get_StackTrace")] get; }
                public virtual string Source { [N("get_Source")] get; [N("set_Source")] set; }
                public System.Collections.IDictionary Data { [N("get_Data")] get; }
                public string HelpLink { [N("get_HelpLink")] get; [N("set_HelpLink")] set; }
                public int HResult { [N("get_HResult")] get; [N("set_HResult")] set; }
                public override string ToString();
                public virtual Exception GetBaseException();
            }
            public class SystemException : Exception {
                [N("init")] public SystemException();
                [N("initMsg")] public SystemException(string message);
                [N("initMsgInner")] public SystemException(string message, Exception inner);
            }
            public class ApplicationException : Exception {
                [N("init")] public ApplicationException();
                [N("initMsg")] public ApplicationException(string message);
                [N("initMsgInner")] public ApplicationException(string message, Exception inner);
            }
            public class ArgumentException : SystemException {
                [N("init")] public ArgumentException();
                [N("initMsg")] public ArgumentException(string message);
                [N("initMsgInner")] public ArgumentException(string message, Exception inner);
                [N("initMsgParam")] public ArgumentException(string message, string paramName);
                public virtual string ParamName { [N("get_ParamName")] get; }
                [L("CS.ArgumentException.ThrowIfNullOrEmpty($1)")] public static void ThrowIfNullOrEmpty(string argument);
            }
            public class ArgumentNullException : ArgumentException {
                [N("init")] public ArgumentNullException();
                [N("initParam")] public ArgumentNullException(string paramName);
                [N("initParamMsg")] public ArgumentNullException(string paramName, string message);
                [L("CS.ArgumentNullException.ThrowIfNull($1)")] public static void ThrowIfNull(object argument);
            }
            public class ArgumentOutOfRangeException : ArgumentException {
                [N("init")] public ArgumentOutOfRangeException();
                [N("initParam")] public ArgumentOutOfRangeException(string paramName);
                [N("initParamMsg")] public ArgumentOutOfRangeException(string paramName, string message);
                [N("initParamValueMsg")] public ArgumentOutOfRangeException(string paramName, object actualValue, string message);
                [L("CS.ArgumentOutOfRangeException.ThrowIfNegative($1)")] public static void ThrowIfNegative(int value);
                [L("CS.ArgumentOutOfRangeException.ThrowIfZero($1)")] public static void ThrowIfZero(int value);
                [L("CS.ArgumentOutOfRangeException.ThrowIfNegativeOrZero($1)")] public static void ThrowIfNegativeOrZero(int value);
                [L("CS.ArgumentOutOfRangeException.ThrowIfGreaterThan($1, $2)")] public static void ThrowIfGreaterThan(int value, int other);
                [L("CS.ArgumentOutOfRangeException.ThrowIfLessThan($1, $2)")] public static void ThrowIfLessThan(int value, int other);
            }
            public class InvalidOperationException : SystemException {
                [N("init")] public InvalidOperationException();
                [N("initMsg")] public InvalidOperationException(string message);
                [N("initMsgInner")] public InvalidOperationException(string message, Exception inner);
            }
            public class ObjectDisposedException : InvalidOperationException {
                [N("initMsg")] public ObjectDisposedException(string objectName);
            }
            public class NotImplementedException : SystemException {
                [N("init")] public NotImplementedException();
                [N("initMsg")] public NotImplementedException(string message);
                [N("initMsgInner")] public NotImplementedException(string message, Exception inner);
            }
            public class NotSupportedException : SystemException {
                [N("init")] public NotSupportedException();
                [N("initMsg")] public NotSupportedException(string message);
            }
            public class NullReferenceException : SystemException {
                [N("init")] public NullReferenceException();
                [N("initMsg")] public NullReferenceException(string message);
            }
            public class IndexOutOfRangeException : SystemException {
                [N("init")] public IndexOutOfRangeException();
                [N("initMsg")] public IndexOutOfRangeException(string message);
            }
            public class ArithmeticException : SystemException {
                [N("init")] public ArithmeticException();
                [N("initMsg")] public ArithmeticException(string message);
            }
            public class DivideByZeroException : ArithmeticException {
                [N("init")] public DivideByZeroException();
                [N("initMsg")] public DivideByZeroException(string message);
            }
            public class OverflowException : ArithmeticException {
                [N("init")] public OverflowException();
                [N("initMsg")] public OverflowException(string message);
            }
            public class FormatException : SystemException {
                [N("init")] public FormatException();
                [N("initMsg")] public FormatException(string message);
                [N("initMsgInner")] public FormatException(string message, Exception inner);
            }
            public class InvalidCastException : SystemException {
                [N("init")] public InvalidCastException();
                [N("initMsg")] public InvalidCastException(string message);
            }
            public class TimeoutException : SystemException {
                [N("init")] public TimeoutException();
                [N("initMsg")] public TimeoutException(string message);
            }
            public class StackOverflowException : SystemException {
                [N("initMsg")] public StackOverflowException(string message);
            }
            public class OperationCanceledException : SystemException {
                [N("init")] public OperationCanceledException();
                [N("initMsg")] public OperationCanceledException(string message);
            }
            public class AggregateException : Exception {
                [N("initMsg")] public AggregateException(string message);
            }
            public class OutOfMemoryException : SystemException {
                [N("init")] public OutOfMemoryException();
            }
            public class RankException : SystemException {
                [N("initMsg")] public RankException(string message);
            }
            public class ArrayTypeMismatchException : SystemException {
                [N("init")] public ArrayTypeMismatchException();
            }

            [R("CS.Random")]
            public class Random {
                [N("init")] public Random();
                [N("initSeed")] public Random(int seed);
                public static Random Shared { [L("CS.Random.getShared()")] get; }
                public virtual int Next();
                [N("NextMax")] public virtual int Next(int maxValue);
                [N("NextRange")] public virtual int Next(int minValue, int maxValue);
                public virtual double NextDouble();
                public virtual float NextSingle();
                public virtual long NextInt64();
                [N("NextInt64Max")] public virtual long NextInt64(long maxValue);
                [N("NextInt64Range")] public virtual long NextInt64(long minValue, long maxValue);
                public virtual void NextBytes(byte[] buffer);
                [L("$0:Shuffle($1)")] public void Shuffle<T>(T[] values);
                [L("$0:GetItems($1, $2)")] public T[] GetItems<T>(T[] choices, int length);
            }

            [R("CS.Environment")]
            public static class Environment {
                [L("'\\\\n'")] public static readonly string NewLine;
                [L("CS.Environment.Exit($1)")] public static void Exit(int code);
                public static int TickCount { [L("CS.Environment.TickCount()")] get; }
                public static long TickCount64 { [L("CS.Environment.TickCount()")] get; }
                public static int ProcessorCount { [L("1")] get; }
                public static string MachineName { [L("CS.Environment.MachineName()")] get; }
                public static int ExitCode { [L("CS.Environment.getExitCode()")] get; [L("CS.Environment.setExitCode($1)")] set; }
                public static string[] GetCommandLineArgs() ;
                public static string CurrentDirectory { [L("CS.Environment.CurrentDirectory()")] get; }
            }

            [R("CS.Array")]
            public abstract class Array : System.Collections.IEnumerable, ICloneable {
                [L("($0).n")] public int Length { get; }
                [L("CS.Array.longLength($0)")] public long LongLength { get; }
                [L("CS.Array.rank($0)")] public int Rank { get; }
                [L("CS.Array.GetLength($0, $1)")] public int GetLength(int dimension);
                [L("(CS.Array.GetLength($0, $1) - 1)")] public int GetUpperBound(int dimension);
                [L("0")] public int GetLowerBound(int dimension);
                [L("CS.Array.Clone($0)")] public object Clone();
                [L("CS.Array.CopyTo($0, $1, $2)")] public void CopyTo(Array dest, int index);
                [L("CS.Array.Sort($1, nil)")] public static void Sort<T>(T[] array);
                [L("CS.Array.SortCmp($1, $2)")] public static void Sort<T>(T[] array, Comparison<T> comparison);
                [L("CS.Array.SortComparer($1, $2)")] public static void Sort<T>(T[] array, System.Collections.Generic.IComparer<T> comparer);
                [L("CS.Array.SortRange($1, $2, $3)")] public static void Sort<T>(T[] array, int index, int length);
                [L("CS.Array.SortKeys($1, $2)")] public static void Sort<TKey, TValue>(TKey[] keys, TValue[] items);
                [L("CS.Array.Reverse($1)")] public static void Reverse<T>(T[] array);
                [L("CS.Array.ReverseRange($1, $2, $3)")] public static void Reverse<T>(T[] array, int index, int length);
                [L("CS.Array.IndexOf($1, $2)")] public static int IndexOf<T>(T[] array, T value);
                [L("CS.Array.LastIndexOf($1, $2)")] public static int LastIndexOf<T>(T[] array, T value);
                [L("CS.Array.Fill($1, $2)")] public static void Fill<T>(T[] array, T value);
                [L("CS.Array.Resize($1, $2)")] public static void Resize<T>(ref T[] array, int newSize);
                [L("CS.Array.Copy($1, 0, $2, 0, $3)")] public static void Copy(Array source, Array dest, int length);
                [L("CS.Array.Copy($1, $2, $3, $4, $5)")] public static void Copy(Array source, int sourceIndex, Array dest, int destIndex, int length);
                [L("CS.Array.Clear($1, $2, $3)")] public static void Clear(Array array, int index, int length);
                [L("CS.Array.ClearAll($1)")] public static void Clear(Array array);
                [L("CS.Array.Exists($1, $2)")] public static bool Exists<T>(T[] array, Predicate<T> match);
                [L("CS.Array.Find($1, $2)")] public static T Find<T>(T[] array, Predicate<T> match);
                [L("CS.Array.FindIndex($1, $2)")] public static int FindIndex<T>(T[] array, Predicate<T> match);
                [L("CS.Array.FindLast($1, $2)")] public static T FindLast<T>(T[] array, Predicate<T> match);
                [L("CS.Array.FindAll($1, $2)")] public static T[] FindAll<T>(T[] array, Predicate<T> match);
                [L("CS.Array.TrueForAll($1, $2)")] public static bool TrueForAll<T>(T[] array, Predicate<T> match);
                [L("CS.Array.ConvertAll($1, $2)")] public static TOutput[] ConvertAll<TInput, TOutput>(TInput[] array, Converter<TInput, TOutput> converter);
                [L("CS.Array.ForEach($1, $2)")] public static void ForEach<T>(T[] array, Action<T> action);
                [L("CS.Array.BinarySearch($1, $2)")] public static int BinarySearch<T>(T[] array, T value);
                [L("CS.Array.Empty()")] public static T[] Empty<T>();
                [L("CS.Array.AsReadOnly($1)")] public static System.Collections.Generic.IReadOnlyList<T> AsReadOnly<T>(T[] array);
            }

            public delegate void Action();
            public delegate void Action<in T>(T obj);
            public delegate void Action<in T1, in T2>(T1 a, T2 b);
            public delegate void Action<in T1, in T2, in T3>(T1 a, T2 b, T3 c);
            public delegate void Action<in T1, in T2, in T3, in T4>(T1 a, T2 b, T3 c, T4 d);
            public delegate void Action<in T1, in T2, in T3, in T4, in T5>(T1 a, T2 b, T3 c, T4 d, T5 e);
            public delegate TResult Func<out TResult>();
            public delegate TResult Func<in T, out TResult>(T arg);
            public delegate TResult Func<in T1, in T2, out TResult>(T1 a, T2 b);
            public delegate TResult Func<in T1, in T2, in T3, out TResult>(T1 a, T2 b, T3 c);
            public delegate TResult Func<in T1, in T2, in T3, in T4, out TResult>(T1 a, T2 b, T3 c, T4 d);
            public delegate TResult Func<in T1, in T2, in T3, in T4, in T5, out TResult>(T1 a, T2 b, T3 c, T4 d, T5 e);
            public delegate bool Predicate<in T>(T obj);
            public delegate int Comparison<in T>(T x, T y);
            public delegate TOutput Converter<in TInput, out TOutput>(TInput input);
            public delegate void EventHandler(object sender, EventArgs e);
            public delegate void EventHandler<TEventArgs>(object sender, TEventArgs e);
            public class EventArgs {
                public EventArgs();
                [L("CS.EventArgs.Empty")] public static readonly EventArgs Empty;
            }

            [R("CS.Type")]
            public abstract class Type {
                public string Name { [N("get_Name")] get; }
                public string FullName { [N("get_FullName")] get; }
                public string Namespace { [N("get_Namespace")] get; }
                public Type BaseType { [N("get_BaseType")] get; }
                public bool IsValueType { [N("get_IsValueType")] get; }
                public bool IsArray { [N("get_IsArray")] get; }
                public bool IsEnum { [N("get_IsEnum")] get; }
                public bool IsClass { [N("get_IsClass")] get; }
                public bool IsInterface { [N("get_IsInterface")] get; }
                public bool IsGenericType { [N("get_IsGenericType")] get; }
                public bool IsAssignableFrom(Type other);
                public bool IsInstanceOfType(object o);
                public override string ToString();
            }

            [R("CS.DateTime")]
            public struct DateTime : IComparable<DateTime>, IEquatable<DateTime>, IFormattable {
                [N("init3")] public DateTime(int year, int month, int day);
                [N("init6")] public DateTime(int year, int month, int day, int hour, int minute, int second);
                public static DateTime Now { [L("CS.DateTime.now()")] get; }
                public static DateTime UtcNow { [L("CS.DateTime.now()")] get; }
                public static DateTime Today { [L("CS.DateTime.today()")] get; }
                [L("CS.DateTime.MinValue")] public static readonly DateTime MinValue;
                [L("CS.DateTime.MaxValue")] public static readonly DateTime MaxValue;
                public int Year { [N("get_Year")] get; }
                public int Month { [N("get_Month")] get; }
                public int Day { [N("get_Day")] get; }
                public int Hour { [N("get_Hour")] get; }
                public int Minute { [N("get_Minute")] get; }
                public int Second { [N("get_Second")] get; }
                public int Millisecond { [N("get_Millisecond")] get; }
                public DayOfWeek DayOfWeek { [N("get_DayOfWeek")] get; }
                public int DayOfYear { [N("get_DayOfYear")] get; }
                public long Ticks { [N("get_Ticks")] get; }
                public DateTime Date { [N("get_Date")] get; }
                public TimeSpan TimeOfDay { [N("get_TimeOfDay")] get; }
                public DateTime AddDays(double d);
                public DateTime AddHours(double d);
                public DateTime AddMinutes(double d);
                public DateTime AddSeconds(double d);
                public DateTime AddMilliseconds(double d);
                public DateTime AddMonths(int n);
                public DateTime AddYears(int n);
                public DateTime Add(TimeSpan t);
                [N("SubtractDate")] public TimeSpan Subtract(DateTime other);
                [N("SubtractSpan")] public DateTime Subtract(TimeSpan t);
                public override string ToString();
                [N("ToStringFormat")] public string ToString(string format);
                public string ToShortDateString();
                public string ToShortTimeString();
                public string ToLongDateString();
                public int CompareTo(DateTime other);
                public bool Equals(DateTime other);
                [L("CS.DateTime.IsLeapYear($1)")] public static bool IsLeapYear(int year);
                [L("CS.DateTime.DaysInMonth($1, $2)")] public static int DaysInMonth(int year, int month);
                [L("CS.DateTime.Parse($1)")] public static DateTime Parse(string s);
                public static TimeSpan operator -(DateTime a, DateTime b);
                public static DateTime operator +(DateTime a, TimeSpan b);
                public static bool operator <(DateTime a, DateTime b);
                public static bool operator >(DateTime a, DateTime b);
                public static bool operator <=(DateTime a, DateTime b);
                public static bool operator >=(DateTime a, DateTime b);
                public static bool operator ==(DateTime a, DateTime b);
                public static bool operator !=(DateTime a, DateTime b);
            }
            [R("CS.TimeSpan")]
            public struct TimeSpan : IComparable<TimeSpan>, IEquatable<TimeSpan> {
                [N("init3")] public TimeSpan(int hours, int minutes, int seconds);
                [N("init4")] public TimeSpan(int days, int hours, int minutes, int seconds);
                [N("initTicks")] public TimeSpan(long ticks);
                [L("CS.TimeSpan.Zero")] public static readonly TimeSpan Zero;
                [L("CS.TimeSpan.FromDays($1)")] public static TimeSpan FromDays(double d);
                [L("CS.TimeSpan.FromHours($1)")] public static TimeSpan FromHours(double d);
                [L("CS.TimeSpan.FromMinutes($1)")] public static TimeSpan FromMinutes(double d);
                [L("CS.TimeSpan.FromSeconds($1)")] public static TimeSpan FromSeconds(double d);
                [L("CS.TimeSpan.FromMilliseconds($1)")] public static TimeSpan FromMilliseconds(double d);
                [L("CS.TimeSpan.FromTicks($1)")] public static TimeSpan FromTicks(long t);
                public int Days { [N("get_Days")] get; }
                public int Hours { [N("get_Hours")] get; }
                public int Minutes { [N("get_Minutes")] get; }
                public int Seconds { [N("get_Seconds")] get; }
                public int Milliseconds { [N("get_Milliseconds")] get; }
                public long Ticks { [N("get_Ticks")] get; }
                public double TotalDays { [N("get_TotalDays")] get; }
                public double TotalHours { [N("get_TotalHours")] get; }
                public double TotalMinutes { [N("get_TotalMinutes")] get; }
                public double TotalSeconds { [N("get_TotalSeconds")] get; }
                public double TotalMilliseconds { [N("get_TotalMilliseconds")] get; }
                public TimeSpan Add(TimeSpan t);
                public TimeSpan Subtract(TimeSpan t);
                public TimeSpan Negate();
                public TimeSpan Duration();
                public override string ToString();
                [N("ToStringFormat")] public string ToString(string format);
                public int CompareTo(TimeSpan other);
                public bool Equals(TimeSpan other);
                public static TimeSpan operator +(TimeSpan a, TimeSpan b);
                public static TimeSpan operator -(TimeSpan a, TimeSpan b);
                public static bool operator <(TimeSpan a, TimeSpan b);
                public static bool operator >(TimeSpan a, TimeSpan b);
                public static bool operator <=(TimeSpan a, TimeSpan b);
                public static bool operator >=(TimeSpan a, TimeSpan b);
                public static bool operator ==(TimeSpan a, TimeSpan b);
                public static bool operator !=(TimeSpan a, TimeSpan b);
            }

            public struct Index {
                [N("init")] public Index(int value, bool fromEnd);
                public int Value { [N("get_Value")] get; }
                public bool IsFromEnd { [N("get_IsFromEnd")] get; }
            }
            public struct Range {
                public Index Start { [N("get_Start")] get; }
                public Index End { [N("get_End")] get; }
            }

            public class Lazy<T> {
                [N("init")] public Lazy(Func<T> factory);
                public T Value { [N("get_Value")] get; }
                public bool IsValueCreated { [N("get_IsValueCreated")] get; }
            }

            [R("CS.GC")]
            public static class HashCode {
                [L("CS.hashCombine($*)")] public static int Combine<T1>(T1 v1);
                [L("CS.hashCombine($*)")] public static int Combine<T1, T2>(T1 v1, T2 v2);
                [L("CS.hashCombine($*)")] public static int Combine<T1, T2, T3>(T1 v1, T2 v2, T3 v3);
                [L("CS.hashCombine($*)")] public static int Combine<T1, T2, T3, T4>(T1 v1, T2 v2, T3 v3, T4 v4);
                [L("CS.hashCombine($*)")] public static int Combine<T1, T2, T3, T4, T5>(T1 v1, T2 v2, T3 v3, T4 v4, T5 v5);
                [L("CS.hashCombine($*)")] public static int Combine<T1, T2, T3, T4, T5, T6>(T1 v1, T2 v2, T3 v3, T4 v4, T5 v5, T6 v6);
                [L("CS.hashCombine($*)")] public static int Combine<T1, T2, T3, T4, T5, T6, T7>(T1 v1, T2 v2, T3 v3, T4 v4, T5 v5, T6 v6, T7 v7);
                [L("CS.hashCombine($*)")] public static int Combine<T1, T2, T3, T4, T5, T6, T7, T8>(T1 v1, T2 v2, T3 v3, T4 v4, T5 v5, T6 v6, T7 v7, T8 v8);
            }

            public static class GC {
                [L("nil")] public static void Collect();
                [L("collectgarbage and collectgarbage('count') * 1024 or 0")] public static long GetTotalMemory(bool force);
            }

            [R("CS.BitConverter")]
            public static class BitConverter {
                [L("CS.BitConverter.DoubleToInt64Bits($1)")] public static long DoubleToInt64Bits(double d);
                [L("CS.BitConverter.Int64BitsToDouble($1)")] public static double Int64BitsToDouble(long v);
                [L("true")] public static readonly bool IsLittleEndian;
            }

            [R("CS.Guid")]
            public struct Guid {
                [L("CS.Guid.NewGuid()")] public static Guid NewGuid();
                [L("CS.Guid.Empty")] public static readonly Guid Empty;
                public override string ToString();
            }

            [R("CS.Tuple")]
            public static class Tuple {
                [L("CS.tuple($1, $2)")] public static Tuple<T1, T2> Create<T1, T2>(T1 a, T2 b);
                [L("CS.tuple($1, $2, $3)")] public static Tuple<T1, T2, T3> Create<T1, T2, T3>(T1 a, T2 b, T3 c);
            }
            public class Tuple<T1, T2> {
                [L("CS.tuple($1, $2)")] public Tuple(T1 a, T2 b);
                [L("$0[1]")] public T1 Item1 { get; }
                [L("$0[2]")] public T2 Item2 { get; }
            }
            public class Tuple<T1, T2, T3> {
                [L("CS.tuple($1, $2, $3)")] public Tuple(T1 a, T2 b, T3 c);
                [L("$0[1]")] public T1 Item1 { get; }
                [L("$0[2]")] public T2 Item2 { get; }
                [L("$0[3]")] public T3 Item3 { get; }
            }
        }

        namespace System.Runtime.Serialization {
            public interface ISerializable { }
        }

        namespace System.Globalization {
            public enum NumberStyles { None = 0, Integer = 7, HexNumber = 515, Number = 111, Float = 167, Any = 511, AllowHexSpecifier = 512 }
            public class CultureInfo : System.IFormatProvider {
                [L("nil")] public static readonly CultureInfo InvariantCulture;
                public static CultureInfo CurrentCulture { [L("nil")] get; }
                [L("nil")] public CultureInfo(string name);
            }
        }
        """;
}
