#include <cstdio>
#include <map>
#include <string>
int main() {
    std::map<std::string, int> stock = {{"apple", 3}, {"pear", 0}};
    for (const char* item : {"apple", "pear", "plum"}) {
        if (auto it = stock.find(item); it == stock.end()) {
            printf("%s: unknown\n", item);
        } else if (int n = it->second; n > 0) {
            printf("%s: %d left\n", item, n);
        } else {
            printf("%s: sold out\n", item);
        }
    }
    for (int i = 0; i < 4; i++) {
        switch (int sq = i * i; sq) {
            case 0: printf("zero "); break;
            case 1: printf("one "); break;
            default: printf("big %d ", sq);
        }
    }
    printf("\n");
    int values[] = {1, 2, 3};
    for (int total = 0; int v : values) {
        total += v;
        printf("%d ", total);
    }
    printf("\n");
    return 0;
}
