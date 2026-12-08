import java.util.*;

public class Main {
    public static void main(String[] args) {
        Integer a = 127, b = 127, c = 128, d = 128;
        System.out.println((a == b) + " " + (c == d) + " " + c.equals(d) + " " + (c.intValue() == d));
        Long l1 = 127L, l2 = 127L, l3 = 1000L, l4 = 1000L;
        System.out.println((l1 == l2) + " " + (l3 == l4) + " " + l3.equals(l4) + " " + l3.equals(1000));
        Integer x = null;
        try {
            int y = x;
            System.out.println(y);
        } catch (NullPointerException e) {
            System.out.println("NPE on unboxing");
        }
        List<Integer> list = new ArrayList<>(List.of(10, 20, 30));
        list.remove(Integer.valueOf(10));
        list.remove(0);
        System.out.println(list);
        System.out.println(Integer.parseInt("-123") + Integer.valueOf("77") + " " + Double.parseDouble("1e3") + " " + Long.parseLong("123456789012"));
        try {
            Integer.parseInt("12x");
        } catch (NumberFormatException e) {
            System.out.println(e.getMessage());
        }
        try {
            Integer.parseInt("");
        } catch (NumberFormatException e) {
            System.out.println(e.getMessage());
        }
        try {
            Double.parseDouble("abc");
        } catch (NumberFormatException e) {
            System.out.println(e.getMessage());
        }
        System.out.println(Integer.toString(255, 2) + " " + Integer.toHexString(255) + " " + Integer.toOctalString(255) + " " + Integer.toBinaryString(5));
        System.out.println(Integer.MAX_VALUE + 1 + " " + (Integer.MIN_VALUE - 1) + " " + Integer.MIN_VALUE / -1 + " " + Math.abs(Integer.MIN_VALUE));
        System.out.println(Integer.compare(3, 7) + " " + Integer.valueOf(5).compareTo(3) + " " + Double.compare(0.1 + 0.2, 0.3) + " " + Boolean.compare(true, false));
        System.out.println(Character.isDigit('5') + " " + Character.isLetter('x') + " " + Character.getNumericValue('z') + " " + (int) Character.forDigit(15, 16));
        double dd = 10;
        float ff = 3;
        long ll = 'a';
        System.out.println(dd + " " + ff + " " + ll + " " + (dd / 4) + " " + (ff / 2) + " " + (1 / 3f) + " " + (2 / 3.0));
        Object o = 42;
        System.out.println(o instanceof Integer i ? "int " + (i + 1) : "other");
        Object[] objs = {1, 2L, 3.0, 4.0f, 'c', "s", true, (short) 7, (byte) 8};
        for (Object obj : objs) System.out.print(obj.getClass().getSimpleName() + " ");
        System.out.println();
        System.out.println(Integer.valueOf(65).equals(65) + " " + Long.valueOf(65).equals(65) + " " + new Object().equals(null));
        int total = 0;
        for (Integer v : List.of(1, 2, 3)) total += v;
        System.out.println(total);
        System.out.println(Integer.sum(Integer.MAX_VALUE, 1) + " " + Long.sum(Long.MAX_VALUE, 1) + " " + Integer.reverse(8) + " " + Integer.rotateLeft(1, 33));
        System.out.println(Double.MIN_VALUE > 0 ? "positive" : "zero");
        System.out.println(Short.parseShort("123") + Byte.parseByte("12") + " " + Float.parseFloat("2.5") + " " + Boolean.valueOf("yes"));
        char ch = 'x';
        Character boxed = ch;
        int code = boxed;
        System.out.println(code + " " + (char) (code + 1) + " " + Character.valueOf('q').compareTo('a'));
        System.out.println(Integer.toUnsignedString(-1) + " " + Integer.parseUnsignedInt("4294967295") + " " + Integer.divideUnsigned(-1, 2) + " " + Long.toUnsignedString(-1L));
    }
}
