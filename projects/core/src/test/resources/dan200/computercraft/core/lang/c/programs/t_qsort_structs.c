#include <stdio.h>
#include <stdlib.h>
#include <string.h>
typedef struct { char name[16]; int age; double score; } Person;
static int by_age(const void *a, const void *b) {
    const Person *x = a, *y = b;
    return (x->age > y->age) - (x->age < y->age);
}
static int by_name(const void *a, const void *b) { return strcmp(((const Person *)a)->name, ((const Person *)b)->name); }
static int by_score_desc(const void *a, const void *b) {
    double d = ((const Person *)b)->score - ((const Person *)a)->score;
    return d > 0 ? 1 : d < 0 ? -1 : 0;
}
static void show(const char *title, Person *p, int n) {
    printf("%s:\n", title);
    for (int i = 0; i < n; i++) printf("  %-6s %3d %6.2f\n", p[i].name, p[i].age, p[i].score);
}
int main(void) {
    Person people[] = { { "Maya", 31, 88.5 }, { "Ben", 25, 92.25 }, { "Ada", 36, 79.0 }, { "Zoe", 19, 95.75 }, { "Kai", 23, 60.5 } };
    int n = sizeof people / sizeof *people;
    qsort(people, n, sizeof *people, by_age);
    show("by age", people, n);
    qsort(people, n, sizeof *people, by_name);
    show("by name", people, n);
    qsort(people, n, sizeof *people, by_score_desc);
    show("by score", people, n);
    qsort(people, n, sizeof *people, by_name);
    Person key = { "Kai", 0, 0 };
    Person *found = bsearch(&key, people, n, sizeof *people, by_name);
    printf("found %s at %d\n", found ? found->name : "-", found ? (int)(found - people) : -1);
    strcpy(key.name, "Bob");
    printf("Bob %s\n", bsearch(&key, people, n, sizeof *people, by_name) ? "found" : "missing");
    return 0;
}
