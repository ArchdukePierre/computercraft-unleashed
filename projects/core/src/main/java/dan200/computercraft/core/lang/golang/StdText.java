// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import org.jspecify.annotations.Nullable;

final class StdText {
    private StdText() {
    }

    static @Nullable String source(String path) {
        return switch (path) {
            case "strings" -> STRINGS;
            case "strconv" -> STRCONV;
            case "unicode" -> UNICODE;
            case "unicode/utf8" -> UTF8;
            case "bytes" -> BYTES;
            case "regexp" -> REGEXP;
            case "encoding/json" -> JSON;
            default -> null;
        };
    }

    private static final String STRINGS = """
        package strings

        import (
            "errors"
            "io"
            "unicode/utf8"
        )

        func Contains(s, substr string) bool
        func ContainsAny(s, chars string) bool
        func ContainsRune(s string, r rune) bool
        func ContainsFunc(s string, f func(rune) bool) bool {
            return IndexFunc(s, f) >= 0
        }
        func Count(s, substr string) int
        func EqualFold(s, t string) bool
        func Fields(s string) []string
        func FieldsFunc(s string, f func(rune) bool) []string {
            var out []string
            start := -1
            for i, r := range s {
                if f(r) {
                    if start >= 0 {
                        out = append(out, s[start:i])
                        start = -1
                    }
                } else if start < 0 {
                    start = i
                }
            }
            if start >= 0 {
                out = append(out, s[start:])
            }
            return out
        }
        func HasPrefix(s, prefix string) bool
        func HasSuffix(s, suffix string) bool
        func Index(s, substr string) int
        func IndexAny(s, chars string) int
        func IndexByte(s string, c byte) int
        func IndexRune(s string, r rune) int
        func IndexFunc(s string, f func(rune) bool) int {
            for i, r := range s {
                if f(r) {
                    return i
                }
            }
            return -1
        }
        func LastIndex(s, substr string) int
        func LastIndexAny(s, chars string) int
        func LastIndexByte(s string, c byte) int
        func LastIndexFunc(s string, f func(rune) bool) int {
            last := -1
            for i, r := range s {
                if f(r) {
                    last = i
                }
            }
            return last
        }
        func Join(elems []string, sep string) string
        func Repeat(s string, count int) string {
            if count < 0 {
                panic("strings: negative Repeat count")
            }
            return repeat(s, count)
        }
        func repeat(s string, count int) string
        func Replace(s, old, new string, n int) string
        func ReplaceAll(s, old, new string) string {
            return Replace(s, old, new, -1)
        }
        func Split(s, sep string) []string {
            return SplitN(s, sep, -1)
        }
        func SplitN(s, sep string, n int) []string
        func SplitAfter(s, sep string) []string {
            return SplitAfterN(s, sep, -1)
        }
        func SplitAfterN(s, sep string, n int) []string
        func Title(s string) string
        func ToLower(s string) string
        func ToUpper(s string) string
        func ToTitle(s string) string
        func Trim(s, cutset string) string
        func TrimLeft(s, cutset string) string
        func TrimRight(s, cutset string) string
        func TrimSpace(s string) string
        func TrimPrefix(s, prefix string) string {
            if HasPrefix(s, prefix) {
                return s[len(prefix):]
            }
            return s
        }
        func TrimSuffix(s, suffix string) string {
            if HasSuffix(s, suffix) {
                return s[:len(s)-len(suffix)]
            }
            return s
        }
        func TrimFunc(s string, f func(rune) bool) string {
            return TrimRightFunc(TrimLeftFunc(s, f), f)
        }
        func TrimLeftFunc(s string, f func(rune) bool) string {
            for i, r := range s {
                if !f(r) {
                    return s[i:]
                }
            }
            return ""
        }
        func TrimRightFunc(s string, f func(rune) bool) string {
            end := len(s)
            for end > 0 {
                r, size := utf8.DecodeLastRuneInString(s[:end])
                if !f(r) {
                    break
                }
                end -= size
            }
            return s[:end]
        }
        func Map(mapping func(rune) rune, s string) string {
            var b Builder
            for _, r := range s {
                m := mapping(r)
                if m >= 0 {
                    b.WriteRune(m)
                }
            }
            return b.String()
        }
        func Cut(s, sep string) (before, after string, found bool) {
            if i := Index(s, sep); i >= 0 {
                return s[:i], s[i+len(sep):], true
            }
            return s, "", false
        }
        func CutPrefix(s, prefix string) (after string, found bool) {
            if !HasPrefix(s, prefix) {
                return s, false
            }
            return s[len(prefix):], true
        }
        func CutSuffix(s, suffix string) (before string, found bool) {
            if !HasSuffix(s, suffix) {
                return s, false
            }
            return s[:len(s)-len(suffix)], true
        }
        func Compare(a, b string) int {
            if a == b {
                return 0
            }
            if a < b {
                return -1
            }
            return 1
        }
        func Clone(s string) string { return s }

        // Builder collects pieces and joins them when String is called.
        type Builder struct {
            parts []string
            n     int
        }

        func join(parts []string) string

        func (b *Builder) String() string {
            if len(b.parts) > 1 {
                s := join(b.parts)
                b.parts = b.parts[:1]
                b.parts[0] = s
                return s
            }
            if len(b.parts) == 1 {
                return b.parts[0]
            }
            return ""
        }
        func (b *Builder) Len() int      { return b.n }
        func (b *Builder) Cap() int      { return b.n }
        func (b *Builder) Reset()        { b.parts = nil; b.n = 0 }
        func (b *Builder) Grow(n int)    {}
        func (b *Builder) WriteString(s string) (int, error) {
            b.parts = append(b.parts, s)
            b.n += len(s)
            return len(s), nil
        }
        func (b *Builder) WriteByte(c byte) error {
            b.parts = append(b.parts, string(rune(c)))
            if c >= 0x80 {
                b.parts[len(b.parts)-1] = byteString(c)
            }
            b.n++
            return nil
        }
        func byteString(c byte) string
        func (b *Builder) WriteRune(r rune) (int, error) {
            s := string(r)
            b.parts = append(b.parts, s)
            b.n += len(s)
            return len(s), nil
        }
        func (b *Builder) Write(p []byte) (int, error) {
            b.parts = append(b.parts, string(p))
            b.n += len(p)
            return len(p), nil
        }

        // Reader reads from a string.
        type Reader struct {
            s string
            i int
        }

        func NewReader(s string) *Reader { return &Reader{s, 0} }

        func (r *Reader) Len() int { return len(r.s) - r.i }
        func (r *Reader) Size() int64 { return int64(len(r.s)) }
        func (r *Reader) Read(b []byte) (n int, err error) {
            if r.i >= len(r.s) {
                return 0, io.EOF
            }
            n = copy(b, r.s[r.i:])
            r.i += n
            return
        }
        func (r *Reader) ReadByte() (byte, error) {
            if r.i >= len(r.s) {
                return 0, io.EOF
            }
            b := r.s[r.i]
            r.i++
            return b, nil
        }
        func (r *Reader) UnreadByte() error {
            if r.i <= 0 {
                return errors.New("strings.Reader.UnreadByte: at beginning of string")
            }
            r.i--
            return nil
        }
        func (r *Reader) ReadRune() (ch rune, size int, err error) {
            if r.i >= len(r.s) {
                return 0, 0, io.EOF
            }
            ch, size = utf8.DecodeRuneInString(r.s[r.i:])
            r.i += size
            return
        }
        func (r *Reader) ReadString(delim byte) (string, error) {
            rest := r.s[r.i:]
            i := IndexByte(rest, delim)
            if i < 0 {
                r.i = len(r.s)
                return rest, io.EOF
            }
            r.i += i + 1
            return rest[:i+1], nil
        }
        func (r *Reader) WriteTo(w io.Writer) (n int64, err error) {
            m, err := io.WriteString(w, r.s[r.i:])
            r.i = len(r.s)
            return int64(m), err
        }

        // Replacer replaces pairs of strings, trying the earliest match at each position.
        type Replacer struct {
            oldnew []string
        }

        func NewReplacer(oldnew ...string) *Replacer {
            if len(oldnew)%2 == 1 {
                panic("strings.NewReplacer: odd argument count")
            }
            return &Replacer{append([]string(nil), oldnew...)}
        }

        func replace(s string, oldnew []string) string

        func (r *Replacer) Replace(s string) string {
            return replace(s, r.oldnew)
        }

        func (r *Replacer) WriteString(w io.Writer, s string) (n int, err error) {
            return io.WriteString(w, r.Replace(s))
        }
        """;

