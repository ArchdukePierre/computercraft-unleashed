// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import org.jspecify.annotations.Nullable;

final class StdCore {
    private StdCore() {
    }

    static @Nullable String source(String path) {
        return switch (path) {
            case "fmt" -> FMT;
            case "errors" -> ERRORS;
            case "io" -> IO;
            case "os" -> OS;
            case "bufio" -> BUFIO;
            case "time" -> TIME;
            case "sync" -> SYNC;
            case "sync/atomic" -> ATOMIC;
            case "runtime" -> RUNTIME;
            default -> null;
        };
    }

    private static final String FMT = """
        package fmt

        import (
            "errors"
            "io"
            "os"
        )

        type Stringer interface {
            String() string
        }

        type GoStringer interface {
            GoString() string
        }

        type State interface {
            Write(b []byte) (n int, err error)
            Width() (wid int, ok bool)
            Precision() (prec int, ok bool)
            Flag(c int) bool
        }

        type Formatter interface {
            Format(f State, verb rune)
        }

        func Sprintf(format string, a ...any) string
        func Sprint(a ...any) string
        func Sprintln(a ...any) string

        func Println(a ...any) (n int, err error) {
            s := Sprintln(a...)
            writeOut(s)
            return len(s), nil
        }

        func Print(a ...any) (n int, err error) {
            s := Sprint(a...)
            writeOut(s)
            return len(s), nil
        }

        func Printf(format string, a ...any) (n int, err error) {
            s := Sprintf(format, a...)
            writeOut(s)
            return len(s), nil
        }

        func writeOut(s string)

        func Fprintf(w io.Writer, format string, a ...any) (n int, err error) {
            return io.WriteString(w, Sprintf(format, a...))
        }

        func Fprintln(w io.Writer, a ...any) (n int, err error) {
            return io.WriteString(w, Sprintln(a...))
        }

        func Fprint(w io.Writer, a ...any) (n int, err error) {
            return io.WriteString(w, Sprint(a...))
        }

        func Append(b []byte, a ...any) []byte {
            return append(b, Sprint(a...)...)
        }

        func Appendf(b []byte, format string, a ...any) []byte {
            return append(b, Sprintf(format, a...)...)
        }

        func Appendln(b []byte, a ...any) []byte {
            return append(b, Sprintln(a...)...)
        }

        type wrapError struct {
            msg string
            err error
        }

        func (e *wrapError) Error() string { return e.msg }
        func (e *wrapError) Unwrap() error { return e.err }

        type wrapErrors struct {
            msg  string
            errs []error
        }

        func (e *wrapErrors) Error() string   { return e.msg }
        func (e *wrapErrors) Unwrap() []error { return e.errs }

        func wrapped(format string, a []any) []error

        func sprintfw(format string, a []any) string

        func Errorf(format string, a ...any) error {
            s := sprintfw(format, a)
            errs := wrapped(format, a)
            switch len(errs) {
            case 0:
                return errors.New(s)
            case 1:
                return &wrapError{s, errs[0]}
            default:
                return &wrapErrors{s, errs}
            }
        }

        // Scanning

        func scanLine() (string, bool)
        func sscan(str string, a []any, lines bool, format string, useFormat bool) (int, string)

        type scanError struct {
            msg string
        }

        func (e *scanError) Error() string { return e.msg }

        func scanErr(n int, msg string) (int, error) {
            if msg == "" {
                return n, nil
            }
            if msg == "EOF" {
                return n, io.EOF
            }
            if msg == "unexpected EOF" {
                return n, io.ErrUnexpectedEOF
            }
            return n, errors.New(msg)
        }

        func Sscan(str string, a ...any) (n int, err error) {
            return scanErr(sscan(str, a, false, "", false))
        }

        func Sscanln(str string, a ...any) (n int, err error) {
            return scanErr(sscan(str, a, true, "", false))
        }

        func Sscanf(str string, format string, a ...any) (n int, err error) {
            return scanErr(sscan(str, a, false, format, true))
        }

        var pending string
        var hasPending bool

        func readForScan(words int) (string, bool) {
            if hasPending {
                hasPending = false
                return pending, true
            }
            return scanLine()
        }

        func Scan(a ...any) (n int, err error) {
            return scanErr(scanTokens(a))
        }

        func scanTokens(a []any) (int, string)

        func Scanln(a ...any) (n int, err error) {
            line, ok := readForScan(0)
            if !ok {
                return 0, io.EOF
            }
            if len(a) == 0 {
                return 0, nil
            }
            return scanErr(sscan(line, a, true, "", false))
        }

        func Scanf(format string, a ...any) (n int, err error) {
            line, ok := readForScan(0)
            if !ok {
                return 0, io.EOF
            }
            return scanErr(sscan(line, a, false, format, true))
        }

        func Fscan(r io.Reader, a ...any) (n int, err error) {
            if f, ok := r.(*os.File); ok && f == os.Stdin {
                return Scan(a...)
            }
            return scanReader(r, a, false, "", false)
        }

        func Fscanln(r io.Reader, a ...any) (n int, err error) {
            if f, ok := r.(*os.File); ok && f == os.Stdin {
                return Scanln(a...)
            }
            return scanReader(r, a, true, "", false)
        }

        func Fscanf(r io.Reader, format string, a ...any) (n int, err error) {
            if f, ok := r.(*os.File); ok && f == os.Stdin {
                return Scanf(format, a...)
            }
            return scanReader(r, a, false, format, true)
        }

        func scanReader(r io.Reader, a []any, lines bool, format string, useFormat bool) (int, error) {
            data, err := io.ReadAll(r)
            if err != nil {
                return 0, err
            }
            return scanErr(sscan(string(data), a, lines, format, useFormat))
        }
        """;

    private static final String ERRORS = """
        package errors

        type errorString struct {
            s string
        }

        func (e *errorString) Error() string {
            return e.s
        }

        func New(text string) error {
            return &errorString{text}
        }

        var ErrUnsupported = New("unsupported operation")

        func Unwrap(err error) error {
            u, ok := err.(interface {
                Unwrap() error
            })
            if !ok {
                return nil
            }
            return u.Unwrap()
        }

        func Is(err, target error) bool {
            if err == nil || target == nil {
                return err == target
            }
            return is(err, target, comparable(target))
        }

        func comparable(v any) bool

        func is(err, target error, targetComparable bool) bool {
            for {
                if targetComparable && equal(err, target) {
                    return true
                }
                if x, ok := err.(interface{ Is(error) bool }); ok && x.Is(target) {
                    return true
                }
                switch x := err.(type) {
                case interface{ Unwrap() error }:
                    err = x.Unwrap()
                    if err == nil {
                        return false
                    }
                case interface{ Unwrap() []error }:
                    for _, err := range x.Unwrap() {
                        if is(err, target, targetComparable) {
                            return true
                        }
                    }
                    return false
                default:
                    return false
                }
            }
        }

        func equal(a, b error) bool

        func As(err error, target any) bool {
            if err == nil {
                return false
            }
            if target == nil {
                panic("errors: target cannot be nil")
            }
            checkAsTarget(target)
            return as(err, target)
        }

        func checkAsTarget(target any)

        // assignTo stores err through target if err's type fits what target points at.
        func assignTo(err error, target any) bool

        func as(err error, target any) bool {
            for {
                if assignTo(err, target) {
                    return true
                }
                if x, ok := err.(interface{ As(any) bool }); ok && x.As(target) {
                    return true
                }
                switch x := err.(type) {
                case interface{ Unwrap() error }:
                    err = x.Unwrap()
                    if err == nil {
                        return false
                    }
                case interface{ Unwrap() []error }:
                    for _, err := range x.Unwrap() {
                        if err == nil {
                            continue
                        }
                        if as(err, target) {
                            return true
                        }
                    }
                    return false
                default:
                    return false
                }
            }
        }

        type joinError struct {
            errs []error
        }

        func Join(errs ...error) error {
            n := 0
            for _, err := range errs {
                if err != nil {
                    n++
                }
            }
            if n == 0 {
                return nil
            }
            e := &joinError{
                errs: make([]error, 0, n),
            }
            for _, err := range errs {
                if err != nil {
                    e.errs = append(e.errs, err)
                }
            }
            return e
        }

        func (e *joinError) Error() string {
            if len(e.errs) == 1 {
                return e.errs[0].Error()
            }
            b := e.errs[0].Error()
            for _, err := range e.errs[1:] {
                b += "\\n" + err.Error()
            }
            return b
        }

        func (e *joinError) Unwrap() []error {
            return e.errs
        }
        """;

