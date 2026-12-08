#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#define BUCKETS 7
typedef struct Entry { char *key; int count; struct Entry *next; } Entry;
static unsigned hash(const char *s) {
    unsigned h = 5381;
    while (*s) h = h * 33 + (unsigned char)*s++;
    return h % BUCKETS;
}
static void add(Entry **table, const char *word) {
    unsigned h = hash(word);
    for (Entry *e = table[h]; e; e = e->next) {
        if (strcmp(e->key, word) == 0) { e->count++; return; }
    }
    Entry *e = malloc(sizeof *e);
    e->key = strdup(word);
    e->count = 1;
    e->next = table[h];
    table[h] = e;
}
int main(void) {
    Entry *table[BUCKETS] = { 0 };
    char text[] = "the quick brown fox jumps over the lazy dog the fox";
    for (char *w = strtok(text, " "); w; w = strtok(NULL, " ")) add(table, w);
    for (int b = 0; b < BUCKETS; b++) {
        printf("bucket %d:", b);
        for (Entry *e = table[b]; e; e = e->next) printf(" %s=%d", e->key, e->count);
        printf("\n");
    }
    for (int b = 0; b < BUCKETS; b++) {
        Entry *e = table[b];
        while (e) {
            Entry *n = e->next;
            free(e->key);
            free(e);
            e = n;
        }
    }
    return 0;
}