    private static final String STRCONV = """
        package strconv

        import "errors"

        const IntSize = 64

        var ErrRange = errors.New("value out of range")
        var ErrSyntax = errors.New("invalid syntax")

        type NumError struct {
            Func string
            Num  string
            Err  error
        }

        func (e *NumError) Error() string {
            return "strconv." + e.Func + ": " + "parsing " + Quote(e.Num) + ": " + e.Err.Error()
        }

        func (e *NumError) Unwrap() error { return e.Err }

        func numError(fn, s string, code int) error {
            switch code {
            case 0:
                return nil
            case 1:
                return &NumError{fn, s, ErrSyntax}
            case 2:
                return &NumError{fn, s, ErrRange}
            }
            return &NumError{fn, s, errors.New("invalid base " + Itoa(code-100))}
        }

        func Itoa(i int) string
        func atoi(s string) (int, int)

        func Atoi(s string) (int, error) {
            n, code := atoi(s)
            return n, numError("Atoi", s, code)
        }

        func parseInt(s string, base int, bitSize int) (int64, int)
        func parseUint(s string, base int, bitSize int) (uint64, int)
        func parseFloat(s string, bitSize int) (float64, int)

        func ParseInt(s string, base int, bitSize int) (int64, error) {
            n, code := parseInt(s, base, bitSize)
            if code >= 100 {
                return 0, &NumError{"ParseInt", s, errors.New("invalid base " + Itoa(base))}
            }
            return n, numError("ParseInt", s, code)
        }

        func ParseUint(s string, base int, bitSize int) (uint64, error) {
            n, code := parseUint(s, base, bitSize)
            if code >= 100 {
                return 0, &NumError{"ParseUint", s, errors.New("invalid base " + Itoa(base))}
            }
            return n, numError("ParseUint", s, code)
        }

        func ParseFloat(s string, bitSize int) (float64, error) {
            f, code := parseFloat(s, bitSize)
            return f, numError("ParseFloat", s, code)
        }

        func ParseBool(str string) (bool, error) {
            switch str {
            case "1", "t", "T", "true", "TRUE", "True":
                return true, nil
            case "0", "f", "F", "false", "FALSE", "False":
                return false, nil
            }
            return false, &NumError{"ParseBool", str, ErrSyntax}
        }

        func FormatBool(b bool) string {
            if b {
                return "true"
            }
            return "false"
        }

        func FormatInt(i int64, base int) string
        func FormatUint(i uint64, base int) string
        func FormatFloat(f float64, fmt byte, prec, bitSize int) string

        func Quote(s string) string
        func QuoteToASCII(s string) string
        func QuoteRune(r rune) string
        func QuoteRuneToASCII(r rune) string
        func unquote(s string) (string, bool)

        func Unquote(s string) (string, error) {
            r, ok := unquote(s)
            if !ok {
                return "", ErrSyntax
            }
            return r, nil
        }

        func unquoteChar(s string, quote byte) (rune, bool, string, bool)

        func UnquoteChar(s string, quote byte) (value rune, multibyte bool, tail string, err error) {
            v, mb, t, ok := unquoteChar(s, quote)
            if !ok {
                return 0, false, "", ErrSyntax
            }
            return v, mb, t, nil
        }

        func AppendInt(dst []byte, i int64, base int) []byte {
            return append(dst, FormatInt(i, base)...)
        }

        func AppendBool(dst []byte, b bool) []byte {
            return append(dst, FormatBool(b)...)
        }

        func AppendUint(dst []byte, i uint64, base int) []byte {
            return append(dst, FormatUint(i, base)...)
        }

        func AppendFloat(dst []byte, f float64, fmt byte, prec, bitSize int) []byte {
            return append(dst, FormatFloat(f, fmt, prec, bitSize)...)
        }

        func AppendQuoteToASCII(dst []byte, s string) []byte {
            return append(dst, QuoteToASCII(s)...)
        }

        func AppendQuoteRune(dst []byte, r rune) []byte {
            return append(dst, QuoteRune(r)...)
        }

        func AppendQuoteRuneToASCII(dst []byte, r rune) []byte {
            return append(dst, QuoteRuneToASCII(r)...)
        }

        func AppendQuote(dst []byte, s string) []byte {
            return append(dst, Quote(s)...)
        }

        func IsPrint(r rune) bool
        func IsGraphic(r rune) bool {
            if IsPrint(r) {
                return true
            }
            switch r {
            case 0x00a0, 0x1680, 0x2000, 0x2001, 0x2002, 0x2003, 0x2004, 0x2005, 0x2006, 0x2007, 0x2008, 0x2009, 0x200a,
                0x202f, 0x205f, 0x3000:
                return true
            }
            return false
        }
        """;

