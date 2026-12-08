// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

final class JavaStubsMisc {
    private JavaStubsMisc() {
    }

    static final String SOURCE = """
        package java.io;

        public interface Serializable {
        }

        public interface Closeable extends AutoCloseable {
            void close() throws IOException;
        }

        public interface Flushable {
            void flush() throws IOException;
        }

        public class PrintStream extends OutputStream implements Closeable, Flushable, Appendable {
            @L("J.PrintStream.new()") public PrintStream(OutputStream out);
            @L("$0:println_s('')") public void println();
            @L("$0:println_s(tostring($1))") public void println(boolean b);
            @L("$0:println_s(J.chr($1))") public void println(char c);
            @L("$0:println_s(tostring($1))") public void println(int i);
            @L("$0:println_s(J.ltostr($1))") public void println(long l);
            @L("$0:println_s(J.ftostr($1))") public void println(float f);
            @L("$0:println_s(J.dtostr($1))") public void println(double d);
            @L("$0:println_s(J.String.ofChars($1))") public void println(char[] s);
            @L("$0:println_s($1 or 'null')") public void println(String s);
            @L("$0:println_s(J.tostr($1))") public void println(Object o);
            @L("$0:print_s(tostring($1))") public void print(boolean b);
            @L("$0:print_s(J.chr($1))") public void print(char c);
            @L("$0:print_s(tostring($1))") public void print(int i);
            @L("$0:print_s(J.ltostr($1))") public void print(long l);
            @L("$0:print_s(J.ftostr($1))") public void print(float f);
            @L("$0:print_s(J.dtostr($1))") public void print(double d);
            @L("$0:print_s(J.String.ofChars($1))") public void print(char[] s);
            @L("$0:print_s($1 or 'null')") public void print(String s);
            @L("$0:print_s(J.tostr($1))") public void print(Object o);
            @L("$0:printf($1, $2)") public PrintStream printf(String fmt, Object... args);
            @L("$0:printf($2, $3)") public PrintStream printf(java.util.Locale l, String fmt, Object... args);
            @L("$0:printf($1, $2)") public PrintStream format(String fmt, Object... args);
            @L("$0:print_s(J.tostr($1))") public PrintStream append(CharSequence s);
            @L("$0:print_s(J.chr($1))") public PrintStream append(char c);
            @L("$0:write_b($1)") public void write(int b);
            @L("nil") public void flush();
            @L("nil") public void close();
        }

        public abstract class OutputStream implements Closeable, Flushable {
            public OutputStream();
            @L("nil") public void flush();
            @L("nil") public void close();
        }

        public abstract class InputStream implements Closeable {
            public InputStream();
            @L("J.stdinRead()") public int read() throws IOException;
            @L("0") public int available() throws IOException;
            @L("nil") public void close() throws IOException;
        }

        public abstract class Reader implements Closeable {
            public Reader();
            public int read() throws IOException;
            public void close() throws IOException;
        }

        public class InputStreamReader extends Reader {
            @L("J.BufferedReader.new()") public InputStreamReader(InputStream in);
        }

        public class BufferedReader extends Reader {
            @L("J.BufferedReader.new()") public BufferedReader(Reader in);
            @L("J.BufferedReader.new()") public BufferedReader(Reader in, int size);
            public String readLine() throws IOException;
            public java.util.stream.Stream<String> lines();
            public boolean ready() throws IOException;
            public int read() throws IOException;
            @L("nil") public void close() throws IOException;
        }

        public abstract class Writer implements Closeable, Flushable, Appendable {
            public Writer();
            @L("$0:print_s($1)") public void write(String s) throws IOException;
            @L("$0:print_s(J.chr($1))") @N("writeChar") public void write(int c) throws IOException;
            @L("$0:print_s(J.tostr($1))") public Writer append(CharSequence s) throws IOException;
            @L("nil") public void flush() throws IOException;
            @L("nil") public void close() throws IOException;
        }

        public class OutputStreamWriter extends Writer {
            @L("J.out") public OutputStreamWriter(OutputStream out);
        }

        public class BufferedWriter extends Writer {
            @L("$1") public BufferedWriter(Writer w);
            @L("$1") public BufferedWriter(Writer w, int size);
            @L("$0:print_s('\\\\n')") public void newLine() throws IOException;
        }

        public class PrintWriter extends Writer {
            @L("J.out") public PrintWriter(OutputStream out);
            @L("J.out") public PrintWriter(OutputStream out, boolean autoFlush);
            @L("J.out") public PrintWriter(Writer out);
            @L("J.out") public PrintWriter(Writer out, boolean autoFlush);
            @L("$0:println_s('')") public void println();
            @L("$0:println_s(tostring($1))") public void println(boolean b);
            @L("$0:println_s(J.chr($1))") public void println(char c);
            @L("$0:println_s(tostring($1))") public void println(int i);
            @L("$0:println_s(J.ltostr($1))") public void println(long l);
            @L("$0:println_s(J.dtostr($1))") public void println(double d);
            @L("$0:println_s($1 or 'null')") public void println(String s);
            @L("$0:println_s(J.tostr($1))") public void println(Object o);
            @L("$0:print_s(tostring($1))") public void print(boolean b);
            @L("$0:print_s(J.chr($1))") public void print(char c);
            @L("$0:print_s(tostring($1))") public void print(int i);
            @L("$0:print_s(J.ltostr($1))") public void print(long l);
            @L("$0:print_s(J.dtostr($1))") public void print(double d);
            @L("$0:print_s($1 or 'null')") public void print(String s);
            @L("$0:print_s(J.tostr($1))") public void print(Object o);
            @L("$0:printf($1, $2)") public PrintWriter printf(String fmt, Object... args);
            @L("$0:printf($1, $2)") public PrintWriter format(String fmt, Object... args);
        }

        public class StringWriter extends Writer {
            @L("J.StringWriter.new()") public StringWriter();
            public String toString();
        }

        public class IOException extends Exception {
            @N("init") public IOException();
            @N("initMsg") public IOException(String message);
            @N("initMsgCause") public IOException(String message, Throwable cause);
            @N("initCause") public IOException(Throwable cause);
        }
        public class FileNotFoundException extends IOException {
            @N("init") public FileNotFoundException();
            @N("initMsg") public FileNotFoundException(String message);
        }
        public class EOFException extends IOException {
            @N("init") public EOFException();
            @N("initMsg") public EOFException(String message);
        }
        public class UncheckedIOException extends RuntimeException {
            @N("initMsgCause") public UncheckedIOException(String message, IOException cause);
            @N("initCause") public UncheckedIOException(IOException cause);
        }
        """;