    private static final String IO = """
        package io

        import "errors"

        type Reader interface {
            Read(p []byte) (n int, err error)
        }

        type Writer interface {
            Write(p []byte) (n int, err error)
        }

        type Closer interface {
            Close() error
        }

        type ReadWriter interface {
            Reader
            Writer
        }

        type ReadCloser interface {
            Reader
            Closer
        }

        type WriteCloser interface {
            Writer
            Closer
        }

        type StringWriter interface {
            WriteString(s string) (n int, err error)
        }

        type ByteReader interface {
            ReadByte() (byte, error)
        }

        type ByteWriter interface {
            WriteByte(c byte) error
        }

        type RuneReader interface {
            ReadRune() (r rune, size int, err error)
        }

        var EOF = errors.New("EOF")
        var ErrUnexpectedEOF = errors.New("unexpected EOF")
        var ErrShortWrite = errors.New("short write")
        var ErrClosedPipe = errors.New("io: read/write on closed pipe")

        func WriteString(w Writer, s string) (n int, err error) {
            if sw, ok := w.(StringWriter); ok {
                return sw.WriteString(s)
            }
            return w.Write([]byte(s))
        }

        func ReadAll(r Reader) ([]byte, error) {
            b := make([]byte, 0, 512)
            buf := make([]byte, 512)
            for {
                n, err := r.Read(buf)
                b = append(b, buf[:n]...)
                if err != nil {
                    if err == EOF {
                        err = nil
                    }
                    return b, err
                }
            }
        }

        type discard struct{}

        func (discard) Write(p []byte) (int, error) { return len(p), nil }
        func (discard) WriteString(s string) (int, error) { return len(s), nil }

        var Discard Writer = discard{}
        """;

