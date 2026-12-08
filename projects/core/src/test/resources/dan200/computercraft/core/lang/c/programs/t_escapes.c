#include <stdio.h>
#include <string.h>
int main(void) {
    const char *s = "tab\there \"quoted\" back\\slash \x41\x42 \101\102 bell?\a";
    printf("%s\n", s);
    printf("%zu\n", strlen(s));
    const char *joined = "con" "cat" "enated";
    printf("%s %zu\n", joined, sizeof("con" "cat"));
    printf("%d %d %d %d %d\n", '\n', '\0', '\'', '\\', '\x7f');
    printf("%d %d\n", (int)sizeof('a'), (int)sizeof("abc"));
    const char *lines[] = { "first", "second", "third" };
    for (size_t i = 0; i < sizeof lines / sizeof *lines; i++) printf("%zu:%s%c", i, lines[i], i + 1 < 3 ? ',' : '\n');
    char hex[] = "\xff\xfe";
    printf("%d %d %u\n", hex[0], (unsigned char)hex[1], (unsigned)sizeof hex);
    puts("puts adds a newline");
    fputs("fputs does not\n", stdout);
    putchar('!');
    putchar('\n');
    return 0;
}
