// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.code;

import dan200.computercraft.core.lang.LanguageCompiler;
import dan200.computercraft.core.lang.Languages;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Set;

public enum CodeLanguage {
    LUA("Lua", null, "--", null),
    RUST("Rust", "rust", "//", new CodeLexer.Spec(
        words("as async await break const continue crate dyn else enum extern fn for if impl in let loop match mod move mut pub ref return static struct super trait type unsafe use where while yield"),
        words("true false self Self None Some Ok Err"),
        words("i8 i16 i32 i64 i128 isize u8 u16 u32 u64 u128 usize f32 f64 bool char str String Vec Option Result Box Rc RefCell Cell HashMap HashSet BTreeMap BTreeSet VecDeque BinaryHeap"),
        false, true, true, false, false, true, false, false, false, true)),
    PYTHON("Python", "python", "#", new CodeLexer.Spec(
        words("and as assert async await break class continue def del elif else except finally for from global if import in is lambda nonlocal not or pass raise return try while with yield match case"),
        words("True False None NotImplemented Ellipsis self cls __name__ __file__ __doc__"),
        words("abs all any ascii bin bool breakpoint bytearray bytes callable chr classmethod compile complex delattr dict dir divmod enumerate eval exec exit filter float format frozenset getattr globals hasattr hash help hex id input int isinstance issubclass iter len list locals map max min next object oct open ord pow print property quit range repr reversed round set setattr slice sorted staticmethod str sum super tuple type vars zip"
            + " BaseException Exception SystemExit KeyboardInterrupt GeneratorExit StopIteration ArithmeticError OverflowError ZeroDivisionError AssertionError AttributeError EOFError ImportError ModuleNotFoundError LookupError IndexError KeyError MemoryError NameError UnboundLocalError OSError FileNotFoundError FileExistsError PermissionError IsADirectoryError NotADirectoryError TimeoutError RuntimeError NotImplementedError RecursionError SyntaxError IndentationError TypeError ValueError UnicodeError UnicodeDecodeError UnicodeEncodeError Warning UserWarning DeprecationWarning"
            + " math random time json sys collections itertools functools re string dataclasses enum typing copy heapq bisect operator"
            + " term turtle fs peripheral redstone rs rednet colors colours keys textutils gps settings disk parallel paintutils window vector pocket commands multishell shell http bit32 lua cc"),
        true, false, false, true, false, false, false, false, false, false)),
    RUBY("Ruby", "ruby", "#", new CodeLexer.Spec(
        words("alias and begin break case class def defined? do else elsif end ensure for if in module next not or redo rescue retry return super then undef unless until when while yield"),
        words("true false nil self"),
        words("puts print p pp gets require require_relative attr_accessor attr_reader attr_writer raise include extend prepend loop lambda proc"
            + " Array Float Hash Integer String abort at_exit catch exit fail format printf putc rand readline readlines sleep sprintf srand throw warn"
            + " block_given? private public protected module_function define_method method_missing respond_to? freeze frozen? dup clone"
            + " Struct Set JSON Time Comparable Enumerable Kernel Math Object Data StandardError RuntimeError ArgumentError TypeError NameError"
            + " NoMethodError ZeroDivisionError KeyError IndexError StopIteration"
            + " Term Turtle Fs Os Peripheral Redstone Rs Rednet Colors Colours Keys Textutils Http Gps Parallel Settings Disk Shell"
            + " Multishell Window Paintutils Vector Pocket Commands Clipboard Help Io Bit32 Utf8 Lua"),
        true, false, false, false, false, false, false, false, true, true)),
    GO("Go", "go", "//", new CodeLexer.Spec(
        words("break case chan const continue default defer else fallthrough for func go goto if import interface map package range return select struct switch type var"),
        words("true false nil iota"),
        words("append cap clear close complex copy delete imag len make max min new panic print println real recover any bool byte comparable complex64 complex128 error float32 float64 int int8 int16 int32 int64 rune string uint uint8 uint16 uint32 uint64 uintptr"
            + " fmt strings strconv bytes unicode utf8 math bits rand sort slices maps cmp errors os bufio io time sync atomic heap list ring regexp json runtime"
            + " term colors turtle peripheral event redstone rednet fs textutils gps http settings keys parallel computer shell lua"),
        false, true, false, false, true, false, false, false, false, false)),
    JAVA("Java", "java", "//", new CodeLexer.Spec(
        words("abstract assert break case catch class const continue default do else enum extends final finally for goto if implements import instanceof interface native new package private protected public return static strictfp super switch synchronized throw throws transient try void volatile while var record yield sealed permits when"),
        words("true false null this super"),
        words("boolean byte char short int long float double String Object Integer Long Double Boolean Character List ArrayList LinkedList Map HashMap TreeMap Set HashSet Deque ArrayDeque Queue PriorityQueue Iterator System Math Arrays Collections Scanner StringBuilder Optional Stream IntStream Collectors Random Thread"
            + " Exception RuntimeException IllegalArgumentException IllegalStateException ArithmeticException NullPointerException IndexOutOfBoundsException"
            + " Os Term Fs Peripheral Redstone Rednet Colors Http Lua LuaObject Turtle Gps Settings Textutils Parallel Disk Shell Keys"),
        false, true, false, true, false, false, false, false, false, false)),
    CSHARP("C#", "csharp", "//", new CodeLexer.Spec(
        words("abstract as base break case catch checked class const continue default delegate do else enum event explicit extern finally fixed for foreach goto if implicit in interface internal is lock namespace new operator out override params private protected public readonly ref return sealed sizeof stackalloc static struct switch throw try typeof unchecked unsafe using virtual void volatile while var async await record get set init yield where when required with nameof and or not from select group into orderby join let on equals by ascending descending"),
        words("true false null this base"),
        words("bool byte sbyte char decimal double float int uint long ulong short ushort object string dynamic String Console List Dictionary Math StringBuilder HashSet Queue Stack LinkedList SortedDictionary SortedSet PriorityQueue Enumerable Random DateTime TimeSpan Stopwatch Task Regex Convert BigInteger Array Tuple Func Action"
            + " Exception ArgumentException InvalidOperationException IndexOutOfRangeException KeyNotFoundException FormatException DivideByZeroException NullReferenceException"
            + " CC Os Term Fs Peripheral Redstone Rednet Colors Http Lua LuaObject Turtle Gps Settings Textutils Parallel Disk Shell Keys"),
        false, true, false, true, false, false, true, true, false, false)),
    C("C", "c", "//", new CodeLexer.Spec(
        words("auto break case char const continue default do double else enum extern float for goto if inline int"
            + " long register restrict return short signed sizeof static struct switch typedef union unsigned void"
            + " volatile while _Alignas _Alignof _Atomic _Bool _Complex _Generic _Imaginary _Noreturn _Static_assert"
            + " _Thread_local bool"),
        words("NULL true false EOF stdin stdout stderr"),
        words("printf scanf sprintf snprintf sscanf puts putchar getchar fgets fopen fclose fprintf fscanf fread"
            + " fwrite fseek ftell feof remove rename malloc calloc realloc free atoi atof strtol strtod qsort"
            + " bsearch rand srand abs exit abort strlen strcpy strncpy strcat strcmp strncmp strchr strstr strtok"
            + " strdup memcpy memset memmove memcmp isalpha isdigit isspace toupper tolower sqrt pow sin cos tan"
            + " atan2 exp log log10 floor ceil round fabs fmod time clock strftime assert size_t FILE INT_MAX"
            + " cc_bool cc_call_value cc_event_bool cc_event_count cc_event_int cc_event_number cc_event_string"
            + " cc_event_type cc_get_field cc_get_global cc_get_index cc_len cc_lua_call cc_lua_eval cc_method_call"
            + " cc_new_table cc_next cc_nil cc_number cc_release cc_set_field cc_set_index cc_string fs_copy"
            + " fs_delete fs_exists fs_get_free_space fs_get_size fs_is_dir fs_is_read_only fs_list fs_make_dir"
            + " fs_move gps_locate keys_get_name os_cancel_alarm os_cancel_timer os_clock os_day os_epoch"
            + " os_get_computer_id os_get_computer_label os_pull_event os_pull_event_filter os_pull_event_raw"
            + " os_queue_event os_reboot os_set_alarm os_set_computer_label os_shutdown os_sleep os_start_timer"
            + " os_time os_version os_wait_event peripheral_find peripheral_get_names peripheral_get_type"
            + " peripheral_is_present peripheral_wrap rednet_broadcast rednet_close rednet_host rednet_is_open"
            + " rednet_lookup rednet_open rednet_receive rednet_send redstone_get_analog_input"
            + " redstone_get_analog_output redstone_get_bundled_input redstone_get_bundled_output redstone_get_input"
            + " redstone_get_output redstone_set_analog_output redstone_set_bundled_output redstone_set_output"
            + " redstone_test_bundled_input shell_dir shell_run term_blit term_clear term_clear_line"
            + " term_get_background_color term_get_cursor_blink term_get_cursor_pos term_get_size"
            + " term_get_text_color term_is_color term_scroll term_set_background_color term_set_cursor_blink"
            + " term_set_cursor_pos term_set_palette_color term_set_text_color term_write turtle_attack"
            + " turtle_attack_down turtle_attack_up turtle_back turtle_compare turtle_compare_down turtle_compare_up"
            + " turtle_craft turtle_detect turtle_detect_down turtle_detect_up turtle_dig turtle_dig_down"
            + " turtle_dig_up turtle_down turtle_drop turtle_drop_down turtle_drop_up turtle_equip_left"
            + " turtle_equip_right turtle_forward turtle_get_fuel_level turtle_get_fuel_limit turtle_get_item_count"
            + " turtle_get_item_name turtle_get_item_space turtle_get_selected_slot turtle_inspect"
            + " turtle_inspect_down turtle_inspect_up turtle_place turtle_place_down turtle_place_up turtle_refuel"
            + " turtle_select turtle_suck turtle_suck_down turtle_suck_up turtle_transfer_to turtle_turn_left"
            + " turtle_turn_right turtle_up COLOR_BLACK COLOR_BLUE COLOR_BROWN COLOR_CYAN COLOR_GRAY COLOR_GREEN"
            + " COLOR_LIGHT_BLUE COLOR_LIGHT_GRAY COLOR_LIME COLOR_MAGENTA COLOR_ORANGE COLOR_PINK COLOR_PURPLE"
            + " COLOR_RED COLOR_WHITE COLOR_YELLOW"),
        false, true, false, false, false, false, false, true, false, false)),
    CPP("C++", "cpp", "//", new CodeLexer.Spec(
        words("alignas alignof and and_eq asm auto bitand bitor bool break case catch char char8_t char16_t"
            + " char32_t class compl concept const consteval constexpr constinit const_cast continue co_await"
            + " co_return co_yield decltype default delete do double dynamic_cast else enum explicit export extern"
            + " float for friend goto if inline int long mutable namespace new noexcept not not_eq operator or or_eq"
            + " private protected public register reinterpret_cast requires return short signed sizeof static"
            + " static_assert static_cast struct switch template thread_local throw try typedef typeid typename"
            + " union unsigned using virtual void volatile wchar_t while xor xor_eq override final"),
        words("true false nullptr this NULL"),
        words("std cout cin cerr endl string vector array deque list forward_list map multimap set multiset"
            + " unordered_map unordered_set stack queue priority_queue pair tuple make_pair make_tuple tie get"
            + " optional variant visit any span string_view function unique_ptr shared_ptr weak_ptr make_unique"
            + " make_shared move swap forward sort stable_sort find find_if count count_if min max accumulate iota"
            + " reverse lower_bound upper_bound binary_search next_permutation transform getline stringstream"
            + " istringstream ostringstream setw setprecision fixed numeric_limits mt19937 uniform_int_distribution"
            + " chrono printf size_t term os keys redstone peripheral rednet turtle fs gps shell colors value"
            + " lua_call lua_eval"),
        false, true, false, false, false, false, false, true, false, false));