    static final String REGEX = """
        package java.util.regex;

        public interface MatchResult {
            int start();
            @N("startGroup") int start(int group);
            int end();
            @N("endGroup") int end(int group);
            String group();
            @N("groupAt") String group(int group);
            int groupCount();
        }

        public final class Pattern implements java.io.Serializable {
            @L("1") public static final int UNIX_LINES;
            @L("2") public static final int CASE_INSENSITIVE;
            @L("4") public static final int COMMENTS;
            @L("8") public static final int MULTILINE;
            @L("16") public static final int LITERAL;
            @L("32") public static final int DOTALL;
            @L("64") public static final int UNICODE_CASE;
            @L("128") public static final int CANON_EQ;
            @L("256") public static final int UNICODE_CHARACTER_CLASS;
            @L("J.Pattern.compile($1, 0)") public static Pattern compile(String regex);
            @L("J.Pattern.compile($1, $2)") public static Pattern compile(String regex, int flags);
            @L("J.Pattern.matchesStatic($1, J.tostr($2))") public static boolean matches(String regex, CharSequence input);
            @L("J.Pattern.quote($1)") public static String quote(String s);
            public String pattern();
            public String toString();
            public int flags();
            @L("J.Matcher.new($0, J.tostr($1))") public Matcher matcher(CharSequence input);
            @L("$0:split(J.tostr($1), 0)") public String[] split(CharSequence input);
            @L("$0:split(J.tostr($1), $2)") public String[] split(CharSequence input, int limit);
            @L("$0:splitAsStream(J.tostr($1))") public java.util.stream.Stream<String> splitAsStream(CharSequence input);
            public java.util.function.Predicate<String> asPredicate();
            public java.util.function.Predicate<String> asMatchPredicate();
        }

        public final class Matcher implements MatchResult {
            public Pattern pattern();
            public boolean matches();
            public boolean lookingAt();
            public boolean find();
            @N("findFrom") public boolean find(int start);
            public String group();
            @N("groupAt") public String group(int group);
            @N("groupNamed") public String group(String name);
            public int groupCount();
            public int start();
            @N("startGroup") public int start(int group);
            @N("startNamed") public int start(String name);
            public int end();
            @N("endGroup") public int end(int group);
            @N("endNamed") public int end(String name);
            public Matcher reset();
            @L("$0:resetInput(J.tostr($1))") public Matcher reset(CharSequence input);
            public String replaceAll(String replacement);
            @N("replaceAllFn") public String replaceAll(java.util.function.Function<MatchResult, String> f);
            public String replaceFirst(String replacement);
            @N("replaceFirstFn") public String replaceFirst(java.util.function.Function<MatchResult, String> f);
            public Matcher appendReplacement(StringBuilder sb, String replacement);
            @N("appendReplacement") public Matcher appendReplacement(StringBuffer sb, String replacement);
            public StringBuilder appendTail(StringBuilder sb);
            @N("appendTail") public StringBuffer appendTail(StringBuffer sb);
            public MatchResult toMatchResult();
            public java.util.stream.Stream<MatchResult> results();
            public boolean hitEnd();
            public Matcher usePattern(Pattern p);
            public Matcher region(int start, int end);
            public int regionStart();
            public int regionEnd();
            public String toString();
            @L("J.Pattern.quoteReplacement($1)") public static String quoteReplacement(String s);
        }

        public class PatternSyntaxException extends IllegalArgumentException {
            @N("init3") public PatternSyntaxException(String desc, String regex, int index);
            public String getDescription();
            public int getIndex();
            public String getPattern();
            public String getMessage();
        }
        """;

