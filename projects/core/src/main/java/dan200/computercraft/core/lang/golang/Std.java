// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import org.jspecify.annotations.Nullable;

import java.util.Set;

final class Std {
    private Std() {
    }

    private static final Set<String> REAL_GO = Set.of(
        "archive/tar", "archive/zip", "bytes", "compress/gzip", "context", "crypto/md5", "crypto/rand", "crypto/sha1",
        "crypto/sha256", "database/sql", "embed", "encoding/base64", "encoding/binary", "encoding/csv", "encoding/hex",
        "encoding/xml", "flag", "go/ast", "hash", "hash/crc32", "hash/fnv", "html", "html/template", "image", "io/fs",
        "io/ioutil", "iter", "log", "math/big", "math/cmplx", "mime", "net", "net/http", "net/url", "os/exec",
        "os/signal", "path", "path/filepath", "reflect", "runtime", "strings", "syscall", "testing", "text/tabwriter",
        "text/template", "unsafe", "log/slog", "regexp/syntax", "math/rand/v2"
    );

    static boolean isRealGoPackage(String path) {
        return REAL_GO.contains(path);
    }

    static @Nullable String source(String path) {
        var s = StdCore.source(path);
        if (s != null) return s;
        s = StdText.source(path);
        if (s != null) return s;
        s = StdMisc.source(path);
        if (s != null) return s;
        return StdCC.source(path);
    }
}