    private static final String OS = """
        package os

        import (
            "errors"
            "io"
        )

        // File is an open file: fd 0, 1 and 2 are the terminal, 3 a file being read, 4 a file being written, -1 closed.
        type File struct {
            fd   int
            name string
            data string
            pos  int
        }

        var (
            Stdin  = &File{0, "/dev/stdin", "", 0}
            Stdout = &File{1, "/dev/stdout", "", 0}
            Stderr = &File{2, "/dev/stderr", "", 0}
        )

        var Args []string = args()

        func args() []string

        var ErrNotExist = errors.New("file does not exist")
        var ErrExist = errors.New("file already exists")
        var ErrPermission = errors.New("permission denied")
        var ErrClosed = errors.New("file already closed")
        var ErrInvalid = errors.New("invalid argument")

        type PathError struct {
            Op   string
            Path string
            Err  error
        }

        func (e *PathError) Error() string { return e.Op + " " + e.Path + ": " + e.Err.Error() }
        func (e *PathError) Unwrap() error { return e.Err }

        type FileMode uint32

        const (
            ModeDir  FileMode = 1 << 31
            ModePerm FileMode = 0777
        )

        type syscallError string

        func (e syscallError) Error() string { return string(e) }

        func (e syscallError) Is(target error) bool {
            switch target {
            case ErrNotExist:
                return e == "no such file or directory"
            case ErrExist:
                return e == "file exists"
            case ErrPermission:
                return e == "permission denied"
            }
            return false
        }

        var (
            errNoEnt   error = syscallError("no such file or directory")
            errIsDir   error = syscallError("is a directory")
            errAccess  error = syscallError("permission denied")
            errBadFd   error = syscallError("bad file descriptor")
            errExists  error = syscallError("file exists")
            errNotDir  error = syscallError("not a directory")
            errNoSpace error = syscallError("no space left on device")
        )

        func Exit(code int)

        func Getenv(key string) string

        func LookupEnv(key string) (string, bool) {
            v := Getenv(key)
            return v, v != ""
        }

        func Environ() []string { return []string{} }

        func writeFd(fd int, s string)
        func readLine() (string, bool)
        func appendFile(name string, data string) bool

        func (f *File) checkValid(op string) error {
            if f == nil {
                return ErrInvalid
            }
            if f.fd < 0 {
                return &PathError{op, f.name, ErrClosed}
            }
            return nil
        }

        func (f *File) WriteString(s string) (n int, err error) {
            if err := f.checkValid("write"); err != nil {
                return 0, err
            }
            switch f.fd {
            case 1, 2:
                writeFd(f.fd, s)
                return len(s), nil
            case 4:
                if !appendFile(f.name, s) {
                    return 0, &PathError{"write", f.name, errNoSpace}
                }
                return len(s), nil
            }
            return 0, &PathError{"write", f.name, errBadFd}
        }

        func (f *File) Write(b []byte) (n int, err error) {
            return f.WriteString(string(b))
        }

        func (f *File) Name() string { return f.name }

        func (f *File) Fd() uintptr { return uintptr(f.fd) }

        func (f *File) Close() error {
            if f == nil {
                return ErrInvalid
            }
            if f.fd < 0 {
                return &PathError{"close", f.name, ErrClosed}
            }
            if f.fd > 2 {
                f.fd = -1
                f.data = ""
            }
            return nil
        }

        func (f *File) Sync() error { return f.checkValid("sync") }

        func (f *File) Read(b []byte) (n int, err error) {
            if err := f.checkValid("read"); err != nil {
                return 0, err
            }
            if f.fd == 0 {
                return readStdin(b)
            }
            if f.fd != 3 {
                return 0, &PathError{"read", f.name, errBadFd}
            }
            if len(b) == 0 {
                return 0, nil
            }
            if f.pos >= len(f.data) {
                return 0, io.EOF
            }
            n = copy(b, f.data[f.pos:])
            f.pos += n
            return n, nil
        }

        func (f *File) Seek(offset int64, whence int) (int64, error) {
            if err := f.checkValid("seek"); err != nil {
                return 0, err
            }
            if f.fd != 3 {
                return 0, &PathError{"seek", f.name, errors.New("illegal seek")}
            }
            pos := int64(f.pos)
            switch whence {
            case 0:
                pos = offset
            case 1:
                pos += offset
            case 2:
                pos = int64(len(f.data)) + offset
            }
            if pos < 0 {
                return 0, &PathError{"seek", f.name, ErrInvalid}
            }
            f.pos = int(pos)
            return pos, nil
        }

        var stdinBuf string
        var stdinEOF bool

        func readStdin(b []byte) (int, error) {
            if len(b) == 0 {
                return 0, nil
            }
            if len(stdinBuf) == 0 {
                if stdinEOF {
                    return 0, io.EOF
                }
                line, ok := readLine()
                if !ok {
                    stdinEOF = true
                    return 0, io.EOF
                }
                stdinBuf = line + "\\n"
            }
            n := copy(b, stdinBuf)
            stdinBuf = stdinBuf[n:]
            return n, nil
        }

        // readFile reads a whole file: its text, whether it worked, and whether the name is a directory.
        func readFile(name string) (string, bool, bool)
        func writeFile(name string, data string) int
        func remove(name string) int
        func makeDir(name string) int
        func exists(name string) (bool, bool)

        func openError(op, name string, isDir bool) error {
            if isDir {
                return &PathError{op, name, errIsDir}
            }
            return &PathError{op, name, errNoEnt}
        }

        func writeError(name string, code int) error {
            switch code {
            case 1:
                return &PathError{"open", name, errAccess}
            case 2:
                return &PathError{"open", name, errIsDir}
            case 3:
                return &PathError{"open", name, errNoEnt}
            }
            return &PathError{"open", name, errNoSpace}
        }

        func ReadFile(name string) ([]byte, error) {
            data, ok, isDir := readFile(name)
            if !ok {
                return nil, openError("open", name, false)
            }
            if isDir {
                return nil, &PathError{"read", name, errIsDir}
            }
            return []byte(data), nil
        }

        func WriteFile(name string, data []byte, perm FileMode) error {
            if code := writeFile(name, string(data)); code != 0 {
                return writeError(name, code)
            }
            return nil
        }

        func Open(name string) (*File, error) {
            data, ok, isDir := readFile(name)
            if !ok {
                return nil, openError("open", name, false)
            }
            if isDir {
                return &File{3, name, "", 0}, nil
            }
            return &File{3, name, data, 0}, nil
        }

        func Create(name string) (*File, error) {
            if code := writeFile(name, ""); code != 0 {
                return nil, writeError(name, code)
            }
            return &File{4, name, "", 0}, nil
        }

        const (
            O_RDONLY int = 0x0
            O_WRONLY int = 0x1
            O_RDWR   int = 0x2
            O_APPEND int = 0x400
            O_CREATE int = 0x40
            O_EXCL   int = 0x80
            O_SYNC   int = 0x101000
            O_TRUNC  int = 0x200
        )

        func OpenFile(name string, flag int, perm FileMode) (*File, error) {
            if flag&(O_WRONLY|O_RDWR) == 0 {
                return Open(name)
            }
            found, isDir := exists(name)
            if isDir {
                return nil, &PathError{"open", name, errIsDir}
            }
            if found && flag&O_CREATE != 0 && flag&O_EXCL != 0 {
                return nil, &PathError{"open", name, errExists}
            }
            if !found && flag&O_CREATE == 0 {
                return nil, &PathError{"open", name, errNoEnt}
            }
            if !found || flag&O_TRUNC != 0 {
                if code := writeFile(name, ""); code != 0 {
                    return nil, writeError(name, code)
                }
            }
            return &File{4, name, "", 0}, nil
        }

        func Remove(name string) error {
            if code := remove(name); code != 0 {
                if code == 1 {
                    return &PathError{"remove", name, errAccess}
                }
                return &PathError{"remove", name, errNoEnt}
            }
            return nil
        }

        func RemoveAll(path string) error {
            if code := remove(path); code == 1 {
                return &PathError{"unlinkat", path, errAccess}
            }
            return nil
        }

        func Mkdir(name string, perm FileMode) error {
            if found, _ := exists(name); found {
                return &PathError{"mkdir", name, errExists}
            }
            if code := makeDir(name); code != 0 {
                return &PathError{"mkdir", name, errAccess}
            }
            return nil
        }

        func MkdirAll(name string, perm FileMode) error {
            if found, isDir := exists(name); found {
                if isDir {
                    return nil
                }
                return &PathError{"mkdir", name, errNotDir}
            }
            if code := makeDir(name); code != 0 {
                return &PathError{"mkdir", name, errAccess}
            }
            return nil
        }

        func Getwd() (string, error) {
            return getwd(), nil
        }

        func getwd() string

        func Hostname() (string, error) {
            return hostname(), nil
        }

        func hostname() string

        func Getpid() int { return 1 }

        func underlying(err error) error {
            if pe, ok := err.(*PathError); ok {
                return pe.Err
            }
            return err
        }

        func IsNotExist(err error) bool {
            err = underlying(err)
            return err == errNoEnt || err == ErrNotExist
        }

        func IsExist(err error) bool {
            err = underlying(err)
            return err == errExists || err == ErrExist
        }

        func IsPermission(err error) bool {
            err = underlying(err)
            return err == errAccess || err == ErrPermission
        }
        """;