    static final String MATH = """
        package java.math;

        public class BigInteger extends Number implements Comparable<BigInteger> {
            @L("J.BigInteger.ZERO") public static final BigInteger ZERO;
            @L("J.BigInteger.ONE") public static final BigInteger ONE;
            @L("J.BigInteger.TWO") public static final BigInteger TWO;
            @L("J.BigInteger.TEN") public static final BigInteger TEN;
            @L("J.BigInteger.parse($1, 10)") public BigInteger(String s);
            @L("J.BigInteger.parse($1, $2)") public BigInteger(String s, int radix);
            @L("J.BigInteger.valueOf($1)") public static BigInteger valueOf(long v);
            public BigInteger add(BigInteger o);
            public BigInteger subtract(BigInteger o);
            public BigInteger multiply(BigInteger o);
            public BigInteger divide(BigInteger o);
            public BigInteger mod(BigInteger o);
            public BigInteger remainder(BigInteger o);
            public BigInteger[] divideAndRemainder(BigInteger o);
            public BigInteger pow(int e);
            public BigInteger modPow(BigInteger e, BigInteger m);
            public BigInteger modInverse(BigInteger m);
            public BigInteger negate();
            public BigInteger abs();
            public int signum();
            public BigInteger gcd(BigInteger o);
            public BigInteger min(BigInteger o);
            public BigInteger max(BigInteger o);
            public BigInteger sqrt();
            public BigInteger shiftLeft(int n);
            public BigInteger shiftRight(int n);
            public boolean testBit(int n);
            public int bitLength();
            public int bitCount();
            public boolean isProbablePrime(int certainty);
            public BigInteger nextProbablePrime();
            public int compareTo(BigInteger o);
            public boolean equals(Object o);
            public int hashCode();
            public String toString();
            @N("toStringRadix") public String toString(int radix);
            public int intValue();
            public long longValue();
            public double doubleValue();
            public long longValueExact();
            public int intValueExact();
        }

        public class BigDecimal extends Number implements Comparable<BigDecimal> {
            @L("J.BigDecimal.ZERO") public static final BigDecimal ZERO;
            @L("J.BigDecimal.ONE") public static final BigDecimal ONE;
            @L("J.BigDecimal.TEN") public static final BigDecimal TEN;
            @L("J.BigDecimal.parse($1)") public BigDecimal(String s);
            @L("J.BigDecimal.ofInt($1)") public BigDecimal(int v);
            @L("J.BigDecimal.ofInt($1)") public BigDecimal(long v);
            @L("J.BigDecimal.ofDoubleExact($1)") public BigDecimal(double v);
            @L("J.BigDecimal.ofBigInteger($1)") public BigDecimal(BigInteger v);
            @L("J.BigDecimal.valueOfDouble($1)") public static BigDecimal valueOf(double v);
            @L("J.BigDecimal.ofInt($1)") public static BigDecimal valueOf(long v);
            @L("J.BigDecimal.ofScaled($1, $2)") public static BigDecimal valueOf(long v, int scale);
            public BigDecimal add(BigDecimal o);
            public BigDecimal subtract(BigDecimal o);
            public BigDecimal multiply(BigDecimal o);
            public BigDecimal divide(BigDecimal o);
            @N("divideScale") public BigDecimal divide(BigDecimal o, int scale, RoundingMode mode);
            @N("divideMode") public BigDecimal divide(BigDecimal o, RoundingMode mode);
            public BigDecimal remainder(BigDecimal o);
            public BigDecimal pow(int n);
            public BigDecimal negate();
            public BigDecimal abs();
            public int signum();
            public int scale();
            public int precision();
            public BigDecimal setScale(int scale, RoundingMode mode);
            @N("setScaleExact") public BigDecimal setScale(int scale);
            public BigDecimal stripTrailingZeros();
            public BigDecimal max(BigDecimal o);
            public BigDecimal min(BigDecimal o);
            public BigDecimal movePointLeft(int n);
            public BigDecimal movePointRight(int n);
            public int compareTo(BigDecimal o);
            public boolean equals(Object o);
            public int hashCode();
            public String toString();
            public String toPlainString();
            public int intValue();
            public long longValue();
            public double doubleValue();
            public BigInteger toBigInteger();
            public BigInteger unscaledValue();
        }

        public enum RoundingMode {
            UP, DOWN, CEILING, FLOOR, HALF_UP, HALF_DOWN, HALF_EVEN, UNNECESSARY
        }
        """;

