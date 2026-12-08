// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

final class JavaStubsLang {
    private JavaStubsLang() {
    }

    static final String SOURCE = """
        package java.lang;

        public class Object {
            public Object();
            @L("J.equals($0, $1)") public boolean equals(Object o);
            @L("J.hashCode($0)") public int hashCode();
            @L("J.toString($0)") public String toString();
            @L("J.getClass($0)") public final Class<?> getClass();
            @L("nil") public final void notify();
            @L("nil") public final void notifyAll();
            @L("J.wait()") public final void wait() throws InterruptedException;
            @L("J.wait()") @N("wait1") public final void wait(long ms) throws InterruptedException;
            protected Object clone() throws CloneNotSupportedException;
        }

        public interface Comparable<T> {
            @L("J.compareTo($0, $1)") int compareTo(T o);
        }

        public interface CharSequence {
            @L("J.cs_length($0)") int length();
            @L("J.cs_charAt($0, $1)") char charAt(int index);
            @L("J.toString($0)") String toString();
            @L("(J.cs_length($0) == 0)") default boolean isEmpty();
            @L("J.cs_sub($0, $1, $2)") CharSequence subSequence(int start, int end);
            @L("J.String.chars(J.tostr($0))") default java.util.stream.IntStream chars();
        }

        public interface Runnable {
            void run();
        }

        public interface AutoCloseable {
            void close() throws Exception;
        }

        public interface Cloneable {
        }

        public interface Iterable<T> {
            java.util.Iterator<T> iterator();
            @L("J.forEach($0, $1)") default void forEach(java.util.function.Consumer<? super T> action);
            @L("J.spliter($0)") default java.util.Spliterator<T> spliterator();
        }

        public interface Appendable {
        }

        @D @R("J.String")
        public final class String implements CharSequence, Comparable<String>, java.io.Serializable {
            @L("J.String.CASE_INSENSITIVE_ORDER") public static final java.util.Comparator<String> CASE_INSENSITIVE_ORDER;
            @L("''") public String();
            @L("J.String.ofString($1)") public String(String s);
            @L("J.String.ofChars($1)") public String(char[] chars);
            @L("J.String.ofChars3($1, $2, $3)") public String(char[] chars, int offset, int count);
            @L("J.String.ofBuilder($1)") public String(StringBuilder sb);
            @L("#$0") public int length();
            @L("J.charAt($0, $1)") public char charAt(int index);
            @L("(#$0 == 0)") public boolean isEmpty();
            public boolean isBlank();
            public String substring(int begin);
            @N("substring2") public String substring(int begin, int end);
            @N("substring2") public CharSequence subSequence(int begin, int end);
            @N("indexOfChar") public int indexOf(int ch);
            @N("indexOfChar2") public int indexOf(int ch, int from);
            public int indexOf(String s);
            @N("indexOf2") public int indexOf(String s, int from);
            @N("lastIndexOfChar") public int lastIndexOf(int ch);
            @N("lastIndexOfChar2") public int lastIndexOf(int ch, int from);
            public int lastIndexOf(String s);
            @N("lastIndexOf2") public int lastIndexOf(String s, int from);
            public boolean contains(CharSequence s);
            public boolean startsWith(String prefix);
            @N("startsWith2") public boolean startsWith(String prefix, int offset);
            public boolean endsWith(String suffix);
            @L("($0 == J.tostrOrNil($1))") public boolean equals(Object o);
            public boolean equalsIgnoreCase(String s);
            public boolean contentEquals(CharSequence s);
            public int compareTo(String s);
            public int compareToIgnoreCase(String s);
            @L("J.String.hashCode($0)") public int hashCode();
            @L("string.upper($0)") public String toUpperCase();
            @L("string.lower($0)") public String toLowerCase();
            @L("string.upper($0)") @N("toUpperCase") public String toUpperCase(java.util.Locale l);
            @L("string.lower($0)") @N("toLowerCase") public String toLowerCase(java.util.Locale l);
            public String trim();
            public String strip();
            public String stripLeading();
            public String stripTrailing();
            @N("replaceChar") public String replace(char a, char b);
            public String replace(CharSequence a, CharSequence b);
            public String replaceAll(String regex, String repl);
            public String replaceFirst(String regex, String repl);
            public boolean matches(String regex);
            public String[] split(String regex);
            @N("split2") public String[] split(String regex, int limit);
            @N("join") public static String join(CharSequence delim, CharSequence... parts);
            @N("joinIterable") public static String join(CharSequence delim, Iterable<? extends CharSequence> parts);
            @L("J.tostr($1)") public static String valueOf(Object o);
            @L("J.chr($1)") public static String valueOf(char c);
            @L("tostring($1)") public static String valueOf(int i);
            @L("J.ltostr($1)") public static String valueOf(long l);
            @L("J.dtostr($1)") public static String valueOf(double d);
            @L("J.ftostr($1)") public static String valueOf(float f);
            @L("tostring($1)") public static String valueOf(boolean b);
            @L("J.String.ofChars($1)") public static String valueOf(char[] chars);
            @L("J.String.ofChars3($1, $2, $3)") public static String valueOf(char[] chars, int offset, int count);
            @L("J.String.ofChars($1)") public static String copyValueOf(char[] chars);
            @L("J.format($1, $2)") public static String format(String fmt, Object... args);
            @L("J.format($2, $3)") public static String format(java.util.Locale l, String fmt, Object... args);
            @L("J.format($0, $1)") public String formatted(Object... args);
            public char[] toCharArray();
            public java.util.stream.IntStream chars();
            @L("string.rep($0, J.checkCount($1))") public String repeat(int n);
            @L("($0 .. $1)") public String concat(String s);
            @L("$0") public String intern();
            @L("$0") public String toString();
            public java.util.stream.Stream<String> lines();
            public int codePointAt(int i);
            public byte[] getBytes();
            public String indent(int n);
            public boolean regionMatches(int toffset, String other, int ooffset, int len);
            @N("regionMatches5") public boolean regionMatches(boolean ignoreCase, int toffset, String other, int ooffset, int len);
            @L("$0") public String describeConstable();
            public String translateEscapes();
            public String stripIndent();
            public void getChars(int srcBegin, int srcEnd, char[] dst, int dstBegin);
        }

        @R("J.StringBuilder")
        public final class StringBuilder implements CharSequence, Comparable<StringBuilder>, Appendable {
            @L("J.StringBuilder.new()") public StringBuilder();
            @L("J.StringBuilder.new()") public StringBuilder(int capacity);
            @L("J.StringBuilder.newStr($1)") public StringBuilder(String s);
            @L("J.StringBuilder.newStr(J.tostr($1))") public StringBuilder(CharSequence s);
            @L("$0:append(J.tostr($1))") public StringBuilder append(Object o);
            @L("$0:append(J.tostr($1))") public StringBuilder append(String s);
            @L("$0:append(J.tostr($1))") public StringBuilder append(CharSequence s);
            @L("$0:append(J.String.ofChars($1))") public StringBuilder append(char[] s);
            @L("$0:append(J.String.ofChars3($1, $2, $3))") public StringBuilder append(char[] s, int offset, int len);
            @L("$0:append(J.chr($1))") public StringBuilder append(char c);
            @L("$0:append(tostring($1))") public StringBuilder append(int i);
            @L("$0:append(J.ltostr($1))") public StringBuilder append(long l);
            @L("$0:append(J.dtostr($1))") public StringBuilder append(double d);
            @L("$0:append(J.ftostr($1))") public StringBuilder append(float f);
            @L("$0:append(tostring($1))") public StringBuilder append(boolean b);
            @L("$0:append(J.cs_sub($1, $2, $3))") public StringBuilder append(CharSequence s, int start, int end);
            @L("$0:insert($1, J.tostr($2))") public StringBuilder insert(int at, Object o);
            @L("$0:insert($1, J.tostr($2))") public StringBuilder insert(int at, String s);
            @L("$0:insert($1, J.chr($2))") public StringBuilder insert(int at, char c);
            @L("$0:insert($1, tostring($2))") public StringBuilder insert(int at, int i);
            @L("$0:insert($1, J.ltostr($2))") public StringBuilder insert(int at, long i);
            @L("$0:insert($1, J.dtostr($2))") public StringBuilder insert(int at, double d);
            @L("$0:insert($1, tostring($2))") public StringBuilder insert(int at, boolean b);
            @L("$0:insert($1, J.String.ofChars($2))") public StringBuilder insert(int at, char[] c);
            public String toString();
            public int length();
            public char charAt(int i);
            public StringBuilder reverse();
            public StringBuilder deleteCharAt(int i);
            public StringBuilder delete(int start, int end);
            public void setCharAt(int i, char c);
            public StringBuilder replace(int start, int end, String s);
            public int indexOf(String s);
            @N("indexOf2") public int indexOf(String s, int from);
            public int lastIndexOf(String s);
            public void setLength(int n);
            public boolean isEmpty();
            public String substring(int start);
            @N("substring2") public String substring(int start, int end);
            @N("substring2") public CharSequence subSequence(int start, int end);
            @L("$0:length()") public int capacity();
            @L("nil") public void ensureCapacity(int n);
            @L("nil") public void trimToSize();
            public int compareTo(StringBuilder other);
            public java.util.stream.IntStream chars();
            public void getChars(int srcBegin, int srcEnd, char[] dst, int dstBegin);
        }

        @R("J.StringBuilder")
        public final class StringBuffer implements CharSequence, Comparable<StringBuffer>, Appendable {
            @L("J.StringBuilder.new()") public StringBuffer();
            @L("J.StringBuilder.new()") public StringBuffer(int capacity);
            @L("J.StringBuilder.newStr($1)") public StringBuffer(String s);
            @L("$0:append(J.tostr($1))") public StringBuffer append(Object o);
            @L("$0:append(J.tostr($1))") public StringBuffer append(String s);
            @L("$0:append(J.chr($1))") public StringBuffer append(char c);
            @L("$0:append(tostring($1))") public StringBuffer append(int i);
            @L("$0:append(J.ltostr($1))") public StringBuffer append(long l);
            @L("$0:append(J.dtostr($1))") public StringBuffer append(double d);
            @L("$0:append(tostring($1))") public StringBuffer append(boolean b);
            @L("$0:insert($1, J.tostr($2))") public StringBuffer insert(int at, String s);
            @L("$0:insert($1, J.chr($2))") public StringBuffer insert(int at, char c);
            public String toString();
            public int length();
            public char charAt(int i);
            public StringBuffer reverse();
            public StringBuffer deleteCharAt(int i);
            public StringBuffer delete(int start, int end);
            public void setCharAt(int i, char c);
            public StringBuffer replace(int start, int end, String s);
            public int indexOf(String s);
            public void setLength(int n);
            public boolean isEmpty();
            public String substring(int start);
            @N("substring2") public String substring(int start, int end);
            @N("substring2") public CharSequence subSequence(int start, int end);
            public int compareTo(StringBuffer other);
        }

        public final class Math {
            @L("math.pi") public static final double PI;
            @L("math.exp(1)") public static final double E;
            @L("J.iabs($1)") public static int abs(int a);
            @L("J.labs($1)") public static long abs(long a);
            @L("math.abs($1)") public static double abs(double a);
            @L("math.abs($1)") public static float abs(float a);
            @L("math.max($1, $2)") public static int max(int a, int b);
            @L("J.lmax($1, $2)") public static long max(long a, long b);
            @L("J.dmax($1, $2)") public static double max(double a, double b);
            @L("J.dmax($1, $2)") public static float max(float a, float b);
            @L("math.min($1, $2)") public static int min(int a, int b);
            @L("J.lmin($1, $2)") public static long min(long a, long b);
            @L("J.dmin($1, $2)") public static double min(double a, double b);
            @L("J.dmin($1, $2)") public static float min(float a, float b);
            @L("J.pow($1, $2)") public static double pow(double a, double b);
            @L("J.sqrt($1)") public static double sqrt(double a);
            @L("J.cbrt($1)") public static double cbrt(double a);
            @L("math.floor($1)") public static double floor(double a);
            @L("math.ceil($1)") public static double ceil(double a);
            @L("J.rint($1)") public static double rint(double a);
            @L("J.round($1)") public static long round(double a);
            @L("J.roundf($1)") public static int round(float a);
            @L("math.random()") public static double random();
            @L("math.sin($1)") public static double sin(double a);
            @L("math.cos($1)") public static double cos(double a);
            @L("math.tan($1)") public static double tan(double a);
            @L("math.asin($1)") public static double asin(double a);
            @L("math.acos($1)") public static double acos(double a);
            @L("math.atan($1)") public static double atan(double a);
            @L("math.atan($1, $2)") public static double atan2(double y, double x);
            @L("J.sinh($1)") public static double sinh(double a);
            @L("J.cosh($1)") public static double cosh(double a);
            @L("J.tanh($1)") public static double tanh(double a);
            @L("math.exp($1)") public static double exp(double a);
            @L("J.log($1)") public static double log(double a);
            @L("J.log10($1)") public static double log10(double a);
            @L("J.log1p($1)") public static double log1p(double a);
            @L("(math.exp($1) - 1)") public static double expm1(double a);
            @L("J.hypot($1, $2)") public static double hypot(double a, double b);
            @L("J.ieeeRemainder($1, $2)") public static double IEEEremainder(double a, double b);
            @L("J.signum($1)") public static double signum(double a);
            @L("J.signum($1)") public static float signum(float a);
            @L("($1 * (math.pi / 180))") public static double toRadians(double a);
            @L("($1 * (180 / math.pi))") public static double toDegrees(double a);
            @L("J.floorDiv($1, $2)") public static int floorDiv(int a, int b);
            @L("J.lfloorDiv($1, $2)") public static long floorDiv(long a, long b);
            @L("J.floorMod($1, $2)") public static int floorMod(int a, int b);
            @L("J.lfloorMod($1, $2)") public static long floorMod(long a, long b);
            @L("J.addExact($1, $2)") public static int addExact(int a, int b);
            @L("J.laddExact($1, $2)") public static long addExact(long a, long b);
            @L("J.subtractExact($1, $2)") public static int subtractExact(int a, int b);
            @L("J.lsubtractExact($1, $2)") public static long subtractExact(long a, long b);
            @L("J.multiplyExact($1, $2)") public static int multiplyExact(int a, int b);
            @L("J.lmultiplyExact($1, $2)") public static long multiplyExact(long a, long b);
            @L("J.negateExact($1)") public static int negateExact(int a);
            @L("J.toIntExact($1)") public static int toIntExact(long a);
            @L("J.incrementExact($1)") public static int incrementExact(int a);
            @L("J.decrementExact($1)") public static int decrementExact(int a);
            @L("math.max($2, math.min($3, $1))") public static int clamp(long v, int lo, int hi);
            @L("J.dmax($2, J.dmin($3, $1))") public static double clamp(double v, double lo, double hi);
            @L("J.ulp($1)") public static double ulp(double a);
            @L("J.fma($1, $2, $3)") public static double fma(double a, double b, double c);
        }

        public final class StrictMath {
            @L("J.sqrt($1)") public static double sqrt(double a);
            @L("J.pow($1, $2)") public static double pow(double a, double b);
            @L("math.abs($1)") public static double abs(double a);
            @L("math.floor($1)") public static double floor(double a);
        }

        public abstract class Number implements java.io.Serializable {
            public Number();
            @L("J.intValue($0)") public int intValue();
            @L("J.longValue($0)") public long longValue();
            @L("J.doubleValue($0)") public double doubleValue();
            @L("J.floatValue($0)") public float floatValue();
            @L("J.shortValue($0)") public short shortValue();
            @L("J.byteValue($0)") public byte byteValue();
        }

        @D @R("J.Integer")
        public final class Integer extends Number implements Comparable<Integer> {
            @L("2147483647") public static final int MAX_VALUE;
            @L("-2147483648") public static final int MIN_VALUE;
            @L("32") public static final int SIZE;
            @L("4") public static final int BYTES;
            @L("$1") public Integer(int v);
            @L("J.Integer.parseInt($1, 10)") public Integer(String s);
            @L("J.Integer.parseInt($1, 10)") public static int parseInt(String s);
            @L("J.Integer.parseInt($1, $2)") public static int parseInt(String s, int radix);
            @L("J.Integer.parseInt($1, 10)") public static Integer valueOf(String s);
            @L("J.Integer.parseInt($1, $2)") public static Integer valueOf(String s, int radix);
            @L("$1") public static Integer valueOf(int i);
            @L("J.Integer.decode($1)") public static Integer decode(String s);
            @L("tostring($1)") public static String toString(int i);
            @L("J.Integer.toRadix($1, $2)") public static String toString(int i, int radix);
            @L("J.Integer.toBinaryString($1)") public static String toBinaryString(int i);
            @L("J.Integer.toHexString($1)") public static String toHexString(int i);
            @L("J.Integer.toOctalString($1)") public static String toOctalString(int i);
            @L("J.icompare($1, $2)") public static int compare(int a, int b);
            @L("J.Integer.compareUnsigned($1, $2)") public static int compareUnsigned(int a, int b);
            @L("J.iadd($1, $2)") public static int sum(int a, int b);
            @L("math.max($1, $2)") public static int max(int a, int b);
            @L("math.min($1, $2)") public static int min(int a, int b);
            @L("J.isignum($1)") public static int signum(int i);
            @L("J.Integer.bitCount($1)") public static int bitCount(int i);
            @L("J.Integer.reverse($1)") public static int reverse(int i);
            @L("J.Integer.reverseBytes($1)") public static int reverseBytes(int i);
            @L("J.Integer.highestOneBit($1)") public static int highestOneBit(int i);
            @L("J.Integer.lowestOneBit($1)") public static int lowestOneBit(int i);
            @L("J.Integer.numberOfLeadingZeros($1)") public static int numberOfLeadingZeros(int i);
            @L("J.Integer.numberOfTrailingZeros($1)") public static int numberOfTrailingZeros(int i);
            @L("J.Integer.rotateLeft($1, $2)") public static int rotateLeft(int i, int d);
            @L("J.Integer.rotateRight($1, $2)") public static int rotateRight(int i, int d);
            @L("J.Integer.toUnsignedString($1)") public static String toUnsignedString(int i);
            @L("J.Integer.toUnsignedLong($1)") public static long toUnsignedLong(int i);
            @L("J.Integer.parseUnsignedInt($1)") public static int parseUnsignedInt(String s);
            @L("J.Integer.divideUnsigned($1, $2)") public static int divideUnsigned(int a, int b);
            @L("J.Integer.remainderUnsigned($1, $2)") public static int remainderUnsigned(int a, int b);
            @L("$1") public static int hashCode(int i);
            @L("$0") public int intValue();
            @L("$0") public long longValue();
            @L("$0") public double doubleValue();
            @L("$0") public float floatValue();
            @L("J.i2s($0)") public short shortValue();
            @L("J.i2b($0)") public byte byteValue();
            @L("J.icompare($0, $1)") public int compareTo(Integer other);
            @L("($0 == $1)") public boolean equals(Object o);
            @L("$0") public int hashCode();
            @L("tostring($0)") public String toString();
        }

        @R("J.Long")
        public final class Long extends Number implements Comparable<Long> {
            @L("J.LMAX") public static final long MAX_VALUE;
            @L("J.LMIN") public static final long MIN_VALUE;
            @L("64") public static final int SIZE;
            @L("8") public static final int BYTES;
            @L("J.box_long($1)") public Long(long v);
            @L("J.Long.parseLong($1, 10)") public static long parseLong(String s);
            @L("J.Long.parseLong($1, $2)") public static long parseLong(String s, int radix);
            @L("J.box_long(J.Long.parseLong($1, 10))") public static Long valueOf(String s);
            @L("J.box_long($1)") public static Long valueOf(long l);
            @L("J.ltostr($1)") public static String toString(long l);
            @L("J.Long.toRadix($1, $2)") public static String toString(long l, int radix);
            @L("J.Long.toBinaryString($1)") public static String toBinaryString(long l);
            @L("J.Long.toHexString($1)") public static String toHexString(long l);
            @L("J.int64.tounsigned($1)") public static String toUnsignedString(long l);
            @L("J.Long.compareUnsigned($1, $2)") public static int compareUnsigned(long a, long b);
            @L("J.Long.divideUnsigned($1, $2)") public static long divideUnsigned(long a, long b);
            @L("J.Long.remainderUnsigned($1, $2)") public static long remainderUnsigned(long a, long b);
            @L("J.Long.toOctalString($1)") public static String toOctalString(long l);
            @L("J.lcompare($1, $2)") public static int compare(long a, long b);
            @L("J.ladd($1, $2)") public static long sum(long a, long b);
            @L("J.lmax($1, $2)") public static long max(long a, long b);
            @L("J.lmin($1, $2)") public static long min(long a, long b);
            @L("J.lsignum($1)") public static int signum(long l);
            @L("J.Long.bitCount($1)") public static int bitCount(long l);
            @L("J.Long.numberOfTrailingZeros($1)") public static int numberOfTrailingZeros(long l);
            @L("J.Long.numberOfLeadingZeros($1)") public static int numberOfLeadingZeros(long l);
            @L("J.Long.hashOf($1)") public static int hashCode(long l);
            @L("J.Long.highestOneBit($1)") public static long highestOneBit(long l);
            @L("J.Long.lowestOneBit($1)") public static long lowestOneBit(long l);
            @L("J.l2i($0.v)") public int intValue();
            @L("$0.v") public long longValue();
            @L("J.l2d($0.v)") public double doubleValue();
            @L("J.fround(J.l2d($0.v))") public float floatValue();
            public int compareTo(Long other);
            public boolean equals(Object o);
            public int hashCode();
            public String toString();
        }

        @R("J.Double")
        public final class Double extends Number implements Comparable<Double> {
            @L("1.7976931348623157e308") public static final double MAX_VALUE;
            @L("4.9e-324") public static final double MIN_VALUE;
            @L("2.2250738585072014E-308") public static final double MIN_NORMAL;
            @L("(1/0)") public static final double POSITIVE_INFINITY;
            @L("(-1/0)") public static final double NEGATIVE_INFINITY;
            @L("(0/0)") public static final double NaN;
            @L("64") public static final int SIZE;
            @L("8") public static final int BYTES;
            @L("J.box_double($1)") public Double(double v);
            @L("J.Double.parseDouble($1)") public static double parseDouble(String s);
            @L("J.box_double(J.Double.parseDouble($1))") public static Double valueOf(String s);
            @L("J.box_double($1)") public static Double valueOf(double d);
            @L("J.dtostr($1)") public static String toString(double d);
            @L("J.dcompare($1, $2)") public static int compare(double a, double b);
            @L("($1 ~= $1)") public static boolean isNaN(double d);
            @L("J.isInfinite($1)") public static boolean isInfinite(double d);
            @L("J.isFinite($1)") public static boolean isFinite(double d);
            @L("($1 + $2)") public static double sum(double a, double b);
            @L("J.dmax($1, $2)") public static double max(double a, double b);
            @L("J.dmin($1, $2)") public static double min(double a, double b);
            @L("J.Double.hashOf($1)") public static int hashCode(double d);
            @L("J.Double.doubleToLongBits($1)") public static long doubleToLongBits(double d);
            @L("J.Double.doubleToLongBits($1)") public static long doubleToRawLongBits(double d);
            @L("J.Double.longBitsToDouble($1)") public static double longBitsToDouble(long l);
            @L("J.Double.toHexString($1)") public static String toHexString(double d);
            @L("($0.v ~= $0.v)") public boolean isNaN();
            @L("J.isInfinite($0.v)") public boolean isInfinite();
            @L("J.d2i($0.v)") public int intValue();
            @L("J.d2l($0.v)") public long longValue();
            @L("$0.v") public double doubleValue();
            @L("J.fround($0.v)") public float floatValue();
            public int compareTo(Double other);
            public boolean equals(Object o);
            public int hashCode();
            public String toString();
        }

        @R("J.Float")
        public final class Float extends Number implements Comparable<Float> {
            @L("3.4028234663852886e38") public static final float MAX_VALUE;
            @L("1.401298464324817e-45") public static final float MIN_VALUE;
            @L("(1/0)") public static final float POSITIVE_INFINITY;
            @L("(-1/0)") public static final float NEGATIVE_INFINITY;
            @L("(0/0)") public static final float NaN;
            @L("J.box_float($1)") public Float(float v);
            @L("J.fround(J.Double.parseDouble($1))") public static float parseFloat(String s);
            @L("J.box_float(J.fround(J.Double.parseDouble($1)))") public static Float valueOf(String s);
            @L("J.box_float($1)") public static Float valueOf(float f);
            @L("J.ftostr($1)") public static String toString(float f);
            @L("J.dcompare($1, $2)") public static int compare(float a, float b);
            @L("($1 ~= $1)") public static boolean isNaN(float f);
            @L("J.isInfinite($1)") public static boolean isInfinite(float f);
            @L("J.isFinite($1)") public static boolean isFinite(float d);
            @L("J.fround($1 + $2)") public static float sum(float a, float b);
            @L("J.dmax($1, $2)") public static float max(float a, float b);
            @L("J.dmin($1, $2)") public static float min(float a, float b);
            @L("J.Float.floatToIntBits($1)") public static int floatToIntBits(float f);
            @L("J.Float.intBitsToFloat($1)") public static float intBitsToFloat(int i);
            @L("J.Float.hashOf($1)") public static int hashCode(float f);
            @L("($0.v ~= $0.v)") public boolean isNaN();
            @L("J.d2i($0.v)") public int intValue();
            @L("J.d2l($0.v)") public long longValue();
            @L("$0.v") public double doubleValue();
            @L("$0.v") public float floatValue();
            public int compareTo(Float other);
            public boolean equals(Object o);
            public int hashCode();
            public String toString();
        }

        @R("J.Short")
        public final class Short extends Number implements Comparable<Short> {
            @L("32767") public static final short MAX_VALUE;
            @L("-32768") public static final short MIN_VALUE;
            @L("J.i2s(J.Integer.parseInt($1, 10))") public static short parseShort(String s);
            @L("J.box_short(J.i2s(J.Integer.parseInt($1, 10)))") public static Short valueOf(String s);
            @L("J.box_short($1)") public static Short valueOf(short s);
            @L("tostring($1)") public static String toString(short s);
            @L("($1 - $2)") public static int compare(short a, short b);
            @L("$1") public static int hashCode(short s);
            @L("J.Short.toUnsignedInt($1)") public static int toUnsignedInt(short s);
            @L("$0.v") public int intValue();
            @L("$0.v") public long longValue();
            @L("$0.v") public double doubleValue();
            @L("$0.v") public short shortValue();
            public int compareTo(Short other);
            public boolean equals(Object o);
            public int hashCode();
            public String toString();
        }

        @R("J.Byte")
        public final class Byte extends Number implements Comparable<Byte> {
            @L("127") public static final byte MAX_VALUE;
            @L("-128") public static final byte MIN_VALUE;
            @L("J.Byte.parseByte($1, 10)") public static byte parseByte(String s);
            @L("J.Byte.parseByte($1, $2)") public static byte parseByte(String s, int radix);
            @L("J.box_byte(J.Byte.parseByte($1, 10))") public static Byte valueOf(String s);
            @L("J.box_byte($1)") public static Byte valueOf(byte b);
            @L("tostring($1)") public static String toString(byte b);
            @L("($1 - $2)") public static int compare(byte a, byte b);
            @L("$1") public static int hashCode(byte b);
            @L("($1 % 256)") public static int toUnsignedInt(byte b);
            @L("$0.v") public int intValue();
            @L("$0.v") public long longValue();
            @L("$0.v") public double doubleValue();
            @L("$0.v") public byte byteValue();
            public int compareTo(Byte other);
            public boolean equals(Object o);
            public int hashCode();
            public String toString();
        }

        @R("J.Character")
        public final class Character implements Comparable<Character>, java.io.Serializable {
            @L("0") public static final char MIN_VALUE;
            @L("65535") public static final char MAX_VALUE;
            @L("2") public static final int MIN_RADIX;
            @L("36") public static final int MAX_RADIX;
            @L("J.box_char($1)") public Character(char c);
            @L("J.Character.isDigit($1)") public static boolean isDigit(char c);
            @L("J.Character.isDigit($1)") public static boolean isDigit(int c);
            @L("J.Character.isLetter($1)") public static boolean isLetter(char c);
            @L("J.Character.isLetter($1)") public static boolean isLetter(int c);
            @L("J.Character.isLetterOrDigit($1)") public static boolean isLetterOrDigit(char c);
            @L("J.Character.isLetterOrDigit($1)") public static boolean isLetterOrDigit(int c);
            @L("J.Character.isLetter($1)") public static boolean isAlphabetic(int c);
            @L("J.Character.isUpperCase($1)") public static boolean isUpperCase(char c);
            @L("J.Character.isUpperCase($1)") public static boolean isUpperCase(int c);
            @L("J.Character.isLowerCase($1)") public static boolean isLowerCase(char c);
            @L("J.Character.isLowerCase($1)") public static boolean isLowerCase(int c);
            @L("J.Character.isWhitespace($1)") public static boolean isWhitespace(char c);
            @L("J.Character.isWhitespace($1)") public static boolean isWhitespace(int c);
            @L("J.Character.isSpaceChar($1)") public static boolean isSpaceChar(char c);
            @L("J.Character.toUpperCase($1)") public static char toUpperCase(char c);
            @L("J.Character.toUpperCase($1)") public static int toUpperCase(int c);
            @L("J.Character.toLowerCase($1)") public static char toLowerCase(char c);
            @L("J.Character.toLowerCase($1)") public static int toLowerCase(int c);
            @L("J.Character.getNumericValue($1)") public static int getNumericValue(char c);
            @L("J.Character.getNumericValue($1)") public static int getNumericValue(int c);
            @L("J.Character.digit($1, $2)") public static int digit(char c, int radix);
            @L("J.Character.digit($1, $2)") public static int digit(int c, int radix);
            @L("J.Character.forDigit($1, $2)") public static char forDigit(int d, int radix);
            @L("J.box_char($1)") public static Character valueOf(char c);
            @L("J.chr($1)") public static String toString(char c);
            @L("J.chr($1)") public static String toString(int c);
            @L("($1 - $2)") public static int compare(char a, char b);
            @L("$1") public static int hashCode(char c);
            @L("J.Character.toChars($1)") public static char[] toChars(int c);
            @L("J.Character.isDefined($1)") public static boolean isDefined(char c);
            @L("J.Character.reverseBytes($1)") public static char reverseBytes(char c);
            @L("$0.v") public char charValue();
            public int compareTo(Character other);
            public boolean equals(Object o);
            public int hashCode();
            public String toString();
        }

        @D @R("J.Boolean")
        public final class Boolean implements Comparable<Boolean>, java.io.Serializable {
            @L("true") public static final Boolean TRUE;
            @L("false") public static final Boolean FALSE;
            @L("$1") public Boolean(boolean b);
            @L("J.Boolean.parseBoolean($1)") public static boolean parseBoolean(String s);
            @L("J.Boolean.parseBoolean($1)") public static Boolean valueOf(String s);
            @L("$1") public static Boolean valueOf(boolean b);
            @L("tostring($1)") public static String toString(boolean b);
            @L("J.Boolean.compare($1, $2)") public static int compare(boolean a, boolean b);
            @L("($1 and $2)") public static boolean logicalAnd(boolean a, boolean b);
            @L("($1 or $2)") public static boolean logicalOr(boolean a, boolean b);
            @L("($1 ~= $2)") public static boolean logicalXor(boolean a, boolean b);
            @L("($1 and 1231 or 1237)") public static int hashCode(boolean b);
            @L("$0") public boolean booleanValue();
            @L("J.Boolean.compare($0, $1)") public int compareTo(Boolean other);
            @L("($0 == $1)") public boolean equals(Object o);
            @L("($0 and 1231 or 1237)") public int hashCode();
            @L("tostring($0)") public String toString();
        }

        @R("J.Void")
        public final class Void {
        }

        public final class System {
            @L("J.out") public static final java.io.PrintStream out;
            @L("J.err") public static final java.io.PrintStream err;
            @L("J.stdin") public static final java.io.InputStream in;
            @L("J.currentTimeMillis()") public static long currentTimeMillis();
            @L("J.nanoTime()") public static long nanoTime();
            @L("J.exit($1)") public static void exit(int status);
            @L("J.arraycopy($1, $2, $3, $4, $5)") public static void arraycopy(Object src, int srcPos, Object dest, int destPos, int length);
            @L("'\\\\n'") public static String lineSeparator();
            @L("J.identityHashCode($1)") public static int identityHashCode(Object o);
            @L("J.getProperty($1)") public static String getProperty(String key);
            @L("nil") public static String getenv(String key);
            @L("nil") public static void gc();
        }

        public final class Class<T> {
            @L("J.Class.getName($0)") public String getName();
            @L("J.Class.getSimpleName($0)") public String getSimpleName();
            @L("J.Class.getName($0)") public String getTypeName();
            @L("J.Class.toString($0)") public String toString();
            @L("J.Class.isInstance($0, $1)") public boolean isInstance(Object o);
            @L("J.Class.cast($0, $1)") public T cast(Object o);
            @L("J.Class.getSuperclass($0)") public Class<? super T> getSuperclass();
            @L("J.Class.isInterface($0)") public boolean isInterface();
            @L("J.Class.isEnum($0)") public boolean isEnum();
            @L("J.Class.isArray($0)") public boolean isArray();
            @L("J.Class.isRecord($0)") public boolean isRecord();
            @L("J.Class.getEnumConstants($0)") public T[] getEnumConstants();
            @L("J.Class.getName($0)") public String getCanonicalName();
            @L("J.Class.hashCode($0)") public int hashCode();
        }

        public class Throwable implements java.io.Serializable {
            @N("init") public Throwable();
            @N("initMsg") public Throwable(String message);
            @N("initMsgCause") public Throwable(String message, Throwable cause);
            @N("initCause") public Throwable(Throwable cause);
            public String getMessage();
            public String getLocalizedMessage();
            public Throwable getCause();
            @N("setCause") public Throwable initCause(Throwable cause);
            public String toString();
            public void printStackTrace();
            public StackTraceElement[] getStackTrace();
            public void setStackTrace(StackTraceElement[] trace);
            public void addSuppressed(Throwable t);
            public Throwable[] getSuppressed();
            public Throwable fillInStackTrace();
        }

        public final class StackTraceElement {
            public String getMethodName();
            public String getClassName();
            public int getLineNumber();
            public String getFileName();
            public String toString();
        }

        public class Exception extends Throwable {
            @N("init") public Exception();
            @N("initMsg") public Exception(String message);
            @N("initMsgCause") public Exception(String message, Throwable cause);
            @N("initCause") public Exception(Throwable cause);
        }
        public class RuntimeException extends Exception {
            @N("init") public RuntimeException();
            @N("initMsg") public RuntimeException(String message);
            @N("initMsgCause") public RuntimeException(String message, Throwable cause);
            @N("initCause") public RuntimeException(Throwable cause);
        }
        public class Error extends Throwable {
            @N("init") public Error();
            @N("initMsg") public Error(String message);
            @N("initMsgCause") public Error(String message, Throwable cause);
            @N("initCause") public Error(Throwable cause);
        }
        public class ArithmeticException extends RuntimeException {
            @N("init") public ArithmeticException();
            @N("initMsg") public ArithmeticException(String message);
        }
        public class IndexOutOfBoundsException extends RuntimeException {
            @N("init") public IndexOutOfBoundsException();
            @N("initMsg") public IndexOutOfBoundsException(String message);
            @N("initIndex") public IndexOutOfBoundsException(int index);
        }
        public class ArrayIndexOutOfBoundsException extends IndexOutOfBoundsException {
            @N("init") public ArrayIndexOutOfBoundsException();
            @N("initMsg") public ArrayIndexOutOfBoundsException(String message);
            @N("initIndex") public ArrayIndexOutOfBoundsException(int index);
        }
        public class StringIndexOutOfBoundsException extends IndexOutOfBoundsException {
            @N("init") public StringIndexOutOfBoundsException();
            @N("initMsg") public StringIndexOutOfBoundsException(String message);
            @N("initIndex") public StringIndexOutOfBoundsException(int index);
        }
        public class NullPointerException extends RuntimeException {
            @N("init") public NullPointerException();
            @N("initMsg") public NullPointerException(String message);
        }
        public class ClassCastException extends RuntimeException {
            @N("init") public ClassCastException();
            @N("initMsg") public ClassCastException(String message);
        }
        public class IllegalArgumentException extends RuntimeException {
            @N("init") public IllegalArgumentException();
            @N("initMsg") public IllegalArgumentException(String message);
            @N("initMsgCause") public IllegalArgumentException(String message, Throwable cause);
            @N("initCause") public IllegalArgumentException(Throwable cause);
        }
        public class IllegalStateException extends RuntimeException {
            @N("init") public IllegalStateException();
            @N("initMsg") public IllegalStateException(String message);
            @N("initMsgCause") public IllegalStateException(String message, Throwable cause);
            @N("initCause") public IllegalStateException(Throwable cause);
        }
        public class NumberFormatException extends IllegalArgumentException {
            @N("init") public NumberFormatException();
            @N("initMsg") public NumberFormatException(String message);
        }
        public class UnsupportedOperationException extends RuntimeException {
            @N("init") public UnsupportedOperationException();
            @N("initMsg") public UnsupportedOperationException(String message);
        }
        public class ArrayStoreException extends RuntimeException {
            @N("init") public ArrayStoreException();
            @N("initMsg") public ArrayStoreException(String message);
        }
        public class NegativeArraySizeException extends RuntimeException {
            @N("init") public NegativeArraySizeException();
            @N("initMsg") public NegativeArraySizeException(String message);
        }
        public class CloneNotSupportedException extends Exception {
            @N("init") public CloneNotSupportedException();
            @N("initMsg") public CloneNotSupportedException(String message);
        }
        public class InterruptedException extends Exception {
            @N("init") public InterruptedException();
            @N("initMsg") public InterruptedException(String message);
        }
        public class ReflectiveOperationException extends Exception {
            @N("init") public ReflectiveOperationException();
            @N("initMsg") public ReflectiveOperationException(String message);
        }
        public class ClassNotFoundException extends ReflectiveOperationException {
            @N("init") public ClassNotFoundException();
            @N("initMsg") public ClassNotFoundException(String message);
        }
        public class SecurityException extends RuntimeException {
            @N("init") public SecurityException();
            @N("initMsg") public SecurityException(String message);
        }
        public class StackOverflowError extends VirtualMachineError {
            @N("init") public StackOverflowError();
            @N("initMsg") public StackOverflowError(String message);
        }
        public class VirtualMachineError extends Error {
            @N("init") public VirtualMachineError();
            @N("initMsg") public VirtualMachineError(String message);
        }
        public class OutOfMemoryError extends VirtualMachineError {
            @N("init") public OutOfMemoryError();
            @N("initMsg") public OutOfMemoryError(String message);
        }
        public class AssertionError extends Error {
            @N("init") public AssertionError();
            @N("initObj") public AssertionError(Object detail);
            @N("initMsgCause") public AssertionError(String message, Throwable cause);
        }
        public class ExceptionInInitializerError extends Error {
            @N("init") public ExceptionInInitializerError();
            @N("initMsg") public ExceptionInInitializerError(String message);
        }

        public abstract class Enum<E extends Enum<E>> implements Comparable<E>, java.io.Serializable {
            @L("$0.__name") public final String name();
            @L("$0.__ordinal") public final int ordinal();
            public String toString();
            @L("($0.__ordinal - $1.__ordinal)") public final int compareTo(E other);
            @L("rawequal($0, $1)") public final boolean equals(Object o);
            @L("J.identityHashCode($0)") public final int hashCode();
            @L("J.Class.ofEnum($0)") public final Class<E> getDeclaringClass();
            @L("J.enumValueOf($1, $2)") public static <T extends Enum<T>> T valueOf(Class<T> cls, String name);
        }

        public abstract class Record {
            protected Record();
            public abstract boolean equals(Object o);
            public abstract int hashCode();
            public abstract String toString();
        }

        public class Thread implements Runnable {
            @N("init") public Thread();
            @N("initRunnable") public Thread(Runnable task);
            @N("initRunnableName") public Thread(Runnable task, String name);
            @N("initName") public Thread(String name);
            public void start();
            public void run();
            public void join() throws InterruptedException;
            @N("join1") public void join(long ms) throws InterruptedException;
            public String getName();
            public void setName(String name);
            public boolean isAlive();
            public void interrupt();
            public boolean isInterrupted();
            public void setDaemon(boolean daemon);
            public boolean isDaemon();
            public long getId();
            public long threadId();
            public void setPriority(int p);
            public int getPriority();
            @L("J.Thread.sleep($1)") public static void sleep(long ms) throws InterruptedException;
            @L("J.Thread.sleep($1)") public static void sleep(long ms, int nanos) throws InterruptedException;
            @L("J.Thread.currentThread()") public static Thread currentThread();
            @L("J.Thread.yield()") public static void yield();
            @L("J.Thread.interrupted()") public static boolean interrupted();
            @L("J.Thread.onSpinWait()") public static void onSpinWait();
            @L("J.Thread.ofVirtual()") public static Builder ofVirtual();
            @L("J.Thread.ofPlatform()") public static Builder ofPlatform();
            @L("J.Thread.startVirtualThread($1)") public static Thread startVirtualThread(Runnable task);
            public interface Builder {
                @L("J.Thread.builderStart($0, $1)") Thread start(Runnable task);
                @L("J.Thread.builderUnstarted($0, $1)") Thread unstarted(Runnable task);
                @L("$0") Builder name(String name);
            }
        }

        public class ThreadLocal<T> {
            public ThreadLocal();
            public T get();
            public void set(T value);
            @L("J.ThreadLocal.withInitial($1)") public static <S> ThreadLocal<S> withInitial(java.util.function.Supplier<? extends S> supplier);
        }

        public interface Override {}
        public interface FunctionalInterface {}
        public interface SuppressWarnings {}
        public interface Deprecated {}
        public interface SafeVarargs {}

        public final class Process {}
        """;
}
