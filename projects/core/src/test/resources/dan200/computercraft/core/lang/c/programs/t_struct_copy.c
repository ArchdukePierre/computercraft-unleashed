#include <stdio.h>
#include <string.h>
typedef struct { char name[12]; int scores[3]; } Student;
static Student curve(Student s, int bonus) {
    for (int i = 0; i < 3; i++) s.scores[i] += bonus;
    strcat(s.name, "*");
    return s;
}
static double mean(const Student *s) { return (s->scores[0] + s->scores[1] + s->scores[2]) / 3.0; }
int main(void) {
    Student a = { "ann", { 70, 80, 90 } };
    Student b = a;
    b.scores[0] = 0;
    Student c = curve(a, 5);
    printf("%s %d | %s %d | %s %d\n", a.name, a.scores[0], b.name, b.scores[0], c.name, c.scores[0]);
    printf("%.2f %.2f\n", mean(&a), mean(&c));
    Student group[3] = { a, b, c };
    group[1] = group[2];
    printf("%s %d %d\n", group[1].name, group[1].scores[2], memcmp(&group[1], &c, sizeof c) == 0);
    struct { int x; double y; } s1 = { 1, 2.5 }, s2;
    s2 = s1;
    s2.x++;
    printf("%d %.1f %d\n", s2.x, s2.y, s1.x);
    struct pair { int *p; int v; } q = { NULL, 3 };
    q.p = &q.v;
    struct pair r = q;
    *r.p = 9;
    printf("%d %d\n", q.v, r.v);
    return 0;
}
