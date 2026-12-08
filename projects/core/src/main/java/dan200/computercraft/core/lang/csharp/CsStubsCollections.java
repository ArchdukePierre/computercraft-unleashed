// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

final class CsStubsCollections {
    private CsStubsCollections() {
    }

    static final String SOURCE = """
        namespace System.Collections {
            public interface IEnumerable {
                IEnumerator GetEnumerator();
            }
            public interface IEnumerator {
                object Current { get; }
                bool MoveNext();
                [L("nil")] void Reset();
            }
            public interface ICollection : IEnumerable { }
            public interface IList : ICollection { }
            public interface IDictionary : ICollection { }
        }

        namespace System.Collections.Generic {
            public interface IEnumerator<out T> : System.IDisposable, System.Collections.IEnumerator {
                new T Current { get; }
            }
            public interface IEnumerable<out T> : System.Collections.IEnumerable {
                new IEnumerator<T> GetEnumerator();
            }
            public interface IReadOnlyCollection<out T> : IEnumerable<T> {
                [L("CS.count($0)")] int Count { get; }
            }
            public interface IReadOnlyList<out T> : IReadOnlyCollection<T> {
                [L("CS.listGet($0, $1)")] T this[int index] { get; }
            }
            public interface ICollection<T> : IEnumerable<T> {
                [L("CS.count($0)")] int Count { get; }
                [L("false")] bool IsReadOnly { get; }
                void Add(T item);
                bool Remove(T item);
                bool Contains(T item);
                void Clear();
                void CopyTo(T[] array, int index);
            }
            public interface IList<T> : ICollection<T>, IReadOnlyList<T> {
                [L("CS.listGet($0, $1)")] T this[int index] { get; [L("CS.listSet($0, $1, $2)")] set; }
                int IndexOf(T item);
                void Insert(int index, T item);
                void RemoveAt(int index);
            }
            public interface ISet<T> : ICollection<T> {
                [N("AddSet")] bool Add(T item);
                void UnionWith(IEnumerable<T> other);
                void IntersectWith(IEnumerable<T> other);
                void ExceptWith(IEnumerable<T> other);
                bool IsSubsetOf(IEnumerable<T> other);
                bool IsSupersetOf(IEnumerable<T> other);
                bool Overlaps(IEnumerable<T> other);
                bool SetEquals(IEnumerable<T> other);
            }
            public interface IReadOnlySet<T> : IReadOnlyCollection<T> {
                bool Contains(T item);
            }
            public interface IReadOnlyDictionary<TKey, TValue> : IReadOnlyCollection<KeyValuePair<TKey, TValue>> {
                [L("$0:get_Item($1)")] TValue this[TKey key] { get; }
                bool ContainsKey(TKey key);
                bool TryGetValue(TKey key, out TValue value);
                IEnumerable<TKey> Keys { [N("get_Keys")] get; }
                IEnumerable<TValue> Values { [N("get_Values")] get; }
            }
            public interface IDictionary<TKey, TValue> : ICollection<KeyValuePair<TKey, TValue>> {
                [L("$0:get_Item($1)")] TValue this[TKey key] { get; [L("$0:set_Item($1, $2)")] set; }
                [N("AddKV")] void Add(TKey key, TValue value);
                bool ContainsKey(TKey key);
                [N("RemoveKey")] bool Remove(TKey key);
                bool TryGetValue(TKey key, out TValue value);
                ICollection<TKey> Keys { [N("get_Keys")] get; }
                ICollection<TValue> Values { [N("get_Values")] get; }
            }
            public interface IComparer<in T> { int Compare(T x, T y); }
            public interface IEqualityComparer<in T> {
                bool Equals(T x, T y);
                int GetHashCode(T obj);
            }

            [R("CS.Comparer")]
            public abstract class Comparer<T> : IComparer<T> {
                public static Comparer<T> Default { [L("CS.Comparer.Default")] get; }
                [L("CS.Comparer.Create($1)")] public static Comparer<T> Create(System.Comparison<T> comparison);
                public abstract int Compare(T x, T y);
            }
            [R("CS.EqualityComparer")]
            public abstract class EqualityComparer<T> : IEqualityComparer<T> {
                public static EqualityComparer<T> Default { [L("CS.EqualityComparer.Default")] get; }
                public abstract bool Equals(T x, T y);
                public abstract int GetHashCode(T obj);
            }

            [R("CS.KeyValuePair")]
            public struct KeyValuePair<TKey, TValue> {
                [L("CS.KeyValuePair.new($1, $2)")] public KeyValuePair(TKey key, TValue value);
                [L("$0.Key")] public TKey Key { get; }
                [L("$0.Value")] public TValue Value { get; }
                [L("CS.KeyValuePair.Deconstruct($0, $1, $2)")] public void Deconstruct(out TKey key, out TValue value);
                [L("CS.KeyValuePair.ToString($0)")] public override string ToString();
            }
            [R("CS.KeyValuePair")]
            public static class KeyValuePair {
                [L("CS.KeyValuePair.new($1, $2)")] public static KeyValuePair<TKey, TValue> Create<TKey, TValue>(TKey key, TValue value);
            }

            [R("CS.List")]
            public class List<T> : IList<T>, IReadOnlyList<T> {
                [N("init")] public List();
                [N("initCapacity")] public List(int capacity);
                [N("initFrom")] public List(IEnumerable<T> collection);
                [L("$0.n")] public int Count { get; }
                public int Capacity { [N("get_Capacity")] get; [N("set_Capacity")] set; }
                [L("CS.List.get($0, $1)")] public T this[int index] { get; [L("CS.List.set($0, $1, $2)")] set; }
                public void Add(T item);
                public void AddRange(IEnumerable<T> items);
                public void Insert(int index, T item);
                public void InsertRange(int index, IEnumerable<T> items);
                public bool Remove(T item);
                public void RemoveAt(int index);
                public void RemoveRange(int index, int count);
                public int RemoveAll(System.Predicate<T> match);
                public void Clear();
                public bool Contains(T item);
                public int IndexOf(T item);
                [N("IndexOfFrom")] public int IndexOf(T item, int start);
                public int LastIndexOf(T item);
                public bool Exists(System.Predicate<T> match);
                public T Find(System.Predicate<T> match);
                public T FindLast(System.Predicate<T> match);
                public int FindIndex(System.Predicate<T> match);
                [N("FindIndexFrom")] public int FindIndex(int start, System.Predicate<T> match);
                public int FindLastIndex(System.Predicate<T> match);
                public List<T> FindAll(System.Predicate<T> match);
                public bool TrueForAll(System.Predicate<T> match);
                public void ForEach(System.Action<T> action);
                public void Sort();
                [N("SortCmp")] public void Sort(System.Comparison<T> comparison);
                [N("SortComparer")] public void Sort(IComparer<T> comparer);
                [N("SortRange")] public void Sort(int index, int count, IComparer<T> comparer);
                public void Reverse();
                [N("ReverseRange")] public void Reverse(int index, int count);
                public List<T> GetRange(int index, int count);
                [L("$0:Slice($1, $2)")] public List<T> Slice(int start, int length);
                public T[] ToArray();
                public int BinarySearch(T item);
                [N("BinarySearchCmp")] public int BinarySearch(T item, IComparer<T> comparer);
                public List<TOutput> ConvertAll<TOutput>(System.Converter<T, TOutput> converter);
                public void CopyTo(T[] array, int index);
                [N("CopyToStart")] public void CopyTo(T[] array);
                public System.Collections.ObjectModel.ReadOnlyCollection<T> AsReadOnly();
                public void TrimExcess();
                public int EnsureCapacity(int capacity);
                public IEnumerator<T> GetEnumerator();
            }

            [R("CS.Dictionary")]
            public class Dictionary<TKey, TValue> : IDictionary<TKey, TValue>, IReadOnlyDictionary<TKey, TValue> {
                [N("init")] public Dictionary();
                [N("initCapacity")] public Dictionary(int capacity);
                [N("initFrom")] public Dictionary(IDictionary<TKey, TValue> other);
                [N("initFromEnum")] public Dictionary(IEnumerable<KeyValuePair<TKey, TValue>> other);
                [N("initComparer")] public Dictionary(IEqualityComparer<TKey> comparer);
                [L("$0.count")] public int Count { get; }
                [L("$0:get_Item($1)")] public TValue this[TKey key] { get; [L("$0:set_Item($1, $2)")] set; }
                public ICollection<TKey> Keys { [N("get_Keys")] get; }
                public ICollection<TValue> Values { [N("get_Values")] get; }
                [N("AddKV")] public void Add(TKey key, TValue value);
                public bool TryAdd(TKey key, TValue value);
                [N("RemoveKey")] public bool Remove(TKey key);
                [N("RemoveOut")] public bool Remove(TKey key, out TValue value);
                public bool ContainsKey(TKey key);
                public bool ContainsValue(TValue value);
                public bool TryGetValue(TKey key, out TValue value);
                [L("CS.Dictionary.GetValueOrDefault($0, $1, $D)")] public TValue GetValueOrDefault(TKey key);
                [L("CS.Dictionary.GetValueOrDefault($0, $1, $2)")] public TValue GetValueOrDefault(TKey key, TValue defaultValue);
                public void Clear();
                public int EnsureCapacity(int capacity);
                public void TrimExcess();
                public IEnumerator<KeyValuePair<TKey, TValue>> GetEnumerator();
                [R("CS.DictKeys")]
                public sealed class KeyCollection : ICollection<TKey>, IReadOnlyCollection<TKey> {
                    [L("$0.d.count")] public int Count { get; }
                    public bool Contains(TKey key);
                    public IEnumerator<TKey> GetEnumerator();
                    public void CopyTo(TKey[] array, int index);
                }
                [R("CS.DictValues")]
                public sealed class ValueCollection : ICollection<TValue>, IReadOnlyCollection<TValue> {
                    [L("$0.d.count")] public int Count { get; }
                    public IEnumerator<TValue> GetEnumerator();
                    public void CopyTo(TValue[] array, int index);
                }
            }

            [R("CS.HashSet")]
            public class HashSet<T> : ISet<T>, IReadOnlySet<T> {
                [N("init")] public HashSet();
                [N("initFrom")] public HashSet(IEnumerable<T> collection);
                [N("initComparer")] public HashSet(IEqualityComparer<T> comparer);
                [N("initCapacity")] public HashSet(int capacity);
                [L("$0.count")] public int Count { get; }
                [N("AddSet")] public bool Add(T item);
                public bool Remove(T item);
                public bool Contains(T item);
                public void Clear();
                public void UnionWith(IEnumerable<T> other);
                public void IntersectWith(IEnumerable<T> other);
                public void ExceptWith(IEnumerable<T> other);
                public void SymmetricExceptWith(IEnumerable<T> other);
                public bool IsSubsetOf(IEnumerable<T> other);
                public bool IsSupersetOf(IEnumerable<T> other);
                public bool IsProperSubsetOf(IEnumerable<T> other);
                public bool IsProperSupersetOf(IEnumerable<T> other);
                public bool Overlaps(IEnumerable<T> other);
                public bool SetEquals(IEnumerable<T> other);
                public int RemoveWhere(System.Predicate<T> match);
                public bool TryGetValue(T equalValue, out T actualValue);
                public void CopyTo(T[] array, int index);
                public IEnumerator<T> GetEnumerator();
            }

            [R("CS.SortedSet")]
            public class SortedSet<T> : ISet<T>, IReadOnlySet<T> {
                [N("init")] public SortedSet();
                [N("initFrom")] public SortedSet(IEnumerable<T> collection);
                [N("initComparer")] public SortedSet(IComparer<T> comparer);
                [N("initFromComparer")] public SortedSet(IEnumerable<T> collection, IComparer<T> comparer);
                [L("$0:get_Count()")] public int Count { get; }
                public T Min { [N("get_Min")] get; }
                public T Max { [N("get_Max")] get; }
                [N("AddSet")] public bool Add(T item);
                public bool Remove(T item);
                public bool Contains(T item);
                public void Clear();
                public void UnionWith(IEnumerable<T> other);
                public void IntersectWith(IEnumerable<T> other);
                public void ExceptWith(IEnumerable<T> other);
                public bool IsSubsetOf(IEnumerable<T> other);
                public bool IsSupersetOf(IEnumerable<T> other);
                public bool Overlaps(IEnumerable<T> other);
                public bool SetEquals(IEnumerable<T> other);
                public int RemoveWhere(System.Predicate<T> match);
                public SortedSet<T> GetViewBetween(T lower, T upper);
                public IEnumerable<T> Reverse();
                public void CopyTo(T[] array, int index);
                public IEnumerator<T> GetEnumerator();
            }

            [R("CS.SortedDictionary")]
            public class SortedDictionary<TKey, TValue> : IDictionary<TKey, TValue>, IReadOnlyDictionary<TKey, TValue> {
                [N("init")] public SortedDictionary();
                [N("initComparer")] public SortedDictionary(IComparer<TKey> comparer);
                [N("initFrom")] public SortedDictionary(IDictionary<TKey, TValue> other);
                [L("$0:get_Count()")] public int Count { get; }
                [L("$0:get_Item($1)")] public TValue this[TKey key] { get; [L("$0:set_Item($1, $2)")] set; }
                public ICollection<TKey> Keys { [N("get_Keys")] get; }
                public ICollection<TValue> Values { [N("get_Values")] get; }
                [N("AddKV")] public void Add(TKey key, TValue value);
                [N("RemoveKey")] public bool Remove(TKey key);
                public bool ContainsKey(TKey key);
                public bool ContainsValue(TValue value);
                public bool TryGetValue(TKey key, out TValue value);
                public bool TryAdd(TKey key, TValue value);
                public void Clear();
                public IEnumerator<KeyValuePair<TKey, TValue>> GetEnumerator();
            }

            [R("CS.SortedList")]
            public class SortedList<TKey, TValue> : IDictionary<TKey, TValue>, IReadOnlyDictionary<TKey, TValue> {
                [N("init")] public SortedList();
                [N("initComparer")] public SortedList(IComparer<TKey> comparer);
                [L("$0:get_Count()")] public int Count { get; }
                [L("$0:get_Item($1)")] public TValue this[TKey key] { get; [L("$0:set_Item($1, $2)")] set; }
                public IList<TKey> Keys { [N("get_Keys")] get; }
                public IList<TValue> Values { [N("get_Values")] get; }
                [N("AddKV")] public void Add(TKey key, TValue value);
                [N("RemoveKey")] public bool Remove(TKey key);
                public void RemoveAt(int index);
                public bool ContainsKey(TKey key);
                public bool ContainsValue(TValue value);
                public bool TryGetValue(TKey key, out TValue value);
                public int IndexOfKey(TKey key);
                public int IndexOfValue(TValue value);
                public TKey GetKeyAtIndex(int index);
                public TValue GetValueAtIndex(int index);
                public void Clear();
                public IEnumerator<KeyValuePair<TKey, TValue>> GetEnumerator();
            }

            [R("CS.Queue")]
            public class Queue<T> : IEnumerable<T>, IReadOnlyCollection<T> {
                [N("init")] public Queue();
                [N("initFrom")] public Queue(IEnumerable<T> collection);
                [N("init")] public Queue(int capacity);
                [L("$0:get_Count()")] public int Count { get; }
                public void Enqueue(T item);
                public T Dequeue();
                public T Peek();
                public bool TryDequeue(out T result);
                public bool TryPeek(out T result);
                public bool Contains(T item);
                public void Clear();
                public T[] ToArray();
                public IEnumerator<T> GetEnumerator();
            }

            [R("CS.Stack")]
            public class Stack<T> : IEnumerable<T>, IReadOnlyCollection<T> {
                [N("init")] public Stack();
                [N("initFrom")] public Stack(IEnumerable<T> collection);
                [N("init")] public Stack(int capacity);
                [L("$0.n")] public int Count { get; }
                public void Push(T item);
                public T Pop();
                public T Peek();
                public bool TryPop(out T result);
                public bool TryPeek(out T result);
                public bool Contains(T item);
                public void Clear();
                public T[] ToArray();
                public IEnumerator<T> GetEnumerator();
            }

            [R("CS.LinkedList")]
            public class LinkedList<T> : ICollection<T>, IReadOnlyCollection<T> {
                [N("init")] public LinkedList();
                [N("initFrom")] public LinkedList(IEnumerable<T> collection);
                [L("$0.count")] public int Count { get; }
                public LinkedListNode<T> First { [N("get_First")] get; }
                public LinkedListNode<T> Last { [N("get_Last")] get; }
                public LinkedListNode<T> AddFirst(T value);
                public LinkedListNode<T> AddLast(T value);
                public LinkedListNode<T> AddBefore(LinkedListNode<T> node, T value);
                public LinkedListNode<T> AddAfter(LinkedListNode<T> node, T value);
                [L("$0:AddLast($1)")] void ICollection<T>.Add(T value);
                public bool Remove(T value);
                [N("RemoveNode")] public void Remove(LinkedListNode<T> node);
                public void RemoveFirst();
                public void RemoveLast();
                public LinkedListNode<T> Find(T value);
                public LinkedListNode<T> FindLast(T value);
                public bool Contains(T value);
                public void Clear();
                public void CopyTo(T[] array, int index);
                public IEnumerator<T> GetEnumerator();
            }
            [R("CS.LinkedListNode")]
            public sealed class LinkedListNode<T> {
                [N("init")] public LinkedListNode(T value);
                public T Value { [L("$0.value")] get; [L("CS.LinkedListNode.setValue($0, $1)")] set; }
                public LinkedListNode<T> Next { [N("get_Next")] get; }
                public LinkedListNode<T> Previous { [N("get_Previous")] get; }
                public LinkedList<T> List { [N("get_List")] get; }
            }

            [R("CS.PriorityQueue")]
            public class PriorityQueue<TElement, TPriority> {
                [N("init")] public PriorityQueue();
                [N("initComparer")] public PriorityQueue(IComparer<TPriority> comparer);
                [N("init")] public PriorityQueue(int capacity);
                [L("$0.n")] public int Count { get; }
                public void Enqueue(TElement element, TPriority priority);
                public TElement Dequeue();
                public TElement Peek();
                public bool TryDequeue(out TElement element, out TPriority priority);
                public bool TryPeek(out TElement element, out TPriority priority);
                public TElement EnqueueDequeue(TElement element, TPriority priority);
                public void EnqueueRange(IEnumerable<(TElement Element, TPriority Priority)> items);
                public void Clear();
                public UnorderedItemsCollection UnorderedItems { [N("get_UnorderedItems")] get; }
                [R("CS.PQItems")]
                public sealed class UnorderedItemsCollection : IReadOnlyCollection<(TElement Element, TPriority Priority)> {
                    public IEnumerator<(TElement Element, TPriority Priority)> GetEnumerator();
                }
            }

            public class KeyNotFoundException : System.SystemException {
                [N("init")] public KeyNotFoundException();
                [N("initMsg")] public KeyNotFoundException(string message);
            }
        }

        namespace System.Collections.ObjectModel {
            [R("CS.ReadOnlyCollection")]
            public class ReadOnlyCollection<T> : System.Collections.Generic.IList<T>, System.Collections.Generic.IReadOnlyList<T> {
                [L("$0.list.n")] public int Count { get; }
                [L("CS.List.get($0.list, $1)")] public T this[int index] { get; }
                public bool Contains(T item);
                public int IndexOf(T item);
                public System.Collections.Generic.IEnumerator<T> GetEnumerator();
            }
        }

        namespace System.Linq {
            public interface IGrouping<out TKey, out TElement> : System.Collections.Generic.IEnumerable<TElement> {
                [L("$0.Key")] TKey Key { get; }
            }
            public interface IOrderedEnumerable<out TElement> : System.Collections.Generic.IEnumerable<TElement> { }
            public interface ILookup<TKey, TElement> : System.Collections.Generic.IEnumerable<IGrouping<TKey, TElement>> {
                [L("$0:get_Item($1)")] System.Collections.Generic.IEnumerable<TElement> this[TKey key] { get; }
                [L("$0:get_Count()")] int Count { get; }
                bool Contains(TKey key);
            }

            [R("CS.Linq")]
            public static class Enumerable {
                [L("CS.Linq.Where($1, $2)")] public static System.Collections.Generic.IEnumerable<T> Where<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, bool> predicate);
                [L("CS.Linq.WhereI($1, $2)")] public static System.Collections.Generic.IEnumerable<T> Where<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, int, bool> predicate);
                [L("CS.Linq.Select($1, $2)")] public static System.Collections.Generic.IEnumerable<R> Select<T, R>(this System.Collections.Generic.IEnumerable<T> source, Func<T, R> selector);
                [L("CS.Linq.SelectI($1, $2)")] public static System.Collections.Generic.IEnumerable<R> Select<T, R>(this System.Collections.Generic.IEnumerable<T> source, Func<T, int, R> selector);
                [L("CS.Linq.SelectMany($1, $2)")] public static System.Collections.Generic.IEnumerable<R> SelectMany<T, R>(this System.Collections.Generic.IEnumerable<T> source, Func<T, System.Collections.Generic.IEnumerable<R>> selector);
                [L("CS.Linq.SelectMany2($1, $2, $3)")] public static System.Collections.Generic.IEnumerable<R> SelectMany<T, C, R>(this System.Collections.Generic.IEnumerable<T> source, Func<T, System.Collections.Generic.IEnumerable<C>> collection, Func<T, C, R> result);
                [L("CS.Linq.OrderBy($1, $2, false)")] public static IOrderedEnumerable<T> OrderBy<T, K>(this System.Collections.Generic.IEnumerable<T> source, Func<T, K> key);
                [L("CS.Linq.OrderByCmp($1, $2, $3, false)")] public static IOrderedEnumerable<T> OrderBy<T, K>(this System.Collections.Generic.IEnumerable<T> source, Func<T, K> key, System.Collections.Generic.IComparer<K> comparer);
                [L("CS.Linq.OrderBy($1, $2, true)")] public static IOrderedEnumerable<T> OrderByDescending<T, K>(this System.Collections.Generic.IEnumerable<T> source, Func<T, K> key);
                [L("CS.Linq.OrderByCmp($1, $2, $3, true)")] public static IOrderedEnumerable<T> OrderByDescending<T, K>(this System.Collections.Generic.IEnumerable<T> source, Func<T, K> key, System.Collections.Generic.IComparer<K> comparer);
                [L("CS.Linq.ThenBy($1, $2, false)")] public static IOrderedEnumerable<T> ThenBy<T, K>(this IOrderedEnumerable<T> source, Func<T, K> key);
                [L("CS.Linq.ThenBy($1, $2, true)")] public static IOrderedEnumerable<T> ThenByDescending<T, K>(this IOrderedEnumerable<T> source, Func<T, K> key);
                [L("CS.Linq.Order($1, false)")] public static IOrderedEnumerable<T> Order<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.Order($1, true)")] public static IOrderedEnumerable<T> OrderDescending<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.GroupBy($1, $2, nil)")] public static System.Collections.Generic.IEnumerable<IGrouping<K, T>> GroupBy<T, K>(this System.Collections.Generic.IEnumerable<T> source, Func<T, K> key);
                [L("CS.Linq.GroupBy($1, $2, $3)")] public static System.Collections.Generic.IEnumerable<IGrouping<K, E>> GroupBy<T, K, E>(this System.Collections.Generic.IEnumerable<T> source, Func<T, K> key, Func<T, E> element);
                [L("CS.Linq.GroupByResult($1, $2, $3)")] public static System.Collections.Generic.IEnumerable<R> GroupBy<T, K, R>(this System.Collections.Generic.IEnumerable<T> source, Func<T, K> key, Func<K, System.Collections.Generic.IEnumerable<T>, R> result);
                [L("CS.Linq.ToLookup($1, $2, nil)")] public static ILookup<K, T> ToLookup<T, K>(this System.Collections.Generic.IEnumerable<T> source, Func<T, K> key);
                [L("CS.Linq.ToList($1)")] public static System.Collections.Generic.List<T> ToList<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.ToArray($1)")] public static T[] ToArray<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.ToDictionary($1, $2, nil)")] public static System.Collections.Generic.Dictionary<K, T> ToDictionary<T, K>(this System.Collections.Generic.IEnumerable<T> source, Func<T, K> key);
                [L("CS.Linq.ToDictionary($1, $2, $3)")] public static System.Collections.Generic.Dictionary<K, V> ToDictionary<T, K, V>(this System.Collections.Generic.IEnumerable<T> source, Func<T, K> key, Func<T, V> value);
                [L("CS.Linq.ToDictionaryKV($1)")] public static System.Collections.Generic.Dictionary<K, V> ToDictionary<K, V>(this System.Collections.Generic.IEnumerable<System.Collections.Generic.KeyValuePair<K, V>> source);
                [L("CS.Linq.ToHashSet($1)")] public static System.Collections.Generic.HashSet<T> ToHashSet<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.First($1, nil)")] public static T First<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.First($1, $2)")] public static T First<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, bool> predicate);
                [L("CS.Linq.FirstOrDefault($1, nil, $D)")] public static T FirstOrDefault<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.FirstOrDefault($1, $2, $D)")] public static T FirstOrDefault<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, bool> predicate);
                [L("CS.Linq.FirstOrDefault($1, nil, $2)")] public static T FirstOrDefault<T>(this System.Collections.Generic.IEnumerable<T> source, T defaultValue);
                [L("CS.Linq.Last($1, nil)")] public static T Last<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.Last($1, $2)")] public static T Last<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, bool> predicate);
                [L("CS.Linq.LastOrDefault($1, nil, $D)")] public static T LastOrDefault<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.LastOrDefault($1, $2, $D)")] public static T LastOrDefault<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, bool> predicate);
                [L("CS.Linq.Single($1, nil)")] public static T Single<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.Single($1, $2)")] public static T Single<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, bool> predicate);
                [L("CS.Linq.SingleOrDefault($1, nil, $D)")] public static T SingleOrDefault<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.SingleOrDefault($1, $2, $D)")] public static T SingleOrDefault<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, bool> predicate);
                [L("CS.Linq.ElementAt($1, $2)")] public static T ElementAt<T>(this System.Collections.Generic.IEnumerable<T> source, int index);
                [L("CS.Linq.ElementAtOrDefault($1, $2, $D)")] public static T ElementAtOrDefault<T>(this System.Collections.Generic.IEnumerable<T> source, int index);
                [L("CS.Linq.Any($1, nil)")] public static bool Any<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.Any($1, $2)")] public static bool Any<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, bool> predicate);
                [L("CS.Linq.All($1, $2)")] public static bool All<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, bool> predicate);
                [L("CS.Linq.Count($1, nil)")] public static int Count<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.Count($1, $2)")] public static int Count<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, bool> predicate);
                [L("CS.Linq.Count($1, nil)")] public static long LongCount<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.Contains($1, $2)")] public static bool Contains<T>(this System.Collections.Generic.IEnumerable<T> source, T value);
                [L("CS.Linq.SumI($1, nil)")] public static int Sum(this System.Collections.Generic.IEnumerable<int> source);
                [L("CS.Linq.SumL($1, nil)")] public static long Sum(this System.Collections.Generic.IEnumerable<long> source);
                [L("CS.Linq.SumD($1, nil)")] public static double Sum(this System.Collections.Generic.IEnumerable<double> source);
                [L("CS.Linq.SumF($1, nil)")] public static float Sum(this System.Collections.Generic.IEnumerable<float> source);
                [L("CS.Linq.SumM($1, nil)")] public static decimal Sum(this System.Collections.Generic.IEnumerable<decimal> source);
                [L("CS.Linq.SumI($1, $2)")] public static int Sum<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, int> selector);
                [L("CS.Linq.SumL($1, $2)")] public static long Sum<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, long> selector);
                [L("CS.Linq.SumD($1, $2)")] public static double Sum<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, double> selector);
                [L("CS.Linq.SumF($1, $2)")] public static float Sum<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, float> selector);
                [L("CS.Linq.SumM($1, $2)")] public static decimal Sum<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, decimal> selector);
                [L("CS.Linq.AverageI($1, nil)")] public static double Average(this System.Collections.Generic.IEnumerable<int> source);
                [L("CS.Linq.AverageL($1, nil)")] public static double Average(this System.Collections.Generic.IEnumerable<long> source);
                [L("CS.Linq.AverageD($1, nil)")] public static double Average(this System.Collections.Generic.IEnumerable<double> source);
                [L("CS.Linq.AverageM($1, nil)")] public static decimal Average(this System.Collections.Generic.IEnumerable<decimal> source);
                [L("CS.Linq.AverageI($1, $2)")] public static double Average<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, int> selector);
                [L("CS.Linq.AverageL($1, $2)")] public static double Average<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, long> selector);
                [L("CS.Linq.AverageD($1, $2)")] public static double Average<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, double> selector);
                [L("CS.Linq.AverageM($1, $2)")] public static decimal Average<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, decimal> selector);
                [L("CS.Linq.Min($1, nil, 0)")] public static int Min(this System.Collections.Generic.IEnumerable<int> source);
                [L("CS.Linq.Min($1, nil, 0)")] public static long Min(this System.Collections.Generic.IEnumerable<long> source);
                [L("CS.Linq.Min($1, nil, 0)")] public static double Min(this System.Collections.Generic.IEnumerable<double> source);
                [L("CS.Linq.Min($1, nil, 0)")] public static decimal Min(this System.Collections.Generic.IEnumerable<decimal> source);
                [L("CS.Linq.Min($1, nil, $D)")] public static T Min<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.Min($1, $2, 0)")] public static int Min<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, int> selector);
                [L("CS.Linq.Min($1, $2, 0)")] public static long Min<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, long> selector);
                [L("CS.Linq.Min($1, $2, 0)")] public static double Min<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, double> selector);
                [L("CS.Linq.Min($1, $2, 0)")] public static decimal Min<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, decimal> selector);
                [L("CS.Linq.Min($1, $2, $D)")] public static R Min<T, R>(this System.Collections.Generic.IEnumerable<T> source, Func<T, R> selector);
                [L("CS.Linq.Max($1, nil, 0)")] public static int Max(this System.Collections.Generic.IEnumerable<int> source);
                [L("CS.Linq.Max($1, nil, 0)")] public static long Max(this System.Collections.Generic.IEnumerable<long> source);
                [L("CS.Linq.Max($1, nil, 0)")] public static double Max(this System.Collections.Generic.IEnumerable<double> source);
                [L("CS.Linq.Max($1, nil, 0)")] public static decimal Max(this System.Collections.Generic.IEnumerable<decimal> source);
                [L("CS.Linq.Max($1, nil, $D)")] public static T Max<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.Max($1, $2, 0)")] public static int Max<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, int> selector);
                [L("CS.Linq.Max($1, $2, 0)")] public static long Max<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, long> selector);
                [L("CS.Linq.Max($1, $2, 0)")] public static double Max<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, double> selector);
                [L("CS.Linq.Max($1, $2, 0)")] public static decimal Max<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, decimal> selector);
                [L("CS.Linq.Max($1, $2, $D)")] public static R Max<T, R>(this System.Collections.Generic.IEnumerable<T> source, Func<T, R> selector);
                [L("CS.Linq.MinBy($1, $2)")] public static T MinBy<T, K>(this System.Collections.Generic.IEnumerable<T> source, Func<T, K> key);
                [L("CS.Linq.MaxBy($1, $2)")] public static T MaxBy<T, K>(this System.Collections.Generic.IEnumerable<T> source, Func<T, K> key);
                [L("CS.Linq.Aggregate1($1, $2)")] public static T Aggregate<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, T, T> func);
                [L("CS.Linq.Aggregate2($1, $2, $3)")] public static A Aggregate<T, A>(this System.Collections.Generic.IEnumerable<T> source, A seed, Func<A, T, A> func);
                [L("CS.Linq.Aggregate3($1, $2, $3, $4)")] public static R Aggregate<T, A, R>(this System.Collections.Generic.IEnumerable<T> source, A seed, Func<A, T, A> func, Func<A, R> result);
                [L("CS.Linq.Distinct($1)")] public static System.Collections.Generic.IEnumerable<T> Distinct<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.DistinctBy($1, $2)")] public static System.Collections.Generic.IEnumerable<T> DistinctBy<T, K>(this System.Collections.Generic.IEnumerable<T> source, Func<T, K> key);
                [L("CS.Linq.Take($1, $2)")] public static System.Collections.Generic.IEnumerable<T> Take<T>(this System.Collections.Generic.IEnumerable<T> source, int count);
                [L("CS.Linq.Skip($1, $2)")] public static System.Collections.Generic.IEnumerable<T> Skip<T>(this System.Collections.Generic.IEnumerable<T> source, int count);
                [L("CS.Linq.TakeWhile($1, $2)")] public static System.Collections.Generic.IEnumerable<T> TakeWhile<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, bool> predicate);
                [L("CS.Linq.SkipWhile($1, $2)")] public static System.Collections.Generic.IEnumerable<T> SkipWhile<T>(this System.Collections.Generic.IEnumerable<T> source, Func<T, bool> predicate);
                [L("CS.Linq.TakeLast($1, $2)")] public static System.Collections.Generic.IEnumerable<T> TakeLast<T>(this System.Collections.Generic.IEnumerable<T> source, int count);
                [L("CS.Linq.SkipLast($1, $2)")] public static System.Collections.Generic.IEnumerable<T> SkipLast<T>(this System.Collections.Generic.IEnumerable<T> source, int count);
                [L("CS.Linq.Zip($1, $2, nil)")] public static System.Collections.Generic.IEnumerable<(T First, U Second)> Zip<T, U>(this System.Collections.Generic.IEnumerable<T> first, System.Collections.Generic.IEnumerable<U> second);
                [L("CS.Linq.Zip($1, $2, $3)")] public static System.Collections.Generic.IEnumerable<R> Zip<T, U, R>(this System.Collections.Generic.IEnumerable<T> first, System.Collections.Generic.IEnumerable<U> second, Func<T, U, R> result);
                [L("CS.Linq.Concat($1, $2)")] public static System.Collections.Generic.IEnumerable<T> Concat<T>(this System.Collections.Generic.IEnumerable<T> first, System.Collections.Generic.IEnumerable<T> second);
                [L("CS.Linq.Union($1, $2)")] public static System.Collections.Generic.IEnumerable<T> Union<T>(this System.Collections.Generic.IEnumerable<T> first, System.Collections.Generic.IEnumerable<T> second);
                [L("CS.Linq.Intersect($1, $2)")] public static System.Collections.Generic.IEnumerable<T> Intersect<T>(this System.Collections.Generic.IEnumerable<T> first, System.Collections.Generic.IEnumerable<T> second);
                [L("CS.Linq.Except($1, $2)")] public static System.Collections.Generic.IEnumerable<T> Except<T>(this System.Collections.Generic.IEnumerable<T> first, System.Collections.Generic.IEnumerable<T> second);
                [L("CS.Linq.Reverse($1)")] public static System.Collections.Generic.IEnumerable<T> Reverse<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.Chunk($1, $2)")] public static System.Collections.Generic.IEnumerable<T[]> Chunk<T>(this System.Collections.Generic.IEnumerable<T> source, int size);
                [L("CS.Linq.Append($1, $2)")] public static System.Collections.Generic.IEnumerable<T> Append<T>(this System.Collections.Generic.IEnumerable<T> source, T element);
                [L("CS.Linq.Prepend($1, $2)")] public static System.Collections.Generic.IEnumerable<T> Prepend<T>(this System.Collections.Generic.IEnumerable<T> source, T element);
                [L("CS.Linq.Cast($1)")] public static System.Collections.Generic.IEnumerable<T> Cast<T>(this System.Collections.IEnumerable source);
                [L("CS.Linq.OfType($1, typeof(T))")] public static System.Collections.Generic.IEnumerable<T> OfType<T>(this System.Collections.IEnumerable source);
                [L("CS.Linq.SequenceEqual($1, $2)")] public static bool SequenceEqual<T>(this System.Collections.Generic.IEnumerable<T> first, System.Collections.Generic.IEnumerable<T> second);
                [L("CS.Linq.DefaultIfEmpty($1, $D)")] public static System.Collections.Generic.IEnumerable<T> DefaultIfEmpty<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.DefaultIfEmpty($1, $2)")] public static System.Collections.Generic.IEnumerable<T> DefaultIfEmpty<T>(this System.Collections.Generic.IEnumerable<T> source, T value);
                [L("CS.Linq.Join($1, $2, $3, $4, $5)")] public static System.Collections.Generic.IEnumerable<R> Join<O, I, K, R>(this System.Collections.Generic.IEnumerable<O> outer, System.Collections.Generic.IEnumerable<I> inner, Func<O, K> outerKey, Func<I, K> innerKey, Func<O, I, R> result);
                [L("CS.Linq.GroupJoin($1, $2, $3, $4, $5)")] public static System.Collections.Generic.IEnumerable<R> GroupJoin<O, I, K, R>(this System.Collections.Generic.IEnumerable<O> outer, System.Collections.Generic.IEnumerable<I> inner, Func<O, K> outerKey, Func<I, K> innerKey, Func<O, System.Collections.Generic.IEnumerable<I>, R> result);
                [L("CS.Linq.AsEnumerable($1)")] public static System.Collections.Generic.IEnumerable<T> AsEnumerable<T>(this System.Collections.Generic.IEnumerable<T> source);
                [L("CS.Linq.Range($1, $2)")] public static System.Collections.Generic.IEnumerable<int> Range(int start, int count);
                [L("CS.Linq.Repeat($1, $2)")] public static System.Collections.Generic.IEnumerable<T> Repeat<T>(T element, int count);
                [L("CS.Linq.Empty()")] public static System.Collections.Generic.IEnumerable<T> Empty<T>();
            }
        }
        """;
}
