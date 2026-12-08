#include <cstdio>
#include <cstddef>
using std::size_t;
template <size_t I, class H> struct HB {
    H h;
};
template <class H> struct D : HB<0, H> {
    static H& head(D& t) { return static_cast<HB<0, H>&>(t).h; }
};
template <size_t I, class H> struct E : HB<I, H> {
    static H& head(E& t) { return static_cast<HB<I, H>&>(t).h; }
};
template <size_t I, class H> struct F : HB<I, H> {
    typedef HB<I, H> B;
    static H& head(F& t) { return static_cast<B&>(t).h; }
};
int main() {
    D<int> d;
    D<int>::head(d) = 3;
    E<1, int> e;
    E<1, int>::head(e) = 4;
    F<1, int> f;
    F<1, int>::head(f) = 5;
    printf("%d\n", (int)(D<int>::head(d) + E<1, int>::head(e) * 10 + F<1, int>::head(f) * 100));
    return 0;
}