    static final String CONCURRENT = """
        package java.util.concurrent;

        import java.util.*;
        import java.util.function.*;

        public interface Callable<V> {
            V call() throws Exception;
        }

        public interface Future<V> {
            V get() throws InterruptedException, ExecutionException;
            boolean isDone();
            boolean cancel(boolean interrupt);
            boolean isCancelled();
        }

        public interface Executor {
            void execute(Runnable task);
        }

        public interface ExecutorService extends Executor, AutoCloseable {
            <T> Future<T> submit(Callable<T> task);
            @N("submitRunnable") Future<?> submit(Runnable task);
            void shutdown();
            List<Runnable> shutdownNow();
            boolean isShutdown();
            boolean isTerminated();
            boolean awaitTermination(long timeout, TimeUnit unit) throws InterruptedException;
            <T> List<Future<T>> invokeAll(Collection<? extends Callable<T>> tasks) throws InterruptedException;
            void close();
        }

        public interface ScheduledExecutorService extends ExecutorService {
        }

        public final class Executors {
            @L("J.Executor.new($1)") public static ExecutorService newFixedThreadPool(int n);
            @L("J.Executor.new(1)") public static ExecutorService newSingleThreadExecutor();
            @L("J.Executor.new(0)") public static ExecutorService newCachedThreadPool();
            @L("J.Executor.new(0)") public static ExecutorService newVirtualThreadPerTaskExecutor();
            @L("J.Executor.new(0)") public static ExecutorService newWorkStealingPool();
        }

        public class ExecutionException extends Exception {
            @N("initMsg") public ExecutionException(String message);
            @N("initCause") public ExecutionException(Throwable cause);
        }
        public class TimeoutException extends Exception {
            @N("init") public TimeoutException();
            @N("initMsg") public TimeoutException(String message);
        }
        public class CancellationException extends IllegalStateException {
            @N("init") public CancellationException();
        }
        public class CompletionException extends RuntimeException {
            @N("initCause") public CompletionException(Throwable cause);
        }

        public class CompletableFuture<T> implements Future<T> {
            public CompletableFuture();
            @L("J.CompletableFuture.supplyAsync($1)") public static <U> CompletableFuture<U> supplyAsync(Supplier<U> s);
            @L("J.CompletableFuture.runAsync($1)") public static CompletableFuture<Void> runAsync(Runnable r);
            @L("J.CompletableFuture.completedFuture($1)") public static <U> CompletableFuture<U> completedFuture(U value);
            @L("J.CompletableFuture.allOf($1)") public static CompletableFuture<Void> allOf(CompletableFuture<?>... fs);
            public <U> CompletableFuture<U> thenApply(Function<? super T, ? extends U> f);
            public CompletableFuture<Void> thenAccept(Consumer<? super T> f);
            public CompletableFuture<Void> thenRun(Runnable r);
            public <U> CompletableFuture<U> thenCompose(Function<? super T, ? extends CompletableFuture<U>> f);
            public <U, V> CompletableFuture<V> thenCombine(CompletableFuture<? extends U> other, BiFunction<? super T, ? super U, ? extends V> f);
            public CompletableFuture<T> exceptionally(Function<Throwable, ? extends T> f);
            public T join();
            public boolean complete(T value);
        }

        public class CountDownLatch {
            public CountDownLatch(int count);
            public void countDown();
            public void await() throws InterruptedException;
            public long getCount();
        }

        public enum TimeUnit {
            NANOSECONDS, MICROSECONDS, MILLISECONDS, SECONDS, MINUTES, HOURS, DAYS;
            public void sleep(long d) throws InterruptedException;
            public long toMillis(long d);
            public long toSeconds(long d);
            public long toNanos(long d);
            public long toMinutes(long d);
        }

        public class ThreadLocalRandom extends Random {
            @L("J.ThreadLocalRandom.current()") public static ThreadLocalRandom current();
        }

        public class ConcurrentHashMap<K, V> extends AbstractMap<K, V> implements ConcurrentMap<K, V> {
            public ConcurrentHashMap();
            @N("initCap") public ConcurrentHashMap(int capacity);
            @N("initFrom") public ConcurrentHashMap(Map<? extends K, ? extends V> m);
        }

        public interface ConcurrentMap<K, V> extends Map<K, V> {
        }

        public class CopyOnWriteArrayList<E> implements List<E>, RandomAccess {
            public CopyOnWriteArrayList();
            @N("initFrom") public CopyOnWriteArrayList(Collection<? extends E> c);
        }

        public interface BlockingQueue<E> extends Queue<E> {
            void put(E e) throws InterruptedException;
            E take() throws InterruptedException;
        }

        public class LinkedBlockingQueue<E> extends AbstractQueue<E> implements BlockingQueue<E> {
            public LinkedBlockingQueue();
            @N("initCap") public LinkedBlockingQueue(int capacity);
        }

        public class ArrayBlockingQueue<E> extends AbstractQueue<E> implements BlockingQueue<E> {
            @N("initCap") public ArrayBlockingQueue(int capacity);
        }

        public class ConcurrentLinkedQueue<E> extends AbstractQueue<E> implements Queue<E> {
            public ConcurrentLinkedQueue();
        }

        public abstract class AbstractQueue<E> extends AbstractCollection<E> implements Queue<E> {
            protected AbstractQueue();
        }
        """;

