import java.util.*;

public class Main {
    public static void main(String[] args) {
        String json = """
            {
              "name": "Ada",
              "age": 36
            }
            """;
        System.out.print(json);
        String poem = """
            Roses are red,
              violets are blue,\
             sugar is sweet
            and so are you.""";
        System.out.println(poem);
        var list = new ArrayList<String>();
        list.add("x");
        var map = new HashMap<String, List<Integer>>();
        map.put("k", List.of(1, 2));
        for (var e : map.entrySet()) {
            var v = e.getValue();
            System.out.println(e.getKey() + " " + v);
        }
        var n = 10;
        var d = 2.5;
        var s = "s";
        var c = 'c';
        System.out.println(n + d + s + c);
        var arr = new int[]{1, 2, 3};
        System.out.println(arr.length);
        String quoted = """
            He said "hi" \t and left.
            Escapes: \\ \"""
            """;
        System.out.print(quoted);
    }
}
