// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

final class JavaStubsFunction {
    private JavaStubsFunction() {
    }

    static final String SOURCE = """
        package java.util.function;

        import java.util.Comparator;

        public interface Function<T, R> {
            R apply(T t);
            @L("J.F.compose($0, $1)") default <V> Function<V, R> compose(Function<? super V, ? extends T> before);
            @L("J.F.andThen($0, $1)") default <V> Function<T, V> andThen(Function<? super R, ? extends V> after);
            @L("J.F.identity") static <T> Function<T, T> identity();
        }
        public interface BiFunction<T, U, R> {
            R apply(T t, U u);
            @L("J.F.andThen($0, $1)") default <V> BiFunction<T, U, V> andThen(Function<? super R, ? extends V> after);
        }
        public interface UnaryOperator<T> extends Function<T, T> {
            @L("J.F.identity") static <T> UnaryOperator<T> identity();
        }
        public interface BinaryOperator<T> extends BiFunction<T, T, T> {
            @L("J.F.minBy($1)") static <T> BinaryOperator<T> minBy(Comparator<? super T> c);
            @L("J.F.maxBy($1)") static <T> BinaryOperator<T> maxBy(Comparator<? super T> c);
        }
        public interface Supplier<T> {
            T get();
        }
        public interface Consumer<T> {
            void accept(T t);
            @L("J.F.andThenRun($0, $1)") default Consumer<T> andThen(Consumer<? super T> after);
        }
        public interface BiConsumer<T, U> {
            void accept(T t, U u);
            @L("J.F.andThenRun($0, $1)") default BiConsumer<T, U> andThen(BiConsumer<? super T, ? super U> after);
        }
        public interface Predicate<T> {
            boolean test(T t);
            @L("J.F.pand($0, $1)") default Predicate<T> and(Predicate<? super T> other);
            @L("J.F.por($0, $1)") default Predicate<T> or(Predicate<? super T> other);
            @L("J.F.pnot($0)") default Predicate<T> negate();
            @L("J.F.pnot($1)") static <T> Predicate<T> not(Predicate<? super T> target);
            @L("J.F.isEqual($1)") static <T> Predicate<T> isEqual(Object target);
        }
        public interface BiPredicate<T, U> {
            boolean test(T t, U u);
            @L("J.F.pand($0, $1)") default BiPredicate<T, U> and(BiPredicate<? super T, ? super U> other);
            @L("J.F.por($0, $1)") default BiPredicate<T, U> or(BiPredicate<? super T, ? super U> other);
            @L("J.F.pnot($0)") default BiPredicate<T, U> negate();
        }
        public interface IntFunction<R> {
            R apply(int value);
        }
        public interface LongFunction<R> {
            R apply(long value);
        }
        public interface DoubleFunction<R> {
            R apply(double value);
        }
        public interface IntPredicate {
            boolean test(int value);
            @L("J.F.pand($0, $1)") default IntPredicate and(IntPredicate other);
            @L("J.F.por($0, $1)") default IntPredicate or(IntPredicate other);
            @L("J.F.pnot($0)") default IntPredicate negate();
        }
        public interface LongPredicate {
            boolean test(long value);
            @L("J.F.pnot($0)") default LongPredicate negate();
        }
        public interface DoublePredicate {
            boolean test(double value);
            @L("J.F.pnot($0)") default DoublePredicate negate();
        }
        public interface IntUnaryOperator {
            int applyAsInt(int operand);
            @L("J.F.andThen($0, $1)") default IntUnaryOperator andThen(IntUnaryOperator after);
            @L("J.F.compose($0, $1)") default IntUnaryOperator compose(IntUnaryOperator before);
            @L("J.F.identity") static IntUnaryOperator identity();
        }
        public interface LongUnaryOperator {
            long applyAsLong(long operand);
        }
        public interface DoubleUnaryOperator {
            double applyAsDouble(double operand);
            @L("J.F.andThen($0, $1)") default DoubleUnaryOperator andThen(DoubleUnaryOperator after);
            @L("J.F.compose($0, $1)") default DoubleUnaryOperator compose(DoubleUnaryOperator before);
            @L("J.F.identity") static DoubleUnaryOperator identity();
        }
        public interface IntBinaryOperator {
            int applyAsInt(int left, int right);
        }
        public interface LongBinaryOperator {
            long applyAsLong(long left, long right);
        }
        public interface DoubleBinaryOperator {
            double applyAsDouble(double left, double right);
        }
        public interface ToIntFunction<T> {
            int applyAsInt(T value);
        }
        public interface ToLongFunction<T> {
            long applyAsLong(T value);
        }
        public interface ToDoubleFunction<T> {
            double applyAsDouble(T value);
        }
        public interface ToIntBiFunction<T, U> {
            int applyAsInt(T t, U u);
        }
        public interface ToDoubleBiFunction<T, U> {
            double applyAsDouble(T t, U u);
        }
        public interface ToLongBiFunction<T, U> {
            long applyAsLong(T t, U u);
        }
        public interface IntToDoubleFunction {
            double applyAsDouble(int value);
        }
        public interface IntToLongFunction {
            long applyAsLong(int value);
        }
        public interface LongToIntFunction {
            int applyAsInt(long value);
        }
        public interface LongToDoubleFunction {
            double applyAsDouble(long value);
        }
        public interface DoubleToIntFunction {
            int applyAsInt(double value);
        }
        public interface DoubleToLongFunction {
            long applyAsLong(double value);
        }
        public interface IntConsumer {
            void accept(int value);
            @L("J.F.andThenRun($0, $1)") default IntConsumer andThen(IntConsumer after);
        }
        public interface LongConsumer {
            void accept(long value);
        }
        public interface DoubleConsumer {
            void accept(double value);
        }
        public interface ObjIntConsumer<T> {
            void accept(T t, int value);
        }
        public interface ObjLongConsumer<T> {
            void accept(T t, long value);
        }
        public interface ObjDoubleConsumer<T> {
            void accept(T t, double value);
        }
        public interface IntSupplier {
            int getAsInt();
        }
        public interface LongSupplier {
            long getAsLong();
        }
        public interface DoubleSupplier {
            double getAsDouble();
        }
        public interface BooleanSupplier {
            boolean getAsBoolean();
        }
        """;