    private static final String UNICODE = """
        package unicode

        const (
            MaxRune         = '\\U0010FFFF'
            ReplacementChar = '\\uFFFD'
            MaxASCII        = '\\u007F'
            MaxLatin1       = '\\u00FF'
        )

        func IsLetter(r rune) bool
        func IsDigit(r rune) bool
        func IsNumber(r rune) bool
        func IsSpace(r rune) bool
        func IsUpper(r rune) bool
        func IsLower(r rune) bool
        func IsTitle(r rune) bool
        func IsPunct(r rune) bool
        func IsControl(r rune) bool
        func IsGraphic(r rune) bool
        func IsPrint(r rune) bool
        func IsMark(r rune) bool
        func IsSymbol(r rune) bool
        func ToUpper(r rune) rune
        func ToLower(r rune) rune
        func ToTitle(r rune) rune
        func SimpleFold(r rune) rune

        type RangeTable struct {
            name string
        }

        var (
            Letter = &RangeTable{"L"}
            L      = Letter
            Digit  = &RangeTable{"Nd"}
            Nd     = Digit
            Number = &RangeTable{"N"}
            N      = Number
            Space  = &RangeTable{"Z"}
            White_Space = &RangeTable{"White_Space"}
            Upper  = &RangeTable{"Lu"}
            Lu     = Upper
            Lower  = &RangeTable{"Ll"}
            Ll     = Lower
            Punct  = &RangeTable{"P"}
            P      = Punct
            Symbol = &RangeTable{"S"}
            S      = Symbol
            Mark   = &RangeTable{"M"}
            M      = Mark
            Control = &RangeTable{"Cc"}
            Han    = &RangeTable{"Han"}
            Latin  = &RangeTable{"Latin"}
            Greek  = &RangeTable{"Greek"}
            Cyrillic = &RangeTable{"Cyrillic"}
        )

        func inTable(name string, r rune) bool

        func Is(rangeTab *RangeTable, r rune) bool {
            return inTable(rangeTab.name, r)
        }

        func In(r rune, ranges ...*RangeTable) bool {
            for _, t := range ranges {
                if inTable(t.name, r) {
                    return true
                }
            }
            return false
        }

        func IsOneOf(ranges []*RangeTable, r rune) bool {
            return In(r, ranges...)
        }
        """;