    static final String ATOMIC = """
        package java.util.concurrent.atomic;

        import java.util.function.*;

        public class AtomicInteger extends Number {
            public AtomicInteger();
            @N("initValue") public AtomicInteger(int v);
            public int get();
            public void set(int v);
            public int incrementAndGet();
            public int decrementAndGet();
            public int getAndIncrement();
            public int getAndDecrement();
            public int addAndGet(int d);
            public int getAndAdd(int d);
            public int getAndSet(int v);
            public boolean compareAndSet(int expect, int update);
            public int updateAndGet(IntUnaryOperator f);
            public int getAndUpdate(IntUnaryOperator f);
            public int accumulateAndGet(int x, IntBinaryOperator f);
            public void lazySet(int v);
            public String toString();
        }

        public class AtomicLong extends Number {
            public AtomicLong();
            @N("initValue") public AtomicLong(long v);
            public long get();
            public void set(long v);
            public long incrementAndGet();
            public long decrementAndGet();
            public long getAndIncrement();
            public long getAndDecrement();
            public long addAndGet(long d);
            public long getAndAdd(long d);
            public boolean compareAndSet(long expect, long update);
            public long updateAndGet(LongUnaryOperator f);
            public String toString();
        }

        public class AtomicBoolean {
            public AtomicBoolean();
            @N("initValue") public AtomicBoolean(boolean v);
            public boolean get();
            public void set(boolean v);
            public boolean getAndSet(boolean v);
            public boolean compareAndSet(boolean expect, boolean update);
            public String toString();
        }

        public class AtomicReference<V> {
            public AtomicReference();
            @N("initValue") public AtomicReference(V v);
            public V get();
            public void set(V v);
            public V getAndSet(V v);
            public boolean compareAndSet(V expect, V update);
            public V updateAndGet(UnaryOperator<V> f);
            public V getAndUpdate(UnaryOperator<V> f);
            public String toString();
        }
        """;

