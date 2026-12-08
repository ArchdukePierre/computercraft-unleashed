#include <stdio.h>
#include <string.h>
int main(void) {
    const char *name = "t_file_io_data.txt";
    FILE *f = fopen(name, "wb");
    if (!f) { printf("cannot open\n"); return 1; }
    for (int i = 1; i <= 5; i++) fprintf(f, "line %d value %.2f\n", i, i * 1.5);
    fputs("last line\n", f);
    fclose(f);
    f = fopen(name, "rb");
    char line[64];
    int n = 0;
    while (fgets(line, sizeof line, f)) {
        line[strcspn(line, "\n")] = '\0';
        printf("%d: [%s]\n", ++n, line);
    }
    printf("eof %d\n", feof(f) != 0);
    rewind(f);
    int idx;
    double val;
    int got = fscanf(f, "line %d value %lf", &idx, &val);
    printf("scanned %d: %d %.2f\n", got, idx, val);
    fseek(f, 0, SEEK_END);
    long size = ftell(f);
    printf("size %ld\n", size);
    fseek(f, -10, SEEK_END);
    int c = fgetc(f);
    printf("char '%c'\n", c);
    fclose(f);
    f = fopen(name, "ab");
    fputc('X', f);
    fclose(f);
    f = fopen(name, "rb");
    char buf[256];
    size_t r = fread(buf, 1, sizeof buf, f);
    fclose(f);
    printf("read %zu last '%c'\n", r, buf[r - 1]);
    printf("remove %d\n", remove(name));
    printf("reopen %s\n", fopen(name, "r") ? "yes" : "no");
    return 0;
}