    private static final String UTF8 = """
        package utf8

        const (
            RuneError = '\\uFFFD'
            RuneSelf  = 0x80
            MaxRune   = '\\U0010FFFF'
            UTFMax    = 4
        )

        func RuneCountInString(s string) (n int)
        func RuneCount(p []byte) int {
            return RuneCountInString(string(p))
        }
        func DecodeRuneInString(s string) (r rune, size int)
        func DecodeRune(p []byte) (r rune, size int) {
            n := len(p)
            if n > 4 {
                n = 4
            }
            return DecodeRuneInString(string(p[:n]))
        }
        func DecodeLastRuneInString(s string) (r rune, size int)
        func DecodeLastRune(p []byte) (r rune, size int) {
            return DecodeLastRuneInString(string(p))
        }
        func EncodeRune(p []byte, r rune) int {
            s := string(r)
            return copy(p, s)
        }
        func AppendRune(p []byte, r rune) []byte {
            return append(p, string(r)...)
        }
        func RuneLen(r rune) int {
            switch {
            case r < 0:
                return -1
            case r < 0x80:
                return 1
            case r < 0x800:
                return 2
            case 0xD800 <= r && r <= 0xDFFF:
                return -1
            case r < 0x10000:
                return 3
            case r <= MaxRune:
                return 4
            }
            return -1
        }
        func ValidString(s string) bool
        func Valid(p []byte) bool {
            return ValidString(string(p))
        }
        func ValidRune(r rune) bool {
            switch {
            case 0 <= r && r < 0xD800:
                return true
            case 0xDFFF < r && r <= MaxRune:
                return true
            }
            return false
        }
        func FullRuneInString(s string) bool
        func FullRune(p []byte) bool {
            return FullRuneInString(string(p))
        }
        func RuneStart(b byte) bool { return b&0xC0 != 0x80 }
        """;

