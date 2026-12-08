#include <stdio.h>
#include <string.h>
#include <ctype.h>
static size_t my_strlen(const char *s) { const char *p = s; while (*p) p++; return (size_t)(p - s); }
static void reverse(char *s) {
    for (size_t i = 0, j = strlen(s); i + 1 < j; i++, j--) {
        char t = s[i];
        s[i] = s[j - 1];
        s[j - 1] = t;
    }
}
static int is_palindrome(const char *s) {
    const char *a = s, *b = s + strlen(s) - 1;
    while (a < b) {
        while (a < b && !isalnum((unsigned char)*a)) a++;
        while (a < b && !isalnum((unsigned char)*b)) b--;
        if (tolower((unsigned char)*a) != tolower((unsigned char)*b)) return 0;
        a++;
        b--;
    }
    return 1;
}
int main(void) {
    char buf[64] = "Hello, World";
    printf("%zu %zu\n", my_strlen(buf), strlen(buf));
    reverse(buf);
    printf("%s\n", buf);
    const char *tests[] = { "A man, a plan, a canal: Panama", "racecar", "hello", "", "No 'x' in Nixon" };
    for (int i = 0; i < 5; i++) printf("\"%s\" -> %d\n", tests[i], is_palindrome(tests[i]));
    char a[32] = "abc";
    strcat(a, "def");
    strncat(a, "ghijkl", 3);
    printf("%s %d %d %d\n", a, strcmp("abc", "abd") < 0, strncmp("abcdef", "abcxyz", 3), strcmp("b", "a") > 0);
    printf("%s|%s|%s\n", strchr(a, 'd'), strrchr("a/b/c", '/'), strstr(a, "efg"));
    printf("%zu %zu\n", strspn("123abc", "0123456789"), strcspn("hello world", " "));
    char *p = strpbrk("key=value;x", "=;");
    printf("%c %s\n", *p, p + 1);
    char copy[8];
    strncpy(copy, "truncate me", sizeof copy - 1);
    copy[sizeof copy - 1] = '\0';
    printf("[%s]\n", copy);
    return 0;
}