    private static final String BUFIO = """
        package bufio

        import (
            "errors"
            "io"
            "os"
            "unicode/utf8"
        )

        const MaxScanTokenSize = 64 * 1024

        var (
            ErrTooLong         = errors.New("bufio.Scanner: token too long")
            ErrNegativeAdvance = errors.New("bufio.Scanner: SplitFunc returns negative advance count")
            ErrAdvanceTooFar   = errors.New("bufio.Scanner: SplitFunc returns advance count beyond input")
            ErrFinalToken      = errors.New("final token")
        )

        type SplitFunc func(data []byte, atEOF bool) (advance int, token []byte, err error)

        type Scanner struct {
            r     io.Reader
            split SplitFunc
            mode  int
            token string
            buf   string
            eof   bool
            err   error
            done  bool
            max   int
        }

        func NewScanner(r io.Reader) *Scanner {
            return &Scanner{r: r, split: ScanLines, mode: 0, max: MaxScanTokenSize}
        }

        func sameFunc(a, b any) bool

        func (s *Scanner) Split(split SplitFunc) {
            s.split = split
            switch {
            case sameFunc(split, ScanLines):
                s.mode = 0
            case sameFunc(split, ScanWords):
                s.mode = 1
            case sameFunc(split, ScanRunes):
                s.mode = 2
            case sameFunc(split, ScanBytes):
                s.mode = 3
            default:
                s.mode = 4
            }
        }

        func (s *Scanner) Buffer(buf []byte, max int) {
            s.max = max
        }

        func readLine() (string, bool)

        func (s *Scanner) fill() bool {
            if s.eof {
                return false
            }
            if f, ok := s.r.(*os.File); ok && f == os.Stdin {
                line, ok := readLine()
                if !ok {
                    s.eof = true
                    return false
                }
                s.buf += line + "\\n"
                return true
            }
            p := make([]byte, 4096)
            n, err := s.r.Read(p)
            s.buf += string(p[:n])
            if err != nil {
                s.eof = true
                if err != io.EOF {
                    s.err = err
                }
                return n > 0
            }
            return true
        }

        func indexByte(s string, c byte) int
        func skipSpace(s string) int
        func nextSpace(s string) int

        func (s *Scanner) Scan() bool {
            if s.done {
                return false
            }
            for {
                switch s.mode {
                case 0:
                    if i := indexByte(s.buf, '\\n'); i >= 0 {
                        line := s.buf[:i]
                        if len(line) > 0 && line[len(line)-1] == '\\r' {
                            line = line[:len(line)-1]
                        }
                        s.token = line
                        s.buf = s.buf[i+1:]
                        return true
                    }
                    if s.eof {
                        if len(s.buf) > 0 {
                            s.token = s.buf
                            s.buf = ""
                            return true
                        }
                        s.done = true
                        return false
                    }
                case 1:
                    start := skipSpace(s.buf)
                    if start > 0 {
                        s.buf = s.buf[start:]
                    }
                    if len(s.buf) > 0 {
                        end := nextSpace(s.buf)
                        if end >= 0 {
                            s.token = s.buf[:end]
                            s.buf = s.buf[end:]
                            return true
                        }
                        if s.eof {
                            s.token = s.buf
                            s.buf = ""
                            return true
                        }
                    } else if s.eof {
                        s.done = true
                        return false
                    }
                case 2:
                    if len(s.buf) > 0 && (utf8.FullRuneInString(s.buf) || s.eof) {
                        _, size := utf8.DecodeRuneInString(s.buf)
                        r, _ := utf8.DecodeRuneInString(s.buf)
                        if r == utf8.RuneError && size == 1 {
                            s.token = string(utf8.RuneError)
                        } else {
                            s.token = s.buf[:size]
                        }
                        s.buf = s.buf[size:]
                        return true
                    }
                    if s.eof {
                        s.done = true
                        return false
                    }
                case 3:
                    if len(s.buf) > 0 {
                        s.token = s.buf[:1]
                        s.buf = s.buf[1:]
                        return true
                    }
                    if s.eof {
                        s.done = true
                        return false
                    }
                default:
                    data := []byte(s.buf)
                    advance, token, err := s.split(data, s.eof)
                    if err != nil {
                        if err == ErrFinalToken {
                            s.token = string(token)
                            s.done = true
                            return token != nil
                        }
                        s.err = err
                        s.done = true
                        return false
                    }
                    if advance < 0 {
                        s.err = ErrNegativeAdvance
                        s.done = true
                        return false
                    }
                    if advance > len(data) {
                        s.err = ErrAdvanceTooFar
                        s.done = true
                        return false
                    }
                    s.buf = s.buf[advance:]
                    if token != nil {
                        s.token = string(token)
                        return true
                    }
                    if s.eof && advance == 0 {
                        s.done = true
                        return false
                    }
                    if advance > 0 {
                        continue
                    }
                }
                if !s.fill() {
                    if s.err != nil {
                        s.done = true
                        return false
                    }
                }
            }
        }

        func (s *Scanner) Text() string  { return s.token }
        func (s *Scanner) Bytes() []byte { return []byte(s.token) }

        func (s *Scanner) Err() error {
            return s.err
        }

        func isSpace(r rune) bool {
            if r <= '\\u00FF' {
                switch r {
                case ' ', '\\t', '\\n', '\\v', '\\f', '\\r':
                    return true
                case '\\u0085', '\\u00A0':
                    return true
                }
                return false
            }
            if '\\u2000' <= r && r <= '\\u200a' {
                return true
            }
            switch r {
            case '\\u1680', '\\u2028', '\\u2029', '\\u202f', '\\u205f', '\\u3000':
                return true
            }
            return false
        }

        func ScanLines(data []byte, atEOF bool) (advance int, token []byte, err error) {
            if atEOF && len(data) == 0 {
                return 0, nil, nil
            }
            for i := 0; i < len(data); i++ {
                if data[i] == '\\n' {
                    line := data[0:i]
                    if len(line) > 0 && line[len(line)-1] == '\\r' {
                        line = line[0 : len(line)-1]
                    }
                    return i + 1, line, nil
                }
            }
            if atEOF {
                return len(data), data, nil
            }
            return 0, nil, nil
        }

        func ScanBytes(data []byte, atEOF bool) (advance int, token []byte, err error) {
            if atEOF && len(data) == 0 {
                return 0, nil, nil
            }
            return 1, data[0:1], nil
        }

        func ScanRunes(data []byte, atEOF bool) (advance int, token []byte, err error) {
            if atEOF && len(data) == 0 {
                return 0, nil, nil
            }
            if data[0] < utf8.RuneSelf {
                return 1, data[0:1], nil
            }
            _, width := utf8.DecodeRune(data)
            if width > 1 {
                return width, data[0:width], nil
            }
            if !atEOF && !utf8.FullRune(data) {
                return 0, nil, nil
            }
            return 1, []byte(string(utf8.RuneError)), nil
        }

        func ScanWords(data []byte, atEOF bool) (advance int, token []byte, err error) {
            start := 0
            for width := 0; start < len(data); start += width {
                var r rune
                r, width = utf8.DecodeRune(data[start:])
                if !isSpace(r) {
                    break
                }
            }
            for width, i := 0, start; i < len(data); i += width {
                var r rune
                r, width = utf8.DecodeRune(data[i:])
                if isSpace(r) {
                    return i + width, data[start:i], nil
                }
            }
            if atEOF && len(data) > start {
                return len(data), data[start:], nil
            }
            return start, nil, nil
        }

        // Reader

        type Reader struct {
            r   io.Reader
            buf string
            eof bool
            err error
        }

        func NewReader(r io.Reader) *Reader {
            return &Reader{r: r}
        }

        func NewReaderSize(r io.Reader, size int) *Reader {
            return &Reader{r: r}
        }

        func (b *Reader) fill() bool {
            if b.eof {
                return false
            }
            if f, ok := b.r.(*os.File); ok && f == os.Stdin {
                line, ok := readLine()
                if !ok {
                    b.eof = true
                    return false
                }
                b.buf += line + "\\n"
                return true
            }
            p := make([]byte, 4096)
            n, err := b.r.Read(p)
            b.buf += string(p[:n])
            if err != nil {
                b.eof = true
                if err != io.EOF {
                    b.err = err
                }
                return n > 0
            }
            return true
        }

        func (b *Reader) ReadString(delim byte) (string, error) {
            for {
                if i := indexByte(b.buf, delim); i >= 0 {
                    s := b.buf[:i+1]
                    b.buf = b.buf[i+1:]
                    return s, nil
                }
                if !b.fill() {
                    s := b.buf
                    b.buf = ""
                    if b.err != nil {
                        return s, b.err
                    }
                    return s, io.EOF
                }
            }
        }

        func (b *Reader) ReadBytes(delim byte) ([]byte, error) {
            s, err := b.ReadString(delim)
            return []byte(s), err
        }

        func (b *Reader) ReadLine() (line []byte, isPrefix bool, err error) {
            s, err := b.ReadString('\\n')
            if len(s) == 0 && err != nil {
                return nil, false, err
            }
            if len(s) > 0 && s[len(s)-1] == '\\n' {
                s = s[:len(s)-1]
                if len(s) > 0 && s[len(s)-1] == '\\r' {
                    s = s[:len(s)-1]
                }
            }
            return []byte(s), false, nil
        }

        func (b *Reader) ReadRune() (r rune, size int, err error) {
            for len(b.buf) < utf8.UTFMax && !utf8.FullRuneInString(b.buf) && b.fill() {
            }
            if len(b.buf) == 0 {
                if b.err != nil {
                    return 0, 0, b.err
                }
                return 0, 0, io.EOF
            }
            r, size = utf8.DecodeRuneInString(b.buf)
            b.buf = b.buf[size:]
            return r, size, nil
        }

        func (b *Reader) ReadByte() (byte, error) {
            for len(b.buf) == 0 {
                if !b.fill() {
                    if b.err != nil {
                        return 0, b.err
                    }
                    return 0, io.EOF
                }
            }
            c := b.buf[0]
            b.buf = b.buf[1:]
            return c, nil
        }

        func (b *Reader) UnreadByte() error {
            return nil
        }

        func (b *Reader) Read(p []byte) (n int, err error) {
            if len(b.buf) == 0 && !b.fill() {
                if b.err != nil {
                    return 0, b.err
                }
                return 0, io.EOF
            }
            n = copy(p, b.buf)
            b.buf = b.buf[n:]
            return n, nil
        }

        func (b *Reader) Peek(n int) ([]byte, error) {
            for len(b.buf) < n && b.fill() {
            }
            if len(b.buf) < n {
                return []byte(b.buf), io.EOF
            }
            return []byte(b.buf[:n]), nil
        }

        // Writer

        type Writer struct {
            w     io.Writer
            parts []string
            n     int
            err   error
        }

        func NewWriter(w io.Writer) *Writer {
            return &Writer{w: w}
        }

        func NewWriterSize(w io.Writer, size int) *Writer {
            return &Writer{w: w}
        }

        func join(parts []string) string

        func (b *Writer) Flush() error {
            if b.err != nil {
                return b.err
            }
            if b.n == 0 {
                return nil
            }
            s := join(b.parts)
            b.parts = b.parts[:0]
            b.n = 0
            _, err := io.WriteString(b.w, s)
            if err != nil {
                b.err = err
            }
            return err
        }

        func (b *Writer) WriteString(s string) (int, error) {
            b.parts = append(b.parts, s)
            b.n += len(s)
            if b.n >= 4096 {
                b.Flush()
            }
            return len(s), nil
        }

        func (b *Writer) Write(p []byte) (int, error) {
            return b.WriteString(string(p))
        }

        func (b *Writer) WriteByte(c byte) error {
            b.WriteString(string([]byte{c}))
            return nil
        }

        func (b *Writer) WriteRune(r rune) (int, error) {
            s := string(r)
            b.WriteString(s)
            return len(s), nil
        }

        func (b *Writer) Buffered() int { return b.n }
        func (b *Writer) Available() int { return 4096 - b.n }

        type ReadWriter struct {
            *Reader
            *Writer
        }

        func NewReadWriter(r *Reader, w *Writer) *ReadWriter {
            return &ReadWriter{r, w}
        }
        """;

