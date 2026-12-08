#include <random>
#include <cstdio>
#include <iostream>
int main() {
    std::mt19937 g(42);
    unsigned long a = g();
    unsigned long b = g();
    unsigned long c = g();
    std::cout << a << " " << b << " " << c << "\n";
    std::mt19937 d;
    std::cout << d() << "\n";
    std::mt19937_64 h(7);
    std::cout << h() << "\n";
    std::minstd_rand0 m(1);
    unsigned long m1 = m();
    unsigned long m2 = m();
    std::cout << m1 << " " << m2 << "\n";
    std::minstd_rand mr;
    std::cout << mr() << "\n";
    std::uniform_real_distribution<double> u(0.0, 1.0);
    std::mt19937 g2(42);
    double u1 = u(g2);
    double u2 = u(g2);
    printf("%.17g %.17g\n", u1, u2);
    std::uniform_int_distribution<int> dice(1, 6);
    std::mt19937 g3(2024);
    for (int i = 0; i < 12; i++) std::cout << dice(g3) << " ";
    std::cout << "\n";
    std::normal_distribution<double> n(10.0, 2.0);
    std::mt19937 g4(7);
    for (int i = 0; i < 4; i++) printf("%.6f ", n(g4));
    printf("\n");
    std::bernoulli_distribution coin(0.3);
    std::mt19937 g5(1);
    int heads = 0;
    for (int i = 0; i < 1000; i++) heads += coin(g5);
    printf("heads=%d\n", heads);
    std::discrete_distribution<int> pick({1, 2, 7});
    std::mt19937 g6(3);
    int counts[3] = {0, 0, 0};
    for (int i = 0; i < 1000; i++) counts[pick(g6)]++;
    printf("%d %d %d\n", counts[0], counts[1], counts[2]);
    std::seed_seq seq{1, 2, 3};
    std::mt19937 g7(seq);
    std::cout << g7() << "\n";
    std::default_random_engine e(5);
    std::cout << e() << "\n";
    return 0;
}
