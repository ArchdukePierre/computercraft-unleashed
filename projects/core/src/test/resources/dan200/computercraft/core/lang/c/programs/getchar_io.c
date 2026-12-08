#include <stdio.h>
#include <ctype.h>
#include <string.h>
int main(void) {
    int c, lines = 0, words = 0, chars = 0, inword = 0;
    char first[64];
    if (fgets(first, sizeof first, stdin)) {
        first[strcspn(first, "\n")] = 0;
        printf("first line: [%s]\n", first);
    }
    while ((c = getchar()) != EOF) {
        chars++;
        if (c == '\n') lines++;
        if (isspace(c)) inword = 0;
        else if (!inword) { inword = 1; words++; }
    }
    printf("%d %d %d\n", lines, words, chars);
    return 0;
}
