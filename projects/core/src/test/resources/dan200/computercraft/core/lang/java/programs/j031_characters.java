public class Main {
    public static void main(String[] args) {
        String s = "Hello World 123!";
        int letters = 0, digits = 0, spaces = 0, upper = 0, other = 0;
        for (char c : s.toCharArray()) {
            if (Character.isLetter(c)) letters++;
            if (Character.isDigit(c)) digits++;
            if (Character.isWhitespace(c)) spaces++;
            if (Character.isUpperCase(c)) upper++;
            if (!Character.isLetterOrDigit(c) && c != ' ') other++;
        }
        System.out.println(letters + " " + digits + " " + spaces + " " + upper + " " + other);
        System.out.println(Character.toUpperCase('q') + "" + Character.toLowerCase('Q'));
        System.out.println(Character.getNumericValue('7') + " " + Character.digit('f', 16) + " " + Character.forDigit(11, 16));
        System.out.println((int) Character.toUpperCase('a') + " " + Character.isLetter('_'));
        StringBuilder caesar = new StringBuilder();
        for (char c : "attack at dawn".toCharArray()) {
            if (Character.isLowerCase(c)) caesar.append((char) ('a' + (c - 'a' + 3) % 26));
            else caesar.append(c);
        }
        System.out.println(caesar);
        char c = 'a';
        for (int i = 0; i < 5; i++) System.out.print(c++);
        System.out.println();
        char z = 'z';
        z++;
        System.out.println((int) z);
        int[] freq = new int[26];
        for (char ch : "banana".toCharArray()) freq[ch - 'a']++;
        for (int i = 0; i < 26; i++) if (freq[i] > 0) System.out.print((char) ('a' + i) + "" + freq[i] + " ");
        System.out.println();
        System.out.println(Character.isAlphabetic('Z') + " " + Character.isSpaceChar(' '));
        System.out.println('a' < 'b');
        System.out.println((char) 97);
        Character boxed = 'k';
        System.out.println(boxed.charValue() + 1);
        System.out.println(boxed + "!");
        System.out.println(Character.toString(65) + Character.valueOf('B') + String.valueOf((char) 67));
    }
}
