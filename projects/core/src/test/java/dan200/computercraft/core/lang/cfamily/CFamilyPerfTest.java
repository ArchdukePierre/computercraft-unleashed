// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import dan200.computercraft.core.lang.Languages;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ResourceLock(CFamilyTesting.LOCK)
public class CFamilyPerfTest {
    private static long compileMillis(String language, String source) {
        var compiler = Objects.requireNonNull(Languages.byId(language));
        var t0 = System.nanoTime();
        var result = compiler.compile(source, "@/long");
        var ms = (System.nanoTime() - t0) / 1_000_000;
        assertNotNull(result.lua(), () -> "compile error: " + result.diagnostics());
        return ms;
    }

    @Test
    public void longCProgramCompilesQuickly() {
        var sb = new StringBuilder("#include <stdio.h>\n#include <string.h>\n");
        for (var i = 0; i < 1000; i++) {
            sb.append("static int f").append(i).append("(int x) {\n")
                .append("    int y = x * ").append(i).append(" + 1;\n")
                .append("    if (y % 3 == 0) y += strlen(\"abc\");\n")
                .append("    return y;\n")
                .append("}\n");
        }
        sb.append("int main(void) {\n    long total = 0;\n");
        for (var i = 0; i < 1000; i++) sb.append("    total += f").append(i).append("(").append(i).append(");\n");
        sb.append("    printf(\"%ld\\n\", total);\n    return 0;\n}\n");
        var source = sb.toString();
        assertTrue(source.lines().count() > 5000);
        compileMillis("c", source);
        var ms = compileMillis("c", source);
        assertTrue(ms < 3000, "a 6000 line C program took " + ms + " ms to compile");
    }

    @Test
    public void longCppProgramCompilesQuickly() {
        var sb = new StringBuilder("#include <iostream>\n#include <vector>\n#include <string>\n#include <map>\n");
        for (var i = 0; i < 500; i++) {
            sb.append("struct S").append(i).append(" {\n")
                .append("    std::vector<int> v;\n")
                .append("    std::string name = \"s").append(i).append("\";\n")
                .append("    int sum() const {\n")
                .append("        int s = 0;\n")
                .append("        for (int x : v) s += x;\n")
                .append("        return s + ").append(i).append(";\n")
                .append("    }\n")
                .append("};\n");
        }
        sb.append("int main() {\n    std::map<std::string, int> m;\n");
        for (var i = 0; i < 500; i++) {
            sb.append("    { S").append(i).append(" s; s.v.push_back(").append(i).append("); m[s.name] = s.sum(); }\n");
        }
        sb.append("    std::cout << m.size() << '\\n';\n}\n");
        var source = sb.toString();
        assertTrue(source.lines().count() > 5000);
        compileMillis("cpp", source);
        var ms = compileMillis("cpp", source);
        assertTrue(ms < 5000, "a 5000 line C++ program took " + ms + " ms to compile");
    }

    private static final String C_LOOPS = """
        #include <stdio.h>
        #include <string.h>
        #include <stdlib.h>
        static int add(int a, int b) { return a + b; }
        struct P { int x, y; };
        int main(void) {
            int sum = 0;
            for (int i = 0; i < 100000; i++) sum = (sum + i * 7) % 1000003;
            int calls = 0;
            for (int i = 0; i < 100000; i++) calls = add(calls, i & 3);
            static int arr[100000];
            for (int i = 0; i < 100000; i++) arr[i] = i;
            long long acc = 0;
            for (int i = 0; i < 100000; i++) acc += arr[i];
            char buf[64];
            size_t len = 0;
            for (int i = 0; i < 10000; i++) len += (size_t)sprintf(buf, "%d", i);
            struct P *ps = calloc(1000, sizeof *ps);
            for (int i = 0; i < 100000; i++) { ps[i % 1000].x += i; ps[i % 1000].y ^= i; }
            printf("%d %d %lld %zu %d\\n", sum, calls, acc, len, ps[7].x);
            free(ps);
            return 0;
        }
        """;

    private static final String CPP_LOOPS = """
        #include <iostream>
        #include <vector>
        #include <string>
        #include <map>
        #include <unordered_map>
        #include <algorithm>
        int main() {
            std::vector<int> v;
            for (int i = 0; i < 100000; i++) v.push_back(i * 3 % 1000);
            std::sort(v.begin(), v.end());
            std::string s;
            for (int i = 0; i < 20000; i++) s += static_cast<char>('a' + i % 26);
            std::map<int, int> m;
            for (int i = 0; i < 20000; i++) m[i % 5000] += i;
            std::unordered_map<int, int> um;
            for (int i = 0; i < 50000; i++) um[i % 7000]++;
            long long total = 0;
            for (int x : v) total += x;
            std::cout << total << ' ' << s.size() << ' ' << m.size() << ' ' << um.size() << '\\n';
        }
        """;

    @Test
    public void cLoopsRunQuickly() {
        CFamilyTesting.run("c", "loops.c", C_LOOPS);
        var t0 = System.nanoTime();
        var r = CFamilyTesting.run("c", "loops.c", C_LOOPS);
        var ms = (System.nanoTime() - t0) / 1_000_000;
        assertNull(r.error());
        assertEquals("545003 150000 4999950000 38890 4950700\n", r.output());
        assertTrue(ms < 20000, "C loops took " + ms + " ms");
    }

    @Test
    public void cppLoopsRunQuickly() {
        CFamilyTesting.run("cpp", "loops.cpp", CPP_LOOPS);
        var t0 = System.nanoTime();
        var r = CFamilyTesting.run("cpp", "loops.cpp", CPP_LOOPS);
        var ms = (System.nanoTime() - t0) / 1_000_000;
        assertNull(r.error());
        assertEquals("49950000 20000 5000 7000\n", r.output());
        assertTrue(ms < 30000, "C++ loops took " + ms + " ms");
    }
}
