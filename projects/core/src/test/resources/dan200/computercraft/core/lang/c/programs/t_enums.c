#include <stdio.h>
enum color { RED, GREEN = 5, BLUE, ALPHA = -1, LAST = BLUE + 10 };
typedef enum { NORTH, EAST, SOUTH, WEST } dir;
static const char *dir_name(dir d) {
    switch (d) {
    case NORTH: return "north";
    case EAST: return "east";
    case SOUTH: return "south";
    case WEST: return "west";
    }
    return "?";
}
static dir turn_right(dir d) { return (dir)((d + 1) % 4); }
int main(void) {
    printf("%d %d %d %d %d\n", RED, GREEN, BLUE, ALPHA, LAST);
    enum color c = BLUE;
    c++;
    printf("%d %zu\n", c, sizeof(enum color));
    dir d = WEST;
    for (int i = 0; i < 5; i++) {
        printf("%s ", dir_name(d));
        d = turn_right(d);
    }
    printf("\n");
    int score = 0;
    for (int k = 0; k < 6; k++) {
        switch (k) {
        case 0:
        case 1:
            score += 1;
        case 2:
            score += 10;
            break;
        case 3:
            score += 100;
            /* fall through */
        default:
            score += 1000;
        }
    }
    printf("%d\n", score);
    return 0;
}