    private static final String BYTES = """
        package bytes

        import (
            "io"
            "strings"
            "unicode/utf8"
        )

        func Contains(b, subslice []byte) bool {
            return strings.Contains(string(b), string(subslice))
        }
        func Equal(a, b []byte) bool {
            return string(a) == string(b)
        }
        func Compare(a, b []byte) int {
            return strings.Compare(string(a), string(b))
        }
        func Index(s, sep []byte) int {
            return strings.Index(string(s), string(sep))
        }
        func IndexByte(b []byte, c byte) int {
            for i, x := range b {
                if x == c {
                    return i
                }
            }
            return -1
        }
        func HasPrefix(s, prefix []byte) bool {
            return len(s) >= len(prefix) && string(s[:len(prefix)]) == string(prefix)
        }
        func HasSuffix(s, suffix []byte) bool {
            return len(s) >= len(suffix) && string(s[len(s)-len(suffix):]) == string(suffix)
        }
        func ToUpper(s []byte) []byte { return []byte(strings.ToUpper(string(s))) }
        func ToLower(s []byte) []byte { return []byte(strings.ToLower(string(s))) }
        func TrimSpace(s []byte) []byte { return []byte(strings.TrimSpace(string(s))) }
        func Split(s, sep []byte) [][]byte {
            parts := strings.Split(string(s), string(sep))
            out := make([][]byte, len(parts))
            for i, p := range parts {
                out[i] = []byte(p)
            }
            return out
        }
        func Fields(s []byte) [][]byte {
            parts := strings.Fields(string(s))
            out := make([][]byte, len(parts))
            for i, p := range parts {
                out[i] = []byte(p)
            }
            return out
        }
        func Join(s [][]byte, sep []byte) []byte {
            parts := make([]string, len(s))
            for i, p := range s {
                parts[i] = string(p)
            }
            return []byte(strings.Join(parts, string(sep)))
        }
        func Repeat(b []byte, count int) []byte {
            return []byte(strings.Repeat(string(b), count))
        }
        func Runes(s []byte) []rune { return []rune(string(s)) }
        func Clone(b []byte) []byte {
            if b == nil {
                return nil
            }
            return append([]byte{}, b...)
        }

        // Buffer is a growable buffer of bytes, kept as a string.
        type Buffer struct {
            parts []string
            s     string
            off   int
        }

        func NewBuffer(buf []byte) *Buffer       { return &Buffer{s: string(buf)} }
        func NewBufferString(s string) *Buffer  { return &Buffer{s: s} }

        func (b *Buffer) flatten() {
            if len(b.parts) > 0 {
                b.s = b.s[b.off:] + strings.Join(b.parts, "")
                b.off = 0
                b.parts = b.parts[:0]
            }
        }
        func (b *Buffer) String() string {
            if b == nil {
                return "<nil>"
            }
            b.flatten()
            return b.s[b.off:]
        }
        func (b *Buffer) Bytes() []byte { return []byte(b.String()) }
        func (b *Buffer) Len() int {
            b.flatten()
            return len(b.s) - b.off
        }
        func (b *Buffer) Reset() {
            b.parts = nil
            b.s = ""
            b.off = 0
        }
        func (b *Buffer) Truncate(n int) {
            b.flatten()
            b.s = b.s[b.off : b.off+n]
            b.off = 0
        }
        func (b *Buffer) Grow(n int) {}
        func (b *Buffer) WriteString(s string) (int, error) {
            b.parts = append(b.parts, s)
            return len(s), nil
        }
        func (b *Buffer) Write(p []byte) (int, error) {
            return b.WriteString(string(p))
        }
        func (b *Buffer) WriteByte(c byte) error {
            b.WriteString(string([]byte{c}))
            return nil
        }
        func (b *Buffer) WriteRune(r rune) (int, error) {
            return b.WriteString(string(r))
        }
        func (b *Buffer) Read(p []byte) (int, error) {
            b.flatten()
            if b.off >= len(b.s) {
                if len(p) == 0 {
                    return 0, nil
                }
                return 0, io.EOF
            }
            n := copy(p, b.s[b.off:])
            b.off += n
            return n, nil
        }
        func (b *Buffer) ReadByte() (byte, error) {
            b.flatten()
            if b.off >= len(b.s) {
                return 0, io.EOF
            }
            c := b.s[b.off]
            b.off++
            return c, nil
        }
        func (b *Buffer) ReadRune() (r rune, size int, err error) {
            b.flatten()
            if b.off >= len(b.s) {
                return 0, 0, io.EOF
            }
            r, size = utf8.DecodeRuneInString(b.s[b.off:])
            b.off += size
            return r, size, nil
        }
        func (b *Buffer) ReadString(delim byte) (string, error) {
            b.flatten()
            rest := b.s[b.off:]
            i := strings.IndexByte(rest, delim)
            if i < 0 {
                b.off = len(b.s)
                return rest, io.EOF
            }
            b.off += i + 1
            return rest[:i+1], nil
        }
        """;

