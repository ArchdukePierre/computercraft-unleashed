#include <stdio.h>
#include <ctype.h>
enum state { START, IN_NUMBER, IN_WORD, DONE };
static const char *names[] = { "START", "IN_NUMBER", "IN_WORD", "DONE" };
int main(void) {
    const char *input = "abc 123 x9 42z  7";
    enum state st = START;
    int words = 0, numbers = 0, transitions = 0;
    const char *p = input;
    for (;;) {
        char c = *p;
        enum state next = st;
        switch (st) {
        case START:
            if (c == '\0') next = DONE;
            else if (isdigit((unsigned char)c)) { next = IN_NUMBER; numbers++; }
            else if (isalpha((unsigned char)c)) { next = IN_WORD; words++; }
            break;
        case IN_NUMBER:
            if (isdigit((unsigned char)c)) break;
            /* fall through */
        case IN_WORD:
            if (c == '\0') next = DONE;
            else if (c == ' ') next = START;
            else if (st == IN_NUMBER && isalpha((unsigned char)c)) { next = IN_WORD; words++; }
            break;
        case DONE:
            goto finished;
        }
        if (next != st) {
            transitions++;
            if (transitions <= 5) printf("%s -> %s at %d\n", names[st], names[next], (int)(p - input));
        }
        st = next;
        if (c) p++;
    }
finished:
    printf("words %d numbers %d transitions %d\n", words, numbers, transitions);
    return 0;
}