    private final String displayName;
    private final @Nullable String compilerId;
    private final String lineComment;
    private final CodeLexer.@Nullable Spec spec;

    CodeLanguage(String displayName, @Nullable String compilerId, String lineComment, CodeLexer.@Nullable Spec spec) {
        this.displayName = displayName;
        this.compilerId = compilerId;
        this.lineComment = lineComment;
        this.spec = spec;
    }

    private static Set<String> words(String list) {
        return Set.of(list.split(" "));
    }

    public static @Nullable CodeLanguage forName(String name) {
        var dot = name.lastIndexOf('.');
        if (dot <= 0) return LUA;
        return switch (name.substring(dot + 1).toLowerCase(Locale.ROOT)) {
            case "lua" -> LUA;
            case "rs" -> RUST;
            case "py" -> PYTHON;
            case "rb" -> RUBY;
            case "go" -> GO;
            case "java" -> JAVA;
            case "cs" -> CSHARP;
            case "c", "h" -> C;
            case "cpp", "cc", "cxx", "hpp", "hh" -> CPP;
            default -> null;
        };
    }

    public String displayName() {
        return displayName;
    }

    public String lineComment() {
        return lineComment;
    }

    public @Nullable LanguageCompiler compiler() {
        return compilerId == null ? null : Languages.byId(compilerId);
    }

