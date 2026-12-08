// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

final class JavaStubsUtil {
    private JavaStubsUtil() {
    }

    static final String SOURCE = """
        package java.util;

        import java.util.function.*;
        import java.util.stream.*;

        public interface Iterator<E> {
            boolean hasNext();
            E next();
            @L("J.iterRemove($0)") default void remove();
            @L("J.iterForEachRemaining($0, $1)") default void forEachRemaining(Consumer<? super E> action);
        }

        public interface ListIterator<E> extends Iterator<E> {
            boolean hasPrevious();
            E previous();
            int nextIndex();
            int previousIndex();
            void remove();
            void set(E e);
            void add(E e);
        }

        public interface Spliterator<T> {
        }

        public interface RandomAccess {
        }

        public interface SequencedCollection<E> extends Collection<E> {
        }

        public interface Collection<E> extends Iterable<E> {
            int size();
            boolean isEmpty();
            boolean contains(Object o);
            boolean add(E e);
            boolean remove(Object o);
            boolean containsAll(Collection<?> c);
            boolean addAll(Collection<? extends E> c);
            boolean removeAll(Collection<?> c);
            boolean retainAll(Collection<?> c);
            void clear();
            Object[] toArray();
            @N("toArrayT") <T> T[] toArray(T[] a);
            @N("toArrayF") default <T> T[] toArray(IntFunction<T[]> gen);
            @L("J.removeIf($0, $1)") default boolean removeIf(Predicate<? super E> filter);
            @L("J.stream($0)") default Stream<E> stream();
            @L("J.stream($0)") default Stream<E> parallelStream();
            boolean equals(Object o);
            int hashCode();
        }

        public interface List<E> extends SequencedCollection<E> {
            E get(int index);
            E set(int index, E e);
            @N("addAt") void add(int index, E e);
            @N("removeAt") E remove(int index);
            int indexOf(Object o);
            int lastIndexOf(Object o);
            @N("addAllAt") boolean addAll(int index, Collection<? extends E> c);
            List<E> subList(int from, int to);
            ListIterator<E> listIterator();
            @N("listIteratorAt") ListIterator<E> listIterator(int index);
            @L("J.listSort($0, $1)") default void sort(Comparator<? super E> c);
            @L("J.listReplaceAll($0, $1)") default void replaceAll(UnaryOperator<E> op);
            @L("J.seqGetFirst($0)") default E getFirst();
            @L("J.seqGetLast($0)") default E getLast();
            @L("J.seqAddFirst($0, $1)") default void addFirst(E e);
            @L("J.seqAddLast($0, $1)") default void addLast(E e);
            @L("J.seqRemoveFirst($0)") default E removeFirst();
            @L("J.seqRemoveLast($0)") default E removeLast();
            @L("J.listReversed($0)") default List<E> reversed();
            @L("J.List.of({n=0})") static <E> List<E> of();
            @L("J.List.of({n=1, [0]=$1})") static <E> List<E> of(E a);
            @L("J.List.of({n=2, [0]=$1, $2})") static <E> List<E> of(E a, E b);
            @L("J.List.of({n=3, [0]=$1, $2, $3})") static <E> List<E> of(E a, E b, E c);
            @L("J.List.of($1)") static <E> List<E> of(E... items);
            @L("J.List.copyOf($1)") static <E> List<E> copyOf(Collection<? extends E> c);
        }

        public interface Set<E> extends Collection<E> {
            @L("J.Set.of({n=0})") static <E> Set<E> of();
            @L("J.Set.of($1)") static <E> Set<E> of(E... items);
            @L("J.Set.copyOf($1)") static <E> Set<E> copyOf(Collection<? extends E> c);
        }

        public interface SequencedSet<E> extends Set<E>, SequencedCollection<E> {
        }

        public interface SortedSet<E> extends Set<E> {
            E first();
            E last();
            SortedSet<E> headSet(E to);
            SortedSet<E> tailSet(E from);
            @N("subSet2") SortedSet<E> subSet(E from, E to);
            Comparator<? super E> comparator();
        }

        public interface NavigableSet<E> extends SortedSet<E> {
            E floor(E e);
            E ceiling(E e);
            E lower(E e);
            E higher(E e);
            E pollFirst();
            E pollLast();
            NavigableSet<E> descendingSet();
            Iterator<E> descendingIterator();
            @N("headSetIncl") NavigableSet<E> headSet(E to, boolean incl);
            @N("tailSetIncl") NavigableSet<E> tailSet(E from, boolean incl);
            @N("subSet4") NavigableSet<E> subSet(E from, boolean fi, E to, boolean ti);
        }

        public interface Queue<E> extends Collection<E> {
            boolean offer(E e);
            E poll();
            E peek();
            @N("removeHead") E remove();
            E element();
        }

        public interface Deque<E> extends Queue<E>, SequencedCollection<E> {
            void addFirst(E e);
            void addLast(E e);
            boolean offerFirst(E e);
            boolean offerLast(E e);
            E pollFirst();
            E pollLast();
            E peekFirst();
            E peekLast();
            E removeFirst();
            E removeLast();
            E getFirst();
            E getLast();
            void push(E e);
            E pop();
            Iterator<E> descendingIterator();
            boolean removeFirstOccurrence(Object o);
            boolean removeLastOccurrence(Object o);
        }

        public interface Map<K, V> {
            int size();
            boolean isEmpty();
            boolean containsKey(Object key);
            boolean containsValue(Object value);
            V get(Object key);
            V put(K key, V value);
            V remove(Object key);
            @N("remove2") default boolean remove(Object key, Object value);
            void putAll(Map<? extends K, ? extends V> m);
            void clear();
            Set<K> keySet();
            Collection<V> values();
            Set<Map.Entry<K, V>> entrySet();
            default V getOrDefault(Object key, V def);
            default V putIfAbsent(K key, V value);
            default V computeIfAbsent(K key, Function<? super K, ? extends V> f);
            default V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> f);
            default V compute(K key, BiFunction<? super K, ? super V, ? extends V> f);
            default V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> f);
            default void forEach(BiConsumer<? super K, ? super V> action);
            default void replaceAll(BiFunction<? super K, ? super V, ? extends V> f);
            default V replace(K key, V value);
            @N("replace3") default boolean replace(K key, V oldValue, V newValue);
            boolean equals(Object o);
            int hashCode();
            @L("J.Map.of({})") static <K, V> Map<K, V> of();
            @L("J.Map.of({$1, $2})") static <K, V> Map<K, V> of(K k1, V v1);
            @L("J.Map.of({$1, $2, $3, $4})") static <K, V> Map<K, V> of(K k1, V v1, K k2, V v2);
            @L("J.Map.of({$1, $2, $3, $4, $5, $6})") static <K, V> Map<K, V> of(K k1, V v1, K k2, V v2, K k3, V v3);
            @L("J.Map.of({$1, $2, $3, $4, $5, $6, $7, $8})") static <K, V> Map<K, V> of(K k1, V v1, K k2, V v2, K k3, V v3, K k4, V v4);
            @L("J.Map.of({$1, $2, $3, $4, $5, $6, $7, $8, $9, $10})") static <K, V> Map<K, V> of(K k1, V v1, K k2, V v2, K k3, V v3, K k4, V v4, K k5, V v5);
            @L("J.Map.of({$1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12})") static <K, V> Map<K, V> of(K k1, V v1, K k2, V v2, K k3, V v3, K k4, V v4, K k5, V v5, K k6, V v6);
            @L("J.Map.of({$1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14})") static <K, V> Map<K, V> of(K k1, V v1, K k2, V v2, K k3, V v3, K k4, V v4, K k5, V v5, K k6, V v6, K k7, V v7);
            @L("J.Map.of({$1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14, $15, $16})") static <K, V> Map<K, V> of(K k1, V v1, K k2, V v2, K k3, V v3, K k4, V v4, K k5, V v5, K k6, V v6, K k7, V v7, K k8, V v8);
            @L("J.Map.ofEntries($1)") static <K, V> Map<K, V> ofEntries(Map.Entry<? extends K, ? extends V>... entries);
            @L("J.Map.entry($1, $2)") static <K, V> Map.Entry<K, V> entry(K k, V v);
            @L("J.Map.copyOf($1)") static <K, V> Map<K, V> copyOf(Map<? extends K, ? extends V> m);

            interface Entry<K, V> {
                K getKey();
                V getValue();
                V setValue(V value);
                boolean equals(Object o);
                int hashCode();
                @L("J.Entry.comparingByKey(nil)") static <K extends Comparable<? super K>, V> Comparator<Map.Entry<K, V>> comparingByKey();
                @L("J.Entry.comparingByValue(nil)") static <K, V extends Comparable<? super V>> Comparator<Map.Entry<K, V>> comparingByValue();
                @L("J.Entry.comparingByKey($1)") static <K, V> Comparator<Map.Entry<K, V>> comparingByKey(Comparator<? super K> c);
                @L("J.Entry.comparingByValue($1)") static <K, V> Comparator<Map.Entry<K, V>> comparingByValue(Comparator<? super V> c);
            }
        }

        public interface SequencedMap<K, V> extends Map<K, V> {
        }

        public interface SortedMap<K, V> extends SequencedMap<K, V> {
            K firstKey();
            K lastKey();
            SortedMap<K, V> headMap(K to);
            SortedMap<K, V> tailMap(K from);
            @N("subMap2") SortedMap<K, V> subMap(K from, K to);
            Comparator<? super K> comparator();
        }

        public interface NavigableMap<K, V> extends SortedMap<K, V> {
            Map.Entry<K, V> firstEntry();
            Map.Entry<K, V> lastEntry();
            Map.Entry<K, V> pollFirstEntry();
            Map.Entry<K, V> pollLastEntry();
            K floorKey(K k);
            K ceilingKey(K k);
            K lowerKey(K k);
            K higherKey(K k);
            Map.Entry<K, V> floorEntry(K k);
            Map.Entry<K, V> ceilingEntry(K k);
            Map.Entry<K, V> lowerEntry(K k);
            Map.Entry<K, V> higherEntry(K k);
            NavigableMap<K, V> descendingMap();
            NavigableSet<K> navigableKeySet();
            NavigableSet<K> descendingKeySet();
            @N("headMapIncl") NavigableMap<K, V> headMap(K to, boolean incl);
            @N("tailMapIncl") NavigableMap<K, V> tailMap(K from, boolean incl);
            @N("subMap4") NavigableMap<K, V> subMap(K from, boolean fi, K to, boolean ti);
        }

        public abstract class AbstractCollection<E> implements Collection<E> {
            protected AbstractCollection();
            public abstract Iterator<E> iterator();
            public abstract int size();
        }

        public abstract class AbstractList<E> extends AbstractCollection<E> implements List<E> {
            protected AbstractList();
            public abstract E get(int index);
            public Iterator<E> iterator();
        }

        public abstract class AbstractMap<K, V> implements Map<K, V> {
            protected AbstractMap();
            public static class SimpleEntry<K, V> implements Map.Entry<K, V> {
                @L("J.Map.entryMutable($1, $2)") public SimpleEntry(K k, V v);
            }
            public static class SimpleImmutableEntry<K, V> implements Map.Entry<K, V> {
                @L("J.Map.entry($1, $2)") public SimpleImmutableEntry(K k, V v);
            }
        }

        public class ArrayList<E> extends AbstractList<E> implements List<E>, RandomAccess, Cloneable, java.io.Serializable {
            public ArrayList();
            @N("initCap") public ArrayList(int capacity);
            @N("initFrom") public ArrayList(Collection<? extends E> c);
            public void ensureCapacity(int n);
            public void trimToSize();
            public Object clone();
            public void forEach(Consumer<? super E> action);
        }

        public class LinkedList<E> extends AbstractList<E> implements List<E>, Deque<E>, Cloneable, java.io.Serializable {
            public LinkedList();
            @N("initFrom") public LinkedList(Collection<? extends E> c);
            public E getFirst();
            public E getLast();
            public E removeFirst();
            public E removeLast();
            public void addFirst(E e);
            public void addLast(E e);
            public LinkedList<E> reversed();
            public Object clone();
        }

        public class Vector<E> extends AbstractList<E> implements List<E>, RandomAccess {
            public Vector();
            @N("initCap") public Vector(int capacity);
            @N("initFrom") public Vector(Collection<? extends E> c);
            public E elementAt(int i);
            public void addElement(E e);
            public E firstElement();
            public E lastElement();
            public void removeElementAt(int i);
            public void insertElementAt(E e, int i);
            public void removeAllElements();
        }

        public class Stack<E> extends Vector<E> {
            public Stack();
            public E push(E e);
            public E pop();
            public E peek();
            public boolean empty();
            public int search(Object o);
        }

        public class HashMap<K, V> extends AbstractMap<K, V> implements Map<K, V>, Cloneable, java.io.Serializable {
            public HashMap();
            @N("initCap") public HashMap(int capacity);
            @N("initCapLoad") public HashMap(int capacity, float load);
            @N("initFrom") public HashMap(Map<? extends K, ? extends V> m);
            public Object clone();
            @L("J.HashMap.newHashMap($1)") public static <K, V> HashMap<K, V> newHashMap(int n);
        }

        public class LinkedHashMap<K, V> extends HashMap<K, V> implements SequencedMap<K, V> {
            public LinkedHashMap();
            @N("initCap") public LinkedHashMap(int capacity);
            @N("initCapLoad") public LinkedHashMap(int capacity, float load);
            @N("initAccess") public LinkedHashMap(int capacity, float load, boolean accessOrder);
            @N("initFrom") public LinkedHashMap(Map<? extends K, ? extends V> m);
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest);
            public Map.Entry<K, V> firstEntry();
            public Map.Entry<K, V> lastEntry();
            public Map.Entry<K, V> pollFirstEntry();
            public Map.Entry<K, V> pollLastEntry();
            public SequencedMap<K, V> reversed();
        }

        public class TreeMap<K, V> extends AbstractMap<K, V> implements NavigableMap<K, V>, Cloneable, java.io.Serializable {
            public TreeMap();
            @N("initCmp") public TreeMap(Comparator<? super K> comparator);
            @N("initFrom") public TreeMap(Map<? extends K, ? extends V> m);
        }

        public class Hashtable<K, V> implements Map<K, V> {
            public Hashtable();
            @N("initCap") public Hashtable(int capacity);
        }

        public class IdentityHashMap<K, V> extends AbstractMap<K, V> implements Map<K, V> {
            public IdentityHashMap();
        }

        public class WeakHashMap<K, V> extends AbstractMap<K, V> implements Map<K, V> {
            public WeakHashMap();
        }

        public class EnumMap<K extends Enum<K>, V> extends AbstractMap<K, V> implements Map<K, V> {
            @N("initClass") public EnumMap(Class<K> cls);
            @N("initFrom") public EnumMap(Map<K, ? extends V> m);
        }

        public abstract class AbstractSet<E> extends AbstractCollection<E> implements Set<E> {
            protected AbstractSet();
        }

        public class HashSet<E> extends AbstractSet<E> implements Set<E>, Cloneable, java.io.Serializable {
            public HashSet();
            @N("initCap") public HashSet(int capacity);
            @N("initCapLoad") public HashSet(int capacity, float load);
            @N("initFrom") public HashSet(Collection<? extends E> c);
            public Object clone();
        }

        public class LinkedHashSet<E> extends HashSet<E> implements SequencedSet<E> {
            public LinkedHashSet();
            @N("initCap") public LinkedHashSet(int capacity);
            @N("initFrom") public LinkedHashSet(Collection<? extends E> c);
            public E getFirst();
            public E getLast();
        }

        public class TreeSet<E> extends AbstractSet<E> implements NavigableSet<E>, Cloneable, java.io.Serializable {
            public TreeSet();
            @N("initCmp") public TreeSet(Comparator<? super E> comparator);
            @N("initFrom") public TreeSet(Collection<? extends E> c);
        }

        public abstract class EnumSet<E extends Enum<E>> extends AbstractSet<E> implements Cloneable {
            @L("J.EnumSet.of({n=1, [0]=$1})") public static <E extends Enum<E>> EnumSet<E> of(E e);
            @L("J.EnumSet.of2($1, $2)") public static <E extends Enum<E>> EnumSet<E> of(E first, E... rest);
            @L("J.EnumSet.allOf($1)") public static <E extends Enum<E>> EnumSet<E> allOf(Class<E> cls);
            @L("J.EnumSet.noneOf($1)") public static <E extends Enum<E>> EnumSet<E> noneOf(Class<E> cls);
            @L("J.EnumSet.range($1, $2)") public static <E extends Enum<E>> EnumSet<E> range(E from, E to);
            @L("J.EnumSet.complementOf($1)") public static <E extends Enum<E>> EnumSet<E> complementOf(EnumSet<E> s);
            @L("J.EnumSet.copyOf($1)") public static <E extends Enum<E>> EnumSet<E> copyOf(Collection<E> c);
        }

        public class ArrayDeque<E> extends AbstractCollection<E> implements Deque<E>, Cloneable, java.io.Serializable {
            public ArrayDeque();
            @N("initCap") public ArrayDeque(int capacity);
            @N("initFrom") public ArrayDeque(Collection<? extends E> c);
            public ArrayDeque<E> clone();
        }

        public class PriorityQueue<E> extends AbstractCollection<E> implements Queue<E>, java.io.Serializable {
            public PriorityQueue();
            @N("initCap") public PriorityQueue(int capacity);
            @N("initCmp") public PriorityQueue(Comparator<? super E> comparator);
            @N("initCapCmp") public PriorityQueue(int capacity, Comparator<? super E> comparator);
            @N("initFrom") public PriorityQueue(Collection<? extends E> c);
            public Comparator<? super E> comparator();
        }

        public final class Collections {
            @L("J.Collections.sort($1, nil)") public static <T extends Comparable<? super T>> void sort(List<T> list);
            @L("J.Collections.sort($1, $2)") public static <T> void sort(List<T> list, Comparator<? super T> c);
            @L("J.Collections.reverse($1)") public static void reverse(List<?> list);
            @L("J.Collections.shuffle($1, nil)") public static void shuffle(List<?> list);
            @L("J.Collections.shuffle($1, $2)") public static void shuffle(List<?> list, Random rnd);
            @L("J.Collections.max($1, nil)") public static <T extends Object & Comparable<? super T>> T max(Collection<? extends T> c);
            @L("J.Collections.max($1, $2)") public static <T> T max(Collection<? extends T> c, Comparator<? super T> cmp);
            @L("J.Collections.min($1, nil)") public static <T extends Object & Comparable<? super T>> T min(Collection<? extends T> c);
            @L("J.Collections.min($1, $2)") public static <T> T min(Collection<? extends T> c, Comparator<? super T> cmp);
            @L("J.Collections.frequency($1, $2)") public static int frequency(Collection<?> c, Object o);
            @L("J.Collections.unmodifiableList($1)") public static <T> List<T> unmodifiableList(List<? extends T> list);
            @L("J.Collections.unmodifiableSet($1)") public static <T> Set<T> unmodifiableSet(Set<? extends T> s);
            @L("J.Collections.unmodifiableMap($1)") public static <K, V> Map<K, V> unmodifiableMap(Map<? extends K, ? extends V> m);
            @L("J.Collections.unmodifiableCollection($1)") public static <T> Collection<T> unmodifiableCollection(Collection<? extends T> c);
            @L("J.Collections.unmodifiableMap($1)") public static <K, V> SortedMap<K, V> unmodifiableSortedMap(SortedMap<K, ? extends V> m);
            @L("$1") public static <T> List<T> synchronizedList(List<T> list);
            @L("$1") public static <K, V> Map<K, V> synchronizedMap(Map<K, V> m);
            @L("$1") public static <T> Set<T> synchronizedSet(Set<T> s);
            @L("J.List.of({n=0})") public static <T> List<T> emptyList();
            @L("J.Set.of({n=0})") public static <T> Set<T> emptySet();
            @L("J.Map.of({})") public static <K, V> Map<K, V> emptyMap();
            @L("J.List.of({n=1, [0]=$1})") public static <T> List<T> singletonList(T o);
            @L("J.Set.of({n=1, [0]=$1})") public static <T> Set<T> singleton(T o);
            @L("J.Map.of({$1, $2})") public static <K, V> Map<K, V> singletonMap(K k, V v);
            @L("J.Collections.nCopies($1, $2)") public static <T> List<T> nCopies(int n, T o);
            @L("J.Collections.swap($1, $2, $3)") public static void swap(List<?> list, int i, int j);
            @L("J.Collections.addAll($1, $2)") public static <T> boolean addAll(Collection<? super T> c, T... items);
            @L("J.Comparator.reverseOrder()") public static <T> Comparator<T> reverseOrder();
            @L("J.Comparator.reversed($1)") public static <T> Comparator<T> reverseOrder(Comparator<T> c);
            @L("J.Collections.fill($1, $2)") public static <T> void fill(List<? super T> list, T o);
            @L("J.Collections.binarySearch($1, $2, nil)") public static <T> int binarySearch(List<? extends Comparable<? super T>> list, T key);
            @L("J.Collections.binarySearch($1, $2, $3)") public static <T> int binarySearch(List<? extends T> list, T key, Comparator<? super T> c);
            @L("J.Collections.disjoint($1, $2)") public static boolean disjoint(Collection<?> a, Collection<?> b);
            @L("J.Collections.rotate($1, $2)") public static void rotate(List<?> list, int d);
            @L("J.Collections.emptyIterator()") public static <T> Iterator<T> emptyIterator();
            @L("J.Collections.list($1)") public static <T> ArrayList<T> list(Enumeration<T> e);
        }

        public interface Enumeration<E> {
            boolean hasMoreElements();
            E nextElement();
        }

        public final class Arrays {
            @L("J.Arrays.toString($1, 'I')") public static String toString(int[] a);
            @L("J.Arrays.toString($1, 'J')") public static String toString(long[] a);
            @L("J.Arrays.toString($1, 'D')") public static String toString(double[] a);
            @L("J.Arrays.toString($1, 'F')") public static String toString(float[] a);
            @L("J.Arrays.toString($1, 'C')") public static String toString(char[] a);
            @L("J.Arrays.toString($1, 'Z')") public static String toString(boolean[] a);
            @L("J.Arrays.toString($1, 'S')") public static String toString(short[] a);
            @L("J.Arrays.toString($1, 'B')") public static String toString(byte[] a);
            @L("J.Arrays.toString($1, 'L')") public static String toString(Object[] a);
            @L("J.Arrays.deepToString($1)") public static String deepToString(Object[] a);
            @L("J.Arrays.sortPrim($1)") public static void sort(int[] a);
            @L("J.Arrays.sortPrim($1)") public static void sort(long[] a);
            @L("J.Arrays.sortDouble($1)") public static void sort(double[] a);
            @L("J.Arrays.sortDouble($1)") public static void sort(float[] a);
            @L("J.Arrays.sortPrim($1)") public static void sort(char[] a);
            @L("J.Arrays.sortPrim($1)") public static void sort(short[] a);
            @L("J.Arrays.sortPrim($1)") public static void sort(byte[] a);
            @L("J.Arrays.sortPrimRange($1, $2, $3)") public static void sort(int[] a, int from, int to);
            @L("J.Arrays.sortPrimRange($1, $2, $3)") public static void sort(long[] a, int from, int to);
            @L("J.Arrays.sortPrimRange($1, $2, $3)") public static void sort(double[] a, int from, int to);
            @L("J.Arrays.sortPrimRange($1, $2, $3)") public static void sort(char[] a, int from, int to);
            @L("J.Arrays.sortObj($1, nil)") public static void sort(Object[] a);
            @L("J.Arrays.sortObjRange($1, $2, $3, nil)") public static void sort(Object[] a, int from, int to);
            @L("J.Arrays.sortObj($1, $2)") public static <T> void sort(T[] a, Comparator<? super T> c);
            @L("J.Arrays.sortObjRange($1, $2, $3, $4)") public static <T> void sort(T[] a, int from, int to, Comparator<? super T> c);
            @L("J.Arrays.sortPrim($1)") public static void parallelSort(int[] a);
            @L("J.Arrays.fill($1, $2)") public static void fill(int[] a, int v);
            @L("J.Arrays.fill($1, $2)") public static void fill(long[] a, long v);
            @L("J.Arrays.fill($1, $2)") public static void fill(double[] a, double v);
            @L("J.Arrays.fill($1, $2)") public static void fill(float[] a, float v);
            @L("J.Arrays.fill($1, $2)") public static void fill(char[] a, char v);
            @L("J.Arrays.fill($1, $2)") public static void fill(boolean[] a, boolean v);
            @L("J.Arrays.fill($1, $2)") public static void fill(short[] a, short v);
            @L("J.Arrays.fill($1, $2)") public static void fill(byte[] a, byte v);
            @L("J.Arrays.fill($1, $2)") public static void fill(Object[] a, Object v);
            @L("J.Arrays.fillRange($1, $2, $3, $4)") public static void fill(int[] a, int from, int to, int v);
            @L("J.Arrays.fillRange($1, $2, $3, $4)") public static void fill(long[] a, int from, int to, long v);
            @L("J.Arrays.fillRange($1, $2, $3, $4)") public static void fill(double[] a, int from, int to, double v);
            @L("J.Arrays.fillRange($1, $2, $3, $4)") public static void fill(char[] a, int from, int to, char v);
            @L("J.Arrays.fillRange($1, $2, $3, $4)") public static void fill(boolean[] a, int from, int to, boolean v);
            @L("J.Arrays.fillRange($1, $2, $3, $4)") public static void fill(Object[] a, int from, int to, Object v);
            @L("J.Arrays.asList($1)") public static <T> List<T> asList(T... a);
            @L("J.Arrays.copyOf($1, $2, 0)") public static int[] copyOf(int[] a, int n);
            @L("J.Arrays.copyOf($1, $2, 0)") public static long[] copyOf(long[] a, int n);
            @L("J.Arrays.copyOf($1, $2, 0)") public static double[] copyOf(double[] a, int n);
            @L("J.Arrays.copyOf($1, $2, 0)") public static float[] copyOf(float[] a, int n);
            @L("J.Arrays.copyOf($1, $2, 0)") public static char[] copyOf(char[] a, int n);
            @L("J.Arrays.copyOf($1, $2, 0)") public static short[] copyOf(short[] a, int n);
            @L("J.Arrays.copyOf($1, $2, 0)") public static byte[] copyOf(byte[] a, int n);
            @L("J.Arrays.copyOf($1, $2, false)") public static boolean[] copyOf(boolean[] a, int n);
            @L("J.Arrays.copyOf($1, $2, nil)") public static <T> T[] copyOf(T[] a, int n);
            @L("J.Arrays.copyOfRange($1, $2, $3, 0)") public static int[] copyOfRange(int[] a, int from, int to);
            @L("J.Arrays.copyOfRange($1, $2, $3, 0)") public static long[] copyOfRange(long[] a, int from, int to);
            @L("J.Arrays.copyOfRange($1, $2, $3, 0)") public static double[] copyOfRange(double[] a, int from, int to);
            @L("J.Arrays.copyOfRange($1, $2, $3, 0)") public static char[] copyOfRange(char[] a, int from, int to);
            @L("J.Arrays.copyOfRange($1, $2, $3, 0)") public static byte[] copyOfRange(byte[] a, int from, int to);
            @L("J.Arrays.copyOfRange($1, $2, $3, false)") public static boolean[] copyOfRange(boolean[] a, int from, int to);
            @L("J.Arrays.copyOfRange($1, $2, $3, nil)") public static <T> T[] copyOfRange(T[] a, int from, int to);
            @L("J.Arrays.equals($1, $2)") public static boolean equals(int[] a, int[] b);
            @L("J.Arrays.equals($1, $2)") public static boolean equals(long[] a, long[] b);
            @L("J.Arrays.equals($1, $2)") public static boolean equals(double[] a, double[] b);
            @L("J.Arrays.equals($1, $2)") public static boolean equals(char[] a, char[] b);
            @L("J.Arrays.equals($1, $2)") public static boolean equals(boolean[] a, boolean[] b);
            @L("J.Arrays.equals($1, $2)") public static boolean equals(byte[] a, byte[] b);
            @L("J.Arrays.equalsObj($1, $2)") public static boolean equals(Object[] a, Object[] b);
            @L("J.Arrays.deepEquals($1, $2)") public static boolean deepEquals(Object[] a, Object[] b);
            @L("J.Arrays.hashCode($1, 'I')") public static int hashCode(int[] a);
            @L("J.Arrays.hashCode($1, 'J')") public static int hashCode(long[] a);
            @L("J.Arrays.hashCode($1, 'D')") public static int hashCode(double[] a);
            @L("J.Arrays.hashCode($1, 'C')") public static int hashCode(char[] a);
            @L("J.Arrays.hashCode($1, 'L')") public static int hashCode(Object[] a);
            @L("J.Arrays.deepHashCode($1)") public static int deepHashCode(Object[] a);
            @L("J.Arrays.intStream($1)") public static IntStream stream(int[] a);
            @L("J.Arrays.intStreamRange($1, $2, $3)") public static IntStream stream(int[] a, int from, int to);
            @L("J.Arrays.longStream($1)") public static LongStream stream(long[] a);
            @L("J.Arrays.doubleStream($1)") public static DoubleStream stream(double[] a);
            @L("J.Arrays.objStream($1)") public static <T> Stream<T> stream(T[] a);
            @L("J.Arrays.objStreamRange($1, $2, $3)") public static <T> Stream<T> stream(T[] a, int from, int to);
            @L("J.Arrays.binarySearch($1, $2, nil)") public static int binarySearch(int[] a, int key);
            @L("J.Arrays.binarySearch($1, $2, nil)") public static int binarySearch(long[] a, long key);
            @L("J.Arrays.binarySearch($1, $2, nil)") public static int binarySearch(double[] a, double key);
            @L("J.Arrays.binarySearch($1, $2, nil)") public static int binarySearch(char[] a, char key);
            @L("J.Arrays.binarySearch($1, $2, nil)") public static int binarySearch(Object[] a, Object key);
            @L("J.Arrays.binarySearch($1, $2, $3)") public static <T> int binarySearch(T[] a, T key, Comparator<? super T> c);
            @L("J.Arrays.setAll($1, $2)") public static void setAll(int[] a, IntUnaryOperator f);
            @L("J.Arrays.setAll($1, $2)") public static void setAll(long[] a, IntToLongFunction f);
            @L("J.Arrays.setAll($1, $2)") public static void setAll(double[] a, IntToDoubleFunction f);
            @L("J.Arrays.setAll($1, $2)") public static <T> void setAll(T[] a, IntFunction<? extends T> f);
            @L("J.Arrays.mismatch($1, $2)") public static int mismatch(int[] a, int[] b);
            @L("J.Arrays.compare($1, $2)") public static int compare(int[] a, int[] b);
        }

        public final class Objects {
            @L("J.Objects.equals($1, $2)") public static boolean equals(Object a, Object b);
            @L("J.Objects.deepEquals($1, $2)") public static boolean deepEquals(Object a, Object b);
            @L("J.Objects.hash($1)") public static int hash(Object... values);
            @L("J.Objects.hashCode($1)") public static int hashCode(Object o);
            @L("J.tostr($1)") public static String toString(Object o);
            @L("J.Objects.toStringDefault($1, $2)") public static String toString(Object o, String def);
            @L("J.Objects.requireNonNull($1, nil)") public static <T> T requireNonNull(T o);
            @L("J.Objects.requireNonNull($1, $2)") public static <T> T requireNonNull(T o, String message);
            @L("J.Objects.requireNonNullSupplier($1, $2)") public static <T> T requireNonNull(T o, Supplier<String> message);
            @L("J.Objects.requireNonNullElse($1, $2)") public static <T> T requireNonNullElse(T o, T def);
            @L("J.Objects.requireNonNullElseGet($1, $2)") public static <T> T requireNonNullElseGet(T o, Supplier<? extends T> def);
            @L("($1 == nil)") public static boolean isNull(Object o);
            @L("($1 ~= nil)") public static boolean nonNull(Object o);
            @L("J.Objects.compare($1, $2, $3)") public static <T> int compare(T a, T b, Comparator<? super T> c);
            @L("J.Objects.checkIndex($1, $2)") public static int checkIndex(int index, int length);
        }

        public final class Optional<T> {
            @L("J.Optional.of($1)") public static <T> Optional<T> of(T value);
            @L("J.Optional.ofNullable($1)") public static <T> Optional<T> ofNullable(T value);
            @L("J.Optional.empty()") public static <T> Optional<T> empty();
            public boolean isPresent();
            public boolean isEmpty();
            public T get();
            public T orElse(T other);
            public T orElseGet(Supplier<? extends T> other);
            @N("orElseThrow0") public T orElseThrow();
            public <X extends Throwable> T orElseThrow(Supplier<? extends X> exceptionSupplier) throws X;
            public void ifPresent(Consumer<? super T> action);
            public void ifPresentOrElse(Consumer<? super T> action, Runnable empty);
            public <U> Optional<U> map(Function<? super T, ? extends U> f);
            public <U> Optional<U> flatMap(Function<? super T, ? extends Optional<? extends U>> f);
            public Optional<T> filter(Predicate<? super T> p);
            public Optional<T> or(Supplier<? extends Optional<? extends T>> s);
            public Stream<T> stream();
            public boolean equals(Object o);
            public int hashCode();
            public String toString();
        }

        public final class OptionalInt {
            @L("J.OptionalInt.of($1)") public static OptionalInt of(int v);
            @L("J.OptionalInt.empty()") public static OptionalInt empty();
            public boolean isPresent();
            public boolean isEmpty();
            public int getAsInt();
            public int orElse(int other);
            public int orElseGet(IntSupplier other);
            @N("orElseThrow0") public int orElseThrow();
            public <X extends Throwable> int orElseThrow(Supplier<? extends X> s) throws X;
            public void ifPresent(IntConsumer action);
            public void ifPresentOrElse(IntConsumer action, Runnable empty);
            public String toString();
        }

        public final class OptionalLong {
            @L("J.OptionalLong.of($1)") public static OptionalLong of(long v);
            @L("J.OptionalLong.empty()") public static OptionalLong empty();
            public boolean isPresent();
            public boolean isEmpty();
            public long getAsLong();
            public long orElse(long other);
            @N("orElseThrow0") public long orElseThrow();
            public void ifPresent(LongConsumer action);
            public String toString();
        }

        public final class OptionalDouble {
            @L("J.OptionalDouble.of($1)") public static OptionalDouble of(double v);
            @L("J.OptionalDouble.empty()") public static OptionalDouble empty();
            public boolean isPresent();
            public boolean isEmpty();
            public double getAsDouble();
            public double orElse(double other);
            public double orElseGet(DoubleSupplier other);
            @N("orElseThrow0") public double orElseThrow();
            public <X extends Throwable> double orElseThrow(Supplier<? extends X> s) throws X;
            public void ifPresent(DoubleConsumer action);
            public String toString();
        }

        public class Random implements java.io.Serializable {
            public Random();
            @N("initSeed") public Random(long seed);
            public void setSeed(long seed);
            public int nextInt();
            @N("nextIntBound") public int nextInt(int bound);
            @N("nextIntRange") public int nextInt(int origin, int bound);
            public long nextLong();
            @N("nextLongBound") public long nextLong(long bound);
            @N("nextLongRange") public long nextLong(long origin, long bound);
            public double nextDouble();
            @N("nextDoubleBound") public double nextDouble(double bound);
            @N("nextDoubleRange") public double nextDouble(double origin, double bound);
            public float nextFloat();
            public boolean nextBoolean();
            public double nextGaussian();
            public void nextBytes(byte[] bytes);
            public IntStream ints();
            @N("intsN") public IntStream ints(long n);
            @N("intsRange") public IntStream ints(int origin, int bound);
            @N("intsNRange") public IntStream ints(long n, int origin, int bound);
            @N("doublesN") public DoubleStream doubles(long n);
            public DoubleStream doubles();
            @N("longsN") public LongStream longs(long n);
        }

        public final class Scanner implements java.io.Closeable, Iterator<String> {
            public Scanner(java.io.InputStream in);
            @N("initString") public Scanner(String s);
            public int nextInt();
            public long nextLong();
            public double nextDouble();
            public float nextFloat();
            public boolean nextBoolean();
            public short nextShort();
            public byte nextByte();
            public String next();
            public String nextLine();
            public boolean hasNext();
            public boolean hasNextInt();
            public boolean hasNextLong();
            public boolean hasNextDouble();
            public boolean hasNextLine();
            public boolean hasNextBoolean();
            public void close();
            public Scanner useDelimiter(String pattern);
            public java.math.BigInteger nextBigInteger();
        }

        public class StringTokenizer implements Enumeration<Object> {
            public StringTokenizer(String str);
            @N("init2") public StringTokenizer(String str, String delim);
            @N("init3") public StringTokenizer(String str, String delim, boolean returnDelims);
            public boolean hasMoreTokens();
            public String nextToken();
            @N("nextTokenDelim") public String nextToken(String delim);
            public int countTokens();
            public boolean hasMoreElements();
            public Object nextElement();
        }

        public final class StringJoiner {
            public StringJoiner(CharSequence delim);
            @N("init3") public StringJoiner(CharSequence delim, CharSequence prefix, CharSequence suffix);
            @L("$0:add(J.tostr($1))") public StringJoiner add(CharSequence s);
            public String toString();
            public int length();
            public StringJoiner setEmptyValue(CharSequence s);
            public StringJoiner merge(StringJoiner other);
        }

        public final class Locale {
            @L("'US'") public static final Locale US;
            @L("'ROOT'") public static final Locale ROOT;
            @L("'ENGLISH'") public static final Locale ENGLISH;
            @L("'UK'") public static final Locale UK;
            @L("'GERMANY'") public static final Locale GERMANY;
            @L("'FRANCE'") public static final Locale FRANCE;
            @L("'US'") public static Locale getDefault();
        }

        public class NoSuchElementException extends RuntimeException {
            @N("init") public NoSuchElementException();
            @N("initMsg") public NoSuchElementException(String message);
        }
        public class ConcurrentModificationException extends RuntimeException {
            @N("init") public ConcurrentModificationException();
            @N("initMsg") public ConcurrentModificationException(String message);
        }
        public class InputMismatchException extends NoSuchElementException {
            @N("init") public InputMismatchException();
            @N("initMsg") public InputMismatchException(String message);
        }
        public class EmptyStackException extends RuntimeException {
            @N("init") public EmptyStackException();
        }
        public class MissingResourceException extends RuntimeException {
            @N("initMsg") public MissingResourceException(String message);
        }

        public final class UUID implements Comparable<UUID> {
            @L("J.UUID.randomUUID()") public static UUID randomUUID();
            public String toString();
            public int compareTo(UUID other);
        }

        public class BitSet {
            public BitSet();
            @N("initCap") public BitSet(int n);
            public void set(int i);
            @N("setValue") public void set(int i, boolean v);
            public void clear(int i);
            public boolean get(int i);
            public int cardinality();
            public int nextSetBit(int from);
            public int nextClearBit(int from);
            public int length();
            public int size();
            public boolean isEmpty();
            public void flip(int i);
            public void and(BitSet other);
            public void or(BitSet other);
            public void xor(BitSet other);
            public IntStream stream();
            public String toString();
        }

        public class Timer {
            public Timer();
        }
        """;
}