    private static final String TIME = """
        package time

        import "errors"

        type Duration int64

        const (
            Nanosecond  Duration = 1
            Microsecond          = 1000 * Nanosecond
            Millisecond          = 1000 * Microsecond
            Second               = 1000 * Millisecond
            Minute               = 60 * Second
            Hour                 = 60 * Minute
        )

        func (d Duration) String() string

        func (d Duration) Nanoseconds() int64 { return int64(d) }
        func (d Duration) Microseconds() int64 { return int64(d) / 1e3 }
        func (d Duration) Milliseconds() int64 { return int64(d) / 1e6 }

        func (d Duration) Seconds() float64 {
            sec := d / Second
            nsec := d % Second
            return float64(sec) + float64(nsec)/1e9
        }

        func (d Duration) Minutes() float64 {
            min := d / Minute
            nsec := d % Minute
            return float64(min) + float64(nsec)/(60*1e9)
        }

        func (d Duration) Hours() float64 {
            hour := d / Hour
            nsec := d % Hour
            return float64(hour) + float64(nsec)/(60*60*1e9)
        }

        func (d Duration) Round(m Duration) Duration {
            if m <= 0 {
                return d
            }
            r := d % m
            if d < 0 {
                r = -r
                if r+r < m {
                    return d + r
                }
                if d1 := d - m + r; d1 < d {
                    return d1
                }
                return d
            }
            if r+r < m {
                return d - r
            }
            if d1 := d + m - r; d1 > d {
                return d1
            }
            return d
        }

        func (d Duration) Truncate(m Duration) Duration {
            if m <= 0 {
                return d
            }
            return d - d%m
        }

        func (d Duration) Abs() Duration {
            if d >= 0 {
                return d
            }
            return -d
        }

        type Month int

        const (
            January Month = 1 + iota
            February
            March
            April
            May
            June
            July
            August
            September
            October
            November
            December
        )

        var monthNames = []string{"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"}

        func (m Month) String() string {
            if January <= m && m <= December {
                return monthNames[m-1]
            }
            return "%!Month(" + itoa(int(m)) + ")"
        }

        type Weekday int

        const (
            Sunday Weekday = iota
            Monday
            Tuesday
            Wednesday
            Thursday
            Friday
            Saturday
        )

        var dayNames = []string{"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"}

        func (d Weekday) String() string {
            if Sunday <= d && d <= Saturday {
                return dayNames[d]
            }
            return "%!Weekday(" + itoa(int(d)) + ")"
        }

        func itoa(i int) string

        type Location struct {
            name   string
            offset int
        }

        var UTC *Location = &Location{"UTC", 0}
        var Local *Location = &Location{"Local", 0}

        func (l *Location) String() string {
            if l == nil {
                return "UTC"
            }
            return l.name
        }

        // FixedZone returns a Location that always uses the given zone name and offset (seconds east of UTC).
        func FixedZone(name string, offset int) *Location {
            return &Location{name, offset}
        }

        // Seconds from the start of year 1 to 1970-01-01, both UTC.
        const unixToInternal int64 = 62135596800

        // Time counts seconds since the start of year 1 (UTC) and the nanoseconds within that second, as Go does, so
        // the zero Time is January 1, year 1, 00:00:00 UTC. It also keeps a monotonic clock reading (or 0).
        type Time struct {
            sec  int64
            nsec int
            mono int64
            loc  *Location
        }

        const (
            minDuration Duration = -1 << 63
            maxDuration Duration = 1<<63 - 1
        )

        func nowNanos() int64
        func monoNanos() int64

        func unixTime(sec int64, nsec int64) Time {
            if nsec < 0 || nsec >= 1e9 {
                n := nsec / 1e9
                sec += n
                nsec -= n * 1e9
                if nsec < 0 {
                    nsec += 1e9
                    sec--
                }
            }
            return Time{sec + unixToInternal, int(nsec), 0, Local}
        }

        func Now() Time {
            n := nowNanos()
            t := unixTime(n/1e9, n%1e9)
            t.mono = monoNanos()
            return t
        }

        func Unix(sec int64, nsec int64) Time {
            return unixTime(sec, nsec)
        }

        func UnixMilli(msec int64) Time {
            return unixTime(msec/1e3, (msec%1e3)*1e6)
        }

        func UnixMicro(usec int64) Time {
            return unixTime(usec/1e6, (usec%1e6)*1e3)
        }

        func norm(hi, lo, base int) (nhi, nlo int) {
            if lo < 0 {
                n := (-lo-1)/base + 1
                hi -= n
                lo += n * base
            }
            if lo >= base {
                n := lo / base
                hi += n
                lo -= n * base
            }
            return hi, lo
        }

        func Date(year int, month Month, day, hour, min, sec, nsec int, loc *Location) Time {
            if loc == nil {
                panic("time: missing Location in call to Date")
            }
            m := int(month) - 1
            year, m = norm(year, m, 12)
            sec, nsec = norm(sec, nsec, 1e9)
            days := daysFromCivil(year, m+1, day)
            abs := ((days*24+int64(hour))*60+int64(min))*60 + int64(sec) + unixToInternal
            return Time{abs - int64(loc.offset), nsec, 0, loc}
        }

        func daysFromCivil(y, m, d int) int64 {
            if m <= 2 {
                y--
            }
            era := y / 400
            if y < 0 && y%400 != 0 {
                era = (y - 399) / 400
            }
            yoe := y - era*400
            mp := (m + 9) % 12
            doy := (153*mp+2)/5 + d - 1
            doe := yoe*365 + yoe/4 - yoe/100 + doy
            return int64(era*146097 + doe - 719468)
        }

        func civilFromDays(z int64) (int, Month, int) {
            z += 719468
            era := z / 146097
            if z < 0 && z%146097 != 0 {
                era = (z - 146096) / 146097
            }
            doe := z - era*146097
            yoe := (doe - doe/1460 + doe/36524 - doe/146096) / 365
            y := yoe + era*400
            doy := doe - (365*yoe + yoe/4 - yoe/100)
            mp := (5*doy + 2) / 153
            d := doy - (153*mp+2)/5 + 1
            m := mp + 3
            if m > 12 {
                m -= 12
            }
            if m <= 2 {
                y++
            }
            return int(y), Month(m), int(d)
        }

        func (t Time) Unix() int64      { return t.sec - unixToInternal }
        func (t Time) UnixMilli() int64 { return (t.sec-unixToInternal)*1e3 + int64(t.nsec)/1e6 }
        func (t Time) UnixMicro() int64 { return (t.sec-unixToInternal)*1e6 + int64(t.nsec)/1e3 }
        func (t Time) UnixNano() int64  { return (t.sec-unixToInternal)*1e9 + int64(t.nsec) }

        func (t Time) Sub(u Time) Duration {
            if t.mono != 0 && u.mono != 0 {
                return Duration(t.mono - u.mono)
            }
            d := Duration(t.sec-u.sec)*Second + Duration(t.nsec-u.nsec)
            switch {
            case u.Add(d).Equal(t):
                return d
            case t.Before(u):
                return minDuration
            default:
                return maxDuration
            }
        }

        func (t Time) Add(d Duration) Time {
            dsec := int64(d / 1e9)
            nsec := t.nsec + int(d%1e9)
            if nsec >= 1e9 {
                dsec++
                nsec -= 1e9
            } else if nsec < 0 {
                dsec--
                nsec += 1e9
            }
            m := t.mono
            if m != 0 {
                m += int64(d)
            }
            return Time{t.sec + dsec, nsec, m, t.loc}
        }

        func (t Time) AddDate(years, months, days int) Time {
            y, m, d := t.Date()
            hh, mm, ss := t.Clock()
            return Date(y+years, m+Month(months), d+days, hh, mm, ss, t.nsec, t.Location())
        }

        func (t Time) After(u Time) bool  { return t.sec > u.sec || t.sec == u.sec && t.nsec > u.nsec }
        func (t Time) Before(u Time) bool { return t.sec < u.sec || t.sec == u.sec && t.nsec < u.nsec }
        func (t Time) Equal(u Time) bool  { return t.sec == u.sec && t.nsec == u.nsec }
        func (t Time) Compare(u Time) int {
            switch {
            case t.Before(u):
                return -1
            case t.After(u):
                return 1
            }
            return 0
        }
        func (t Time) IsZero() bool { return t.sec == 0 && t.nsec == 0 }

        func (t Time) offset() int64 {
            if t.loc == nil {
                return 0
            }
            return int64(t.loc.offset)
        }

        // Days since 1970-01-01 on the clock of the time's location.
        func (t Time) days() int64 {
            s := t.sec + t.offset() - unixToInternal
            if s < 0 && s%86400 != 0 {
                return s/86400 - 1
            }
            return s / 86400
        }

        func (t Time) Date() (year int, month Month, day int) {
            return civilFromDays(t.days())
        }

        func (t Time) Year() int {
            y, _, _ := t.Date()
            return y
        }

        func (t Time) Month() Month {
            _, m, _ := t.Date()
            return m
        }

        func (t Time) Day() int {
            _, _, d := t.Date()
            return d
        }

        func (t Time) Weekday() Weekday {
            d := (t.days() + 4) % 7
            if d < 0 {
                d += 7
            }
            return Weekday(d)
        }

        func (t Time) YearDay() int {
            y, _, _ := t.Date()
            return int(t.days()-daysFromCivil(y, 1, 1)) + 1
        }

        func (t Time) ISOWeek() (year, week int) {
            // The week belongs to the year of its Thursday.
            wd := int(t.Weekday()+6) % 7
            th := t.AddDate(0, 0, 3-wd)
            return th.Year(), (th.YearDay()-1)/7 + 1
        }

        func (t Time) Clock() (hour, min, sec int) {
            s := t.sec + t.offset() - unixToInternal - t.days()*86400
            return int(s / 3600), int(s % 3600 / 60), int(s % 60)
        }

        func (t Time) Hour() int {
            h, _, _ := t.Clock()
            return h
        }

        func (t Time) Minute() int {
            _, m, _ := t.Clock()
            return m
        }

        func (t Time) Second() int {
            _, _, s := t.Clock()
            return s
        }

        func (t Time) Nanosecond() int { return t.nsec }

        func (t Time) Location() *Location {
            if t.loc == nil {
                return UTC
            }
            return t.loc
        }

        // Zone gives the zone name and its offset in seconds east of UTC. There is no time zone data on a computer,
        // so the local zone is UTC.
        func (t Time) Zone() (name string, offset int) {
            l := t.Location()
            if l == UTC || l == Local {
                return "UTC", 0
            }
            return l.name, l.offset
        }

        func (t Time) UTC() Time   { return Time{t.sec, t.nsec, t.mono, UTC} }
        func (t Time) Local() Time { return Time{t.sec, t.nsec, t.mono, Local} }
        func (t Time) In(loc *Location) Time {
            if loc == nil {
                panic("time: missing Location in call to Time.In")
            }
            return Time{t.sec, t.nsec, t.mono, loc}
        }

        // The remainder of t, counted from the zero Time, divided by d (d > 0), as Go's div computes it.
        func timeRem(t Time, d Duration) Duration {
            sec, nsec := t.sec, int64(t.nsec)
            neg := sec < 0
            if neg {
                sec = -sec
                nsec = -nsec
                if nsec < 0 {
                    nsec += 1e9
                    sec--
                }
            }
            var r Duration
            switch {
            case d < Second && Second%(d+d) == 0:
                r = Duration(nsec % int64(d))
            case d%Second == 0:
                d1 := int64(d / Second)
                r = Duration(sec%d1)*Second + Duration(nsec)
            default:
                m := uint64(d)
                r = Duration((mulmod(uint64(sec), 1e9, m) + uint64(nsec)%m) % m)
            }
            if neg && r != 0 {
                r = d - r
            }
            return r
        }

        // (a * b) % m without overflow.
        func mulmod(a, b, m uint64) uint64 {
            a %= m
            b %= m
            var r uint64
            for b > 0 {
                if b&1 == 1 {
                    r = addmod(r, a, m)
                }
                a = addmod(a, a, m)
                b >>= 1
            }
            return r
        }

        func addmod(a, b, m uint64) uint64 {
            if a >= m-b {
                return a - (m - b)
            }
            return a + b
        }

        func (t Time) Truncate(d Duration) Time {
            t.mono = 0
            if d <= 0 {
                return t
            }
            return t.Add(-timeRem(t, d))
        }

        func (t Time) Round(d Duration) Time {
            t.mono = 0
            if d <= 0 {
                return t
            }
            r := timeRem(t, d)
            if uint64(r)+uint64(r) < uint64(d) {
                return t.Add(-r)
            }
            return t.Add(d - r)
        }

        func format(t Time, layout string, y int, mo int, d int, wd int, yd int, h int, mi int, s int, ns int, zone string, offset int) string

        func (t Time) Format(layout string) string {
            y, mo, d := t.Date()
            h, mi, s := t.Clock()
            zone, offset := t.Zone()
            return format(t, layout, y, int(mo), d, int(t.Weekday()), t.YearDay(), h, mi, s, t.nsec, zone, offset)
        }

        func (t Time) String() string {
            s := t.Format("2006-01-02 15:04:05.999999999 -0700 MST")
            if t.mono != 0 {
                s += " m=+" + monoString(t.mono)
            }
            return s
        }

        func monoString(m int64) string

        const (
            Layout      = "01/02 03:04:05PM '06 -0700"
            ANSIC       = "Mon Jan _2 15:04:05 2006"
            UnixDate    = "Mon Jan _2 15:04:05 MST 2006"
            RFC822      = "02 Jan 06 15:04 MST"
            RFC1123     = "Mon, 02 Jan 2006 15:04:05 MST"
            RFC3339     = "2006-01-02T15:04:05Z07:00"
            RFC3339Nano = "2006-01-02T15:04:05.999999999Z07:00"
            Kitchen     = "3:04PM"
            Stamp       = "Jan _2 15:04:05"
            StampMilli  = "Jan _2 15:04:05.000"
            DateTime    = "2006-01-02 15:04:05"
            DateOnly    = "2006-01-02"
            TimeOnly    = "15:04:05"
        )

        func Since(t Time) Duration {
            return Now().Sub(t)
        }

        func Until(t Time) Duration {
            return t.Sub(Now())
        }

        func Sleep(d Duration)

        func ParseDuration(s string) (Duration, error) {
            d, code, unit := parseDuration(s)
            switch code {
            case 0:
                return Duration(d), nil
            case 2:
                return 0, errors.New("time: missing unit in duration " + quote(s))
            case 3:
                return 0, errors.New("time: unknown unit " + quote(unit) + " in duration " + quote(s))
            }
            return 0, errors.New("time: invalid duration " + quote(s))
        }

        func parseDuration(s string) (int64, int, string)
        func quote(s string) string

        // ParseError describes a problem parsing a time string.
        type ParseError struct {
            Layout     string
            Value      string
            LayoutElem string
            ValueElem  string
            Message    string
        }

        func (e *ParseError) Error() string {
            if e.Message == "" {
                return "parsing time " + quote(e.Value) + " as " + quote(e.Layout) + ": cannot parse " + quote(e.ValueElem) + " as " + quote(e.LayoutElem)
            }
            return "parsing time " + quote(e.Value) + e.Message
        }

        func parse(layout, value string) (y, mo, d, h, mi, s, ns, zkind, offset int, zname string, code int, lelem, velem, msg string)

        // Parse reads a time written in the layout. Without a zone in the value, the time is in UTC.
        func Parse(layout, value string) (Time, error) {
            return ParseInLocation(layout, value, UTC)
        }

        func ParseInLocation(layout, value string, loc *Location) (Time, error) {
            y, mo, d, h, mi, s, ns, zkind, offset, zname, code, lelem, velem, msg := parse(layout, value)
            if code != 0 {
                return Time{}, &ParseError{Layout: layout, Value: value, LayoutElem: lelem, ValueElem: velem, Message: msg}
            }
            switch zkind {
            case 1:
                return Date(y, Month(mo), d, h, mi, s, ns, UTC), nil
            case 2:
                t := Date(y, Month(mo), d, h, mi, s, ns, UTC)
                t.sec -= int64(offset)
                lname, loff := Time{0, 0, 0, loc}.Zone()
                if offset == loff && (zname == "" || zname == lname) {
                    t.loc = loc
                } else {
                    t.loc = FixedZone(zname, offset)
                }
                return t, nil
            case 3:
                t := Date(y, Month(mo), d, h, mi, s, ns, UTC)
                t.loc = FixedZone(zname, 0)
                return t, nil
            }
            return Date(y, Month(mo), d, h, mi, s, ns, loc), nil
        }

        type Timer struct {
            C  <-chan Time
            id any
            f  func()
        }

        func newTimer(d Duration, f func()) any
        func stopTimer(id any) bool

        func sendTime(c chan Time) {
            select {
            case c <- Now():
            default:
            }
        }

        func NewTimer(d Duration) *Timer {
            c := make(chan Time, 1)
            t := &Timer{C: c}
            t.f = func() { sendTime(c) }
            t.id = newTimer(d, t.f)
            return t
        }

        func AfterFunc(d Duration, f func()) *Timer {
            t := &Timer{f: f}
            t.id = newTimer(d, f)
            return t
        }

        func (t *Timer) Stop() bool {
            if t.id == nil {
                panic("time: Stop called on uninitialized Timer")
            }
            return stopTimer(t.id)
        }

        func (t *Timer) Reset(d Duration) bool {
            if t.id == nil {
                panic("time: Reset called on uninitialized Timer")
            }
            active := stopTimer(t.id)
            t.id = newTimer(d, t.f)
            return active
        }

        func After(d Duration) <-chan Time {
            return NewTimer(d).C
        }

        type Ticker struct {
            C  <-chan Time
            id any
            f  func()
        }

        func newTicker(d Duration, f func()) any

        func NewTicker(d Duration) *Ticker {
            if d <= 0 {
                panic("non-positive interval for NewTicker")
            }
            c := make(chan Time, 1)
            t := &Ticker{C: c}
            t.f = func() { sendTime(c) }
            t.id = newTicker(d, t.f)
            return t
        }

        func (t *Ticker) Stop() {
            stopTimer(t.id)
        }

        func (t *Ticker) Reset(d Duration) {
            if d <= 0 {
                panic("non-positive interval for Ticker.Reset")
            }
            if t.id == nil {
                panic("time: Reset called on uninitialized Ticker")
            }
            stopTimer(t.id)
            t.id = newTicker(d, t.f)
        }

        func Tick(d Duration) <-chan Time {
            if d <= 0 {
                return nil
            }
            return NewTicker(d).C
        }
        """;