    static final String COMPARATOR = """
        package java.util;

        import java.util.function.*;

        public interface Comparator<T> {
            int compare(T a, T b);
            boolean equals(Object o);
            @L("J.Comparator.reversed($0)") default Comparator<T> reversed();
            @L("J.Comparator.thenComparing($0, $1)") default Comparator<T> thenComparing(Comparator<? super T> other);
            @L("J.Comparator.thenComparingKey($0, $1, nil)") default <U extends Comparable<? super U>> Comparator<T> thenComparing(Function<? super T, ? extends U> key);
            @L("J.Comparator.thenComparingKey($0, $1, $2)") default <U> Comparator<T> thenComparing(Function<? super T, ? extends U> key, Comparator<? super U> c);
            @L("J.Comparator.thenComparingKey($0, $1, nil)") default Comparator<T> thenComparingInt(ToIntFunction<? super T> key);
            @L("J.Comparator.thenComparingKey($0, $1, nil)") default Comparator<T> thenComparingLong(ToLongFunction<? super T> key);
            @L("J.Comparator.thenComparingKey($0, $1, nil)") default Comparator<T> thenComparingDouble(ToDoubleFunction<? super T> key);
            @L("J.Comparator.comparing($1, nil)") static <T, U extends Comparable<? super U>> Comparator<T> comparing(Function<? super T, ? extends U> key);
            @L("J.Comparator.comparing($1, $2)") static <T, U> Comparator<T> comparing(Function<? super T, ? extends U> key, Comparator<? super U> c);
            @L("J.Comparator.comparing($1, nil)") static <T> Comparator<T> comparingInt(ToIntFunction<? super T> key);
            @L("J.Comparator.comparing($1, nil)") static <T> Comparator<T> comparingLong(ToLongFunction<? super T> key);
            @L("J.Comparator.comparing($1, nil)") static <T> Comparator<T> comparingDouble(ToDoubleFunction<? super T> key);
            @L("J.Comparator.naturalOrder()") static <T extends Comparable<? super T>> Comparator<T> naturalOrder();
            @L("J.Comparator.reverseOrder()") static <T extends Comparable<? super T>> Comparator<T> reverseOrder();
            @L("J.Comparator.nullsFirst($1)") static <T> Comparator<T> nullsFirst(Comparator<? super T> c);
            @L("J.Comparator.nullsLast($1)") static <T> Comparator<T> nullsLast(Comparator<? super T> c);
        }
        """;
}