    static final String LOCKS = """
        package java.util.concurrent.locks;

        public interface Lock {
            void lock();
            void unlock();
            boolean tryLock();
        }

        public class ReentrantLock implements Lock {
            public ReentrantLock();
            @N("init") public ReentrantLock(boolean fair);
            public boolean isLocked();
        }
        """;

    static final String TEXT = """
        package java.text;

        public class DecimalFormat {
            public DecimalFormat(String pattern);
            @N("formatNum") public String format(double v);
            @N("formatNum") public String format(long v);
            @N("formatObj") public String format(Object v);
        }

        public abstract class NumberFormat {
            @L("J.DecimalFormat.new('#,##0.###')") public static NumberFormat getInstance();
            @L("J.DecimalFormat.new('#,##0.###')") public static NumberFormat getNumberInstance();
            @L("J.DecimalFormat.new('#,##0')") public static NumberFormat getIntegerInstance();
            @L("J.DecimalFormat.new('\\u00a4#,##0.00')") public static NumberFormat getCurrencyInstance();
            @L("J.DecimalFormat.new('#,##0%')") public static NumberFormat getPercentInstance();
            @L("J.DecimalFormat.new('#,##0.###')") public static NumberFormat getInstance(java.util.Locale l);
            @L("J.DecimalFormat.new('\\u00a4#,##0.00')") public static NumberFormat getCurrencyInstance(java.util.Locale l);
            @N("formatNum") public String format(double v);
            @N("formatNum") public String format(long v);
            public void setMaximumFractionDigits(int n);
            public void setMinimumFractionDigits(int n);
            public void setGroupingUsed(boolean b);
        }
        """;

    static final String TIME = """
        package java.time;

        public final class Duration implements Comparable<Duration> {
            @L("J.Duration.ofMillis($1)") public static Duration ofMillis(long ms);
            @L("J.Duration.ofSeconds($1)") public static Duration ofSeconds(long s);
            @L("J.Duration.ofMinutes($1)") public static Duration ofMinutes(long s);
            @L("J.Duration.ofNanos($1)") public static Duration ofNanos(long ns);
            @L("J.Duration.between($1, $2)") public static Duration between(Instant a, Instant b);
            public long toMillis();
            public long toSeconds();
            public long getSeconds();
            public long toNanos();
            public int compareTo(Duration o);
            public String toString();
        }

        public final class Instant implements Comparable<Instant> {
            @L("J.Instant.now()") public static Instant now();
            @L("J.Instant.ofEpochMilli($1)") public static Instant ofEpochMilli(long ms);
            public long toEpochMilli();
            public long getEpochSecond();
            public int compareTo(Instant o);
            public String toString();
        }
        """;
}