    private static final String SYNC = """
        package sync

        type Mutex struct {
            locked  bool
            waiters any
        }

        func (m *Mutex) Lock()
        func (m *Mutex) Unlock()
        func (m *Mutex) TryLock() bool

        type Locker interface {
            Lock()
            Unlock()
        }

        type RWMutex struct {
            w       Mutex
            readers int
            writing bool
            waiters any
        }

        func (rw *RWMutex) Lock()
        func (rw *RWMutex) Unlock()
        func (rw *RWMutex) RLock()
        func (rw *RWMutex) RUnlock()
        func (rw *RWMutex) TryLock() bool
        func (rw *RWMutex) TryRLock() bool

        func (rw *RWMutex) RLocker() Locker {
            return (*rlocker)(rw)
        }

        type rlocker RWMutex

        func (r *rlocker) Lock()   { (*RWMutex)(r).RLock() }
        func (r *rlocker) Unlock() { (*RWMutex)(r).RUnlock() }

        type WaitGroup struct {
            n       int
            waiters any
        }

        func (wg *WaitGroup) Add(delta int)
        func (wg *WaitGroup) Done() {
            wg.Add(-1)
        }
        func (wg *WaitGroup) Wait()

        type Once struct {
            done bool
            m    Mutex
        }

        func (o *Once) Do(f func()) {
            if o.done {
                return
            }
            o.m.Lock()
            defer o.m.Unlock()
            if !o.done {
                defer func() { o.done = true }()
                f()
            }
        }

        func OnceFunc(f func()) func() {
            var once Once
            return func() { once.Do(f) }
        }

        func OnceValue[T any](f func() T) func() T {
            var once Once
            var result T
            return func() T {
                once.Do(func() { result = f() })
                return result
            }
        }

        type Cond struct {
            L       Locker
            waiters any
        }

        func NewCond(l Locker) *Cond {
            return &Cond{L: l}
        }

        func (c *Cond) Wait() {
            c.L.Unlock()
            condWait(c)
            c.L.Lock()
        }

        func condWait(c *Cond)
        func (c *Cond) Signal()
        func (c *Cond) Broadcast()

        type Map struct {
            mu Mutex
            m  map[any]any
        }

        func (m *Map) Load(key any) (value any, ok bool) {
            value, ok = m.m[key]
            return
        }

        func (m *Map) Store(key, value any) {
            if m.m == nil {
                m.m = make(map[any]any)
            }
            m.m[key] = value
        }

        func (m *Map) LoadOrStore(key, value any) (actual any, loaded bool) {
            if v, ok := m.m[key]; ok {
                return v, true
            }
            m.Store(key, value)
            return value, false
        }

        func (m *Map) LoadAndDelete(key any) (value any, loaded bool) {
            value, loaded = m.m[key]
            delete(m.m, key)
            return
        }

        func (m *Map) Delete(key any) {
            delete(m.m, key)
        }

        func (m *Map) Swap(key, value any) (previous any, loaded bool) {
            previous, loaded = m.m[key]
            m.Store(key, value)
            return
        }

        func (m *Map) Range(f func(key, value any) bool) {
            for k, v := range m.m {
                if !f(k, v) {
                    break
                }
            }
        }

        type Pool struct {
            New   func() any
            items []any
        }

        func (p *Pool) Get() any {
            if n := len(p.items); n > 0 {
                x := p.items[n-1]
                p.items = p.items[:n-1]
                return x
            }
            if p.New != nil {
                return p.New()
            }
            return nil
        }

        func (p *Pool) Put(x any) {
            p.items = append(p.items, x)
        }
        """;