    private static final String REGEXP = """
        package regexp

        import "strconv"

        type Regexp struct {
            expr   string
            prog   any
            ncap   int
            names  []string
        }

        func compile(expr string) (any, int, []string, string, string)

        type Error struct {
            Code string
            Expr string
        }

        func (e *Error) Error() string {
            return "error parsing regexp: " + e.Code + ": `" + e.Expr + "`"
        }

        func Compile(expr string) (*Regexp, error) {
            prog, ncap, names, msg, frag := compile(expr)
            if msg != "" {
                return nil, &Error{msg, frag}
            }
            return &Regexp{expr, prog, ncap, names}, nil
        }

        func MustCompile(str string) *Regexp {
            re, err := Compile(str)
            if err != nil {
                panic("regexp: Compile(" + strconv.Quote(str) + "): " + err.Error())
            }
            return re
        }

        func MatchString(pattern string, s string) (matched bool, err error) {
            re, err := Compile(pattern)
            if err != nil {
                return false, err
            }
            return re.MatchString(s), nil
        }

        func QuoteMeta(s string) string

        // match finds the leftmost match at or after pos: the capture positions, or nil.
        func match(prog any, s string, pos int, ncap int) []int

        func (re *Regexp) String() string { return re.expr }
        func (re *Regexp) NumSubexp() int { return re.ncap - 1 }
        func (re *Regexp) SubexpNames() []string { return re.names }
        func (re *Regexp) SubexpIndex(name string) int {
            if name != "" {
                for i, s := range re.names {
                    if name == s {
                        return i
                    }
                }
            }
            return -1
        }

        func (re *Regexp) MatchString(s string) bool {
            return match(re.prog, s, 0, 1) != nil
        }

        func (re *Regexp) Match(b []byte) bool {
            return re.MatchString(string(b))
        }

        func (re *Regexp) FindString(s string) string {
            m := match(re.prog, s, 0, 1)
            if m == nil {
                return ""
            }
            return s[m[0]:m[1]]
        }

        func (re *Regexp) FindStringIndex(s string) []int {
            m := match(re.prog, s, 0, 1)
            if m == nil {
                return nil
            }
            return m[0:2]
        }

        func (re *Regexp) FindStringSubmatch(s string) []string {
            m := match(re.prog, s, 0, re.ncap)
            if m == nil {
                return nil
            }
            out := make([]string, re.ncap)
            for i := range out {
                if m[2*i] >= 0 {
                    out[i] = s[m[2*i]:m[2*i+1]]
                }
            }
            return out
        }

        func (re *Regexp) FindStringSubmatchIndex(s string) []int {
            return match(re.prog, s, 0, re.ncap)
        }

        // allMatches returns the matches the way Go's regexp does: after an empty match, the next one must
        // not start at the same place.
        func (re *Regexp) allMatches(s string, n int, ncap int) [][]int {
            var out [][]int
            pos := 0
            prevEnd := -1
            for n < 0 || len(out) < n {
                if pos > len(s) {
                    break
                }
                m := match(re.prog, s, pos, ncap)
                if m == nil {
                    break
                }
                accept := true
                if m[1] == m[0] && m[0] == prevEnd {
                    accept = false
                }
                if accept {
                    out = append(out, m)
                    prevEnd = m[1]
                }
                if m[1] > m[0] {
                    pos = m[1]
                } else {
                    pos = m[1] + 1
                    if pos <= len(s) {
                        _, size := decode(s, m[1])
                        pos = m[1] + size
                    }
                }
            }
            return out
        }

        func decode(s string, i int) (rune, int)

        func (re *Regexp) FindAllString(s string, n int) []string {
            ms := re.allMatches(s, n, 1)
            if ms == nil {
                return nil
            }
            out := make([]string, len(ms))
            for i, m := range ms {
                out[i] = s[m[0]:m[1]]
            }
            return out
        }

        func (re *Regexp) FindAllStringIndex(s string, n int) [][]int {
            ms := re.allMatches(s, n, 1)
            if ms == nil {
                return nil
            }
            out := make([][]int, len(ms))
            for i, m := range ms {
                out[i] = m[0:2]
            }
            return out
        }

        func (re *Regexp) FindAllStringSubmatch(s string, n int) [][]string {
            ms := re.allMatches(s, n, re.ncap)
            if ms == nil {
                return nil
            }
            out := make([][]string, len(ms))
            for i, m := range ms {
                sub := make([]string, re.ncap)
                for j := range sub {
                    if m[2*j] >= 0 {
                        sub[j] = s[m[2*j]:m[2*j+1]]
                    }
                }
                out[i] = sub
            }
            return out
        }

        func (re *Regexp) FindAllStringSubmatchIndex(s string, n int) [][]int {
            return re.allMatches(s, n, re.ncap)
        }

        func (re *Regexp) Find(b []byte) []byte {
            m := match(re.prog, string(b), 0, 1)
            if m == nil {
                return nil
            }
            return b[m[0]:m[1]:m[1]]
        }

        func (re *Regexp) FindIndex(b []byte) []int {
            return re.FindStringIndex(string(b))
        }

        func (re *Regexp) FindAll(b []byte, n int) [][]byte {
            ms := re.allMatches(string(b), n, 1)
            if ms == nil {
                return nil
            }
            out := make([][]byte, len(ms))
            for i, m := range ms {
                out[i] = b[m[0]:m[1]:m[1]]
            }
            return out
        }

        func expand(template string, s string, m []int, names []string) string

        func (re *Regexp) replaceAll(src string, repl func(dst []string, m []int) []string) string {
            ms := re.allMatches(src, -1, re.ncap)
            if ms == nil {
                return src
            }
            var parts []string
            last := 0
            for _, m := range ms {
                parts = append(parts, src[last:m[0]])
                parts = repl(parts, m)
                last = m[1]
            }
            parts = append(parts, src[last:])
            return join(parts)
        }

        func join(parts []string) string

        func (re *Regexp) ReplaceAllString(src, repl string) string {
            return re.replaceAll(src, func(dst []string, m []int) []string {
                return append(dst, expand(repl, src, m, re.names))
            })
        }

        func (re *Regexp) ReplaceAllLiteralString(src, repl string) string {
            return re.replaceAll(src, func(dst []string, m []int) []string {
                return append(dst, repl)
            })
        }

        func (re *Regexp) ReplaceAllStringFunc(src string, repl func(string) string) string {
            return re.replaceAll(src, func(dst []string, m []int) []string {
                return append(dst, repl(src[m[0]:m[1]]))
            })
        }

        func (re *Regexp) ReplaceAll(src, repl []byte) []byte {
            return []byte(re.ReplaceAllString(string(src), string(repl)))
        }

        func (re *Regexp) Split(s string, n int) []string {
            if n == 0 {
                return nil
            }
            if len(re.expr) > 0 && len(s) == 0 {
                return []string{""}
            }
            matches := re.FindAllStringIndex(s, n)
            strings := make([]string, 0, len(matches))
            beg := 0
            end := 0
            for _, match := range matches {
                if n > 0 && len(strings) == n-1 {
                    break
                }
                end = match[0]
                if match[1] != 0 {
                    strings = append(strings, s[beg:end])
                }
                beg = match[1]
            }
            if end != len(s) {
                strings = append(strings, s[beg:])
            }
            return strings
        }

        func (re *Regexp) Longest() {}
        """;

