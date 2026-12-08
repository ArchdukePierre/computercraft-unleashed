#include <stdio.h>
#include <string.h>
#include <stdlib.h>
int main(void) {
    char data[] = "name,qty,price\nbolt,120,0.05\nnut,300,0.02\nwasher,75,0.01\n";
    double total = 0;
    int row = 0;
    char *save_line = NULL;
    for (char *line = strtok(data, "\n"); line; line = strtok(NULL, "\n")) {
        if (row++ == 0) { printf("header: %s\n", line); continue; }
        char name[16];
        int qty;
        double price;
        if (sscanf(line, "%15[^,],%d,%lf", name, &qty, &price) == 3) {
            printf("%-8s %5d x %.2f = %7.2f\n", name, qty, price, qty * price);
            total += qty * price;
        }
    }
    (void)save_line;
    printf("total %.2f over %d rows\n", total, row - 1);
    char path[] = "/usr/local/share/doc";
    int depth = 0;
    for (char *part = strtok(path, "/"); part; part = strtok(NULL, "/")) printf("%d:%s ", depth++, part);
    printf("\n");
    return 0;
}
