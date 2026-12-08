#include <chrono>
#include <iostream>
int main() {
    using namespace std::chrono;
    auto d = hours(1) + minutes(30) + seconds(15);
    std::cout << duration_cast<seconds>(d).count() << ' ' << duration_cast<minutes>(d).count() << '\n';
    milliseconds ms = seconds(3) + milliseconds(250);
    std::cout << ms.count() << ' ' << duration_cast<seconds>(ms).count() << '\n';
    duration<double> secs = ms;
    std::cout << secs.count() << '\n';
    auto x = 90min;
    auto y = 2h;
    std::cout << (x < y) << ' ' << (y - x).count() << ' ' << duration_cast<hours>(x).count() << '\n';
    std::cout << microseconds(1500).count() << ' ' << duration_cast<milliseconds>(microseconds(1500)).count() << '\n';
    auto t0 = steady_clock::now();
    auto t1 = steady_clock::now();
    std::cout << (t1 >= t0) << '\n';
    nanoseconds n = 2s;
    std::cout << n.count() << '\n';
}