    private static final String JSON = """
        package json

        import (
            "bytes"
            "errors"
            "io"
        )

        type Marshaler interface {
            MarshalJSON() ([]byte, error)
        }

        type Unmarshaler interface {
            UnmarshalJSON([]byte) error
        }

        type SyntaxError struct {
            msg    string
            Offset int64
        }

        func (e *SyntaxError) Error() string { return e.msg }

        type UnmarshalTypeError struct {
            Value  string
            Type   string
            Offset int64
            Struct string
            Field  string
        }

        func (e *UnmarshalTypeError) Error() string {
            if e.Struct != "" || e.Field != "" {
                return "json: cannot unmarshal " + e.Value + " into Go struct field " + e.Struct + "." + e.Field + " of type " + e.Type
            }
            return "json: cannot unmarshal " + e.Value + " into Go value of type " + e.Type
        }

        type InvalidUnmarshalError struct {
            msg string
        }

        func (e *InvalidUnmarshalError) Error() string { return e.msg }

        type UnsupportedTypeError struct {
            msg string
        }

        func (e *UnsupportedTypeError) Error() string { return e.msg }

        type UnsupportedValueError struct {
            Str string
        }

        func (e *UnsupportedValueError) Error() string { return "json: unsupported value: " + e.Str }

        type MarshalerError struct {
            msg string
        }

        func (e *MarshalerError) Error() string { return e.msg }

        func marshal(v any, prefix, indent string, escapeHTML bool) (string, int, string)
        func unmarshal(data string, v any) (int, string, string, string, string, int)

        func marshalErr(code int, msg string) error {
            switch code {
            case 1:
                return &UnsupportedTypeError{msg}
            case 2:
                return &UnsupportedValueError{msg}
            }
            return &MarshalerError{msg}
        }

        func Marshal(v any) ([]byte, error) {
            s, code, msg := marshal(v, "", "", true)
            if code != 0 {
                return nil, marshalErr(code, msg)
            }
            return []byte(s), nil
        }

        func MarshalIndent(v any, prefix, indent string) ([]byte, error) {
            s, code, msg := marshal(v, prefix, indent, true)
            if code != 0 {
                return nil, marshalErr(code, msg)
            }
            return []byte(s), nil
        }

        func unmarshalErr(code int, a, b, c, d string, off int) error {
            switch code {
            case 1:
                return &SyntaxError{a, int64(off)}
            case 2:
                return &UnmarshalTypeError{a, b, int64(off), c, d}
            case 3:
                return &InvalidUnmarshalError{a}
            }
            return errors.New(a)
        }

        func Unmarshal(data []byte, v any) error {
            code, a, b, c, d, off := unmarshal(string(data), v)
            if code != 0 {
                return unmarshalErr(code, a, b, c, d, off)
            }
            return nil
        }

        func Valid(data []byte) bool {
            var v any
            return Unmarshal(data, &v) == nil
        }

        func Indent(dst *bytes.Buffer, src []byte, prefix, indent string) error {
            var v any
            if err := Unmarshal(src, &v); err != nil {
                return err
            }
            b, err := MarshalIndent(v, prefix, indent)
            if err != nil {
                return err
            }
            dst.Write(b)
            return nil
        }

        func Compact(dst *bytes.Buffer, src []byte) error {
            var v any
            if err := Unmarshal(src, &v); err != nil {
                return err
            }
            b, err := Marshal(v)
            if err != nil {
                return err
            }
            dst.Write(b)
            return nil
        }

        type RawMessage []byte

        func (m RawMessage) MarshalJSON() ([]byte, error) {
            if m == nil {
                return []byte("null"), nil
            }
            return m, nil
        }

        type Number string

        func (n Number) String() string { return string(n) }

        type Encoder struct {
            w      io.Writer
            prefix string
            indent string
            escape bool
        }

        func NewEncoder(w io.Writer) *Encoder { return &Encoder{w: w, escape: true} }

        func (enc *Encoder) SetIndent(prefix, indent string) {
            enc.prefix = prefix
            enc.indent = indent
        }

        func (enc *Encoder) SetEscapeHTML(on bool) { enc.escape = on }

        func (enc *Encoder) Encode(v any) error {
            s, code, msg := marshal(v, enc.prefix, enc.indent, enc.escape)
            if code != 0 {
                return marshalErr(code, msg)
            }
            _, err := io.WriteString(enc.w, s+"\\n")
            return err
        }

        type Decoder struct {
            r    io.Reader
            data string
            read bool
        }

        func NewDecoder(r io.Reader) *Decoder { return &Decoder{r: r} }

        func nextValue(s string) (string, string, bool)

        func (dec *Decoder) Decode(v any) error {
            if !dec.read {
                b, err := io.ReadAll(dec.r)
                if err != nil {
                    return err
                }
                dec.data = string(b)
                dec.read = true
            }
            value, rest, ok := nextValue(dec.data)
            if !ok {
                return io.EOF
            }
            dec.data = rest
            return Unmarshal([]byte(value), v)
        }

        func (dec *Decoder) More() bool {
            _, _, ok := nextValue(dec.data)
            return !dec.read || ok
        }
        """;
}
