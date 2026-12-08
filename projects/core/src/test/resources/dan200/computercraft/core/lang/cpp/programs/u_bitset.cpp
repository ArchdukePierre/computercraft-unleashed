#include <iostream>
#include <bitset>
#include <string>
int main() {
    std::bitset<8> a(0b10110010), b(std::string("01100110"));
    std::cout << a << ' ' << b << '\n';
    std::cout << (a & b) << ' ' << (a | b) << ' ' << (a ^ b) << ' ' << ~a << '\n';
    std::cout << a.count() << ' ' << a.size() << ' ' << a.test(1) << a.test(0) << ' ' << a.any() << a.none() << a.all() << '\n';
    a.set(0);
    a.reset(7);
    a.flip(2);
    std::cout << a << ' ' << a.to_ulong() << ' ' << a.to_string() << '\n';
    std::cout << (a << 2) << ' ' << (a >> 3) << '\n';
    std::bitset<32> big(0xDEADBEEF);
    std::cout << big.count() << ' ' << big[31] << big[4] << '\n';
    std::bitset<100> sieve;
    sieve.set();
    sieve[0] = sieve[1] = false;
    for (int i = 2; i * i < 100; i++)
        if (sieve[i])
            for (int j = i * i; j < 100; j += i) sieve[j] = false;
    std::cout << sieve.count() << " primes below 100\n";
}