    public int lex(String line, int state, LuaLexer.Sink sink) {
        var s = spec;
        return s == null ? LuaLexer.lex(line, state, sink) : CodeLexer.lex(s, line, state, sink);
    }

    public List<String> keywords() {
        var s = spec;
        if (s == null) return List.of();
        var out = new java.util.ArrayList<String>(s.keywords());
        out.addAll(s.constants());
        out.addAll(s.builtins());
        out.sort(null);
        return out;
    }

    public boolean opensBlock(String code) {
        if (code.isEmpty()) return false;
        var last = code.charAt(code.length() - 1);
        return switch (this) {
            case LUA -> false;
            case PYTHON -> last == ':' || last == '(' || last == '[' || last == '{';
            case RUBY -> last == '{' || last == '(' || last == '[' || last == '|' && code.contains(" do ") || code.endsWith(" do")
                || code.equals("do") || startsWithWord(code, "def", "class", "module", "if", "unless", "while", "until", "case", "begin", "else", "elsif", "when", "rescue", "ensure", "for")
                && !code.endsWith(" end") && !code.equals("end");
            default -> last == '{' || last == '(' || last == '[' || (this != GO && code.endsWith(":") && startsWithWord(code, "case", "default", "public", "private", "protected"));
        };
    }

    public boolean closesBlock(String code) {
        return switch (this) {
            case LUA, PYTHON -> false;
            case RUBY -> code.equals("end") || code.equals("else") || code.equals("elsif") || code.equals("when") || code.equals("rescue") || code.equals("ensure") || code.equals("}");
            default -> code.equals("}") || code.equals(")") || code.equals("]");
        };
    }

    private static boolean startsWithWord(String code, String... words) {
        for (var word : words) {
            if (code.equals(word) || code.startsWith(word + " ") || code.startsWith(word + "(")) return true;
        }
        return false;
    }
}
