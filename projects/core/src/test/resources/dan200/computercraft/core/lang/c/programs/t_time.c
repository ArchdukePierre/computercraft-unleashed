#include <stdio.h>
#include <time.h>
#include <string.h>
int main(void) {
    struct tm t;
    memset(&t, 0, sizeof t);
    t.tm_year = 2024 - 1900;
    t.tm_mon = 1;
    t.tm_mday = 29;
    t.tm_hour = 13;
    t.tm_min = 5;
    t.tm_sec = 9;
    t.tm_wday = 4;
    t.tm_yday = 59;
    char buf[64];
    strftime(buf, sizeof buf, "%Y-%m-%d %H:%M:%S", &t);
    printf("%s\n", buf);
    strftime(buf, sizeof buf, "%d/%m/%y %I:%M %p %j", &t);
    printf("%s\n", buf);
    strftime(buf, sizeof buf, "%A %B %a %b %%", &t);
    printf("%s\n", buf);
    printf("%.1f\n", difftime((time_t)1000, (time_t)250));
    clock_t c = clock();
    printf("%d\n", c >= 0);
    return 0;
}