    private static final String ATOMIC = """
        package atomic

        func AddInt32(addr *int32, delta int32) (new int32) {
            *addr += delta
            return *addr
        }

        func AddInt64(addr *int64, delta int64) (new int64) {
            *addr += delta
            return *addr
        }

        func AddUint32(addr *uint32, delta uint32) (new uint32) {
            *addr += delta
            return *addr
        }

        func AddUint64(addr *uint64, delta uint64) (new uint64) {
            *addr += delta
            return *addr
        }

        func LoadInt32(addr *int32) int32       { return *addr }
        func LoadInt64(addr *int64) int64       { return *addr }
        func LoadUint32(addr *uint32) uint32    { return *addr }
        func LoadUint64(addr *uint64) uint64    { return *addr }
        func StoreInt32(addr *int32, val int32) { *addr = val }
        func StoreInt64(addr *int64, val int64) { *addr = val }
        func StoreUint32(addr *uint32, val uint32) {
            *addr = val
        }
        func StoreUint64(addr *uint64, val uint64) {
            *addr = val
        }

        func SwapInt32(addr *int32, new int32) (old int32) {
            old = *addr
            *addr = new
            return
        }

        func SwapInt64(addr *int64, new int64) (old int64) {
            old = *addr
            *addr = new
            return
        }

        func CompareAndSwapInt32(addr *int32, old, new int32) (swapped bool) {
            if *addr == old {
                *addr = new
                return true
            }
            return false
        }

        func CompareAndSwapInt64(addr *int64, old, new int64) (swapped bool) {
            if *addr == old {
                *addr = new
                return true
            }
            return false
        }

        type Int32 struct {
            v int32
        }

        func (x *Int32) Load() int32           { return x.v }
        func (x *Int32) Store(val int32)       { x.v = val }
        func (x *Int32) Add(delta int32) int32 { x.v += delta; return x.v }
        func (x *Int32) Swap(new int32) int32 {
            old := x.v
            x.v = new
            return old
        }
        func (x *Int32) CompareAndSwap(old, new int32) bool {
            if x.v == old {
                x.v = new
                return true
            }
            return false
        }

        type Int64 struct {
            v int64
        }

        func (x *Int64) Load() int64           { return x.v }
        func (x *Int64) Store(val int64)       { x.v = val }
        func (x *Int64) Add(delta int64) int64 { x.v += delta; return x.v }
        func (x *Int64) Swap(new int64) int64 {
            old := x.v
            x.v = new
            return old
        }
        func (x *Int64) CompareAndSwap(old, new int64) bool {
            if x.v == old {
                x.v = new
                return true
            }
            return false
        }

        type Uint32 struct {
            v uint32
        }

        func (x *Uint32) Load() uint32            { return x.v }
        func (x *Uint32) Store(val uint32)        { x.v = val }
        func (x *Uint32) Add(delta uint32) uint32 { x.v += delta; return x.v }

        type Uint64 struct {
            v uint64
        }

        func (x *Uint64) Load() uint64            { return x.v }
        func (x *Uint64) Store(val uint64)        { x.v = val }
        func (x *Uint64) Add(delta uint64) uint64 { x.v += delta; return x.v }

        type Bool struct {
            v bool
        }

        func (x *Bool) Load() bool     { return x.v }
        func (x *Bool) Store(val bool) { x.v = val }
        func (x *Bool) Swap(new bool) bool {
            old := x.v
            x.v = new
            return old
        }
        func (x *Bool) CompareAndSwap(old, new bool) bool {
            if x.v == old {
                x.v = new
                return true
            }
            return false
        }

        type Value struct {
            v any
        }

        func (x *Value) Load() any     { return x.v }
        func (x *Value) Store(val any) { x.v = val }
        func (x *Value) Swap(new any) any {
            old := x.v
            x.v = new
            return old
        }

        type Pointer[T any] struct {
            v *T
        }

        func (x *Pointer[T]) Load() *T     { return x.v }
        func (x *Pointer[T]) Store(val *T) { x.v = val }
        """;

    private static final String RUNTIME = """
        package runtime

        type Error interface {
            error
            RuntimeError()
        }

        const GOOS = "craftos"
        const GOARCH = "lua"
        const Compiler = "gc"

        func Gosched()
        func NumGoroutine() int
        func GC() {}
        func NumCPU() int { return 1 }
        func GOMAXPROCS(n int) int { return 1 }
        func Version() string { return "go1.22" }

        type MemStats struct {
            Alloc      uint64
            TotalAlloc uint64
            Sys        uint64
            NumGC      uint32
        }

        func ReadMemStats(m *MemStats) {}

        func Goexit()

        func Caller(skip int) (pc uintptr, file string, line int, ok bool) {
            return 0, "", 0, false
        }
        """;
}
