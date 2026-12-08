#include <bits/stdc++.h>
using namespace std;

int main() {
    mt19937 g(42);
    cout << g() << " " << g() << " " << g() << "\n";
    mt19937_64 g64(7);
    cout << g64() << "\n";
    minstd_rand0 m0(1);
    cout << m0() << " " << m0() << "\n";
    mt19937 g2(123);
    uniform_int_distribution<int> d(1, 6);
    for (int i = 0; i < 10; i++) cout << d(g2) << " ";
    cout << "\n";
    vector<int> v(10);
    iota(v.begin(), v.end(), 0);
    shuffle(v.begin(), v.end(), mt19937(5));
    for (int x : v) cout << x << " ";
    cout << "\n";
    bitset<12> b(0xA5);
    cout << b << " " << b.count() << " " << b.to_ulong() << " " << (b << 3) << " " << (~b).count() << "\n";
    bitset<8> b2("10110");
    cout << b2.to_string() << " " << b2.test(1) << " " << b2.any() << "\n";
    auto d1 = chrono::milliseconds(1500);
    auto s = chrono::duration_cast<chrono::seconds>(d1);
    cout << d1.count() << " " << s.count() << " " << chrono::duration<double>(d1).count() << "\n";
    using namespace std::chrono_literals;
    auto total = 2h + 30min + 15s;
    cout << chrono::duration_cast<chrono::minutes>(total).count() << " " << total.count() << "\n";
    any a = 42;
    cout << any_cast<int>(a) << " " << a.has_value() << "\n";
    a = string("hello");
    cout << any_cast<string>(a) << "\n";
    try {
        any_cast<int>(a);
    } catch (const bad_any_cast& e) {
        cout << "bad: " << e.what() << "\n";
    }
    vector<int> src = {3, 1, 2};
    vector<int> dst;
    copy(src.begin(), src.end(), back_inserter(dst));
    copy(dst.begin(), dst.end(), ostream_iterator<int>(cout, ","));
    cout << "\n";
    istringstream in("4 5 6");
    vector<int> nums((istream_iterator<int>(in)), istream_iterator<int>());
    cout << accumulate(nums.begin(), nums.end(), 0) << "\n";
    cout << popcount(255u) << " " << bit_width(10u) << " " << has_single_bit(64u) << "\n";
    cout << numbers::pi << "\n";
    span<int> sp(src);
    cout << sp.size() << " " << sp[1] << "\n";
    return 0;
}
