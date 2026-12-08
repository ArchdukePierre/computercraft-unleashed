public class Main {
    public static void main(String[] args) {
        String text = "Hello, World! 123 _x";
        int letters = 0, digits = 0, spaces = 0, upper = 0, other = 0;
        for (char c : text.toCharArray()) {
            if (Character.isLetter(c)) letters++;
            if (Character.isDigit(c)) digits++;
            if (Character.isWhitespace(c)) spaces++;
            if (Character.isUpperCase(c)) upper++;
            if (!Character.isLetterOrDigit(c)) other++;
        }
        System.out.println(letters + " " + digits + " " + spaces + " " + upper + " " + other);
        char c = 'a';
        c += 2;
        c++;
        System.out.println(c + " " + (int) c + " " + (char) (c + 1) + " " + (c + 1) + " " + Character.toUpperCase(c) + " " + Character.getNumericValue('7'));
        System.out.println(Character.isAlphabetic('q') + " " + Character.toChars(97)[0] + " " + Character.toString(66) + " " + Character.digit('f', 16) + " " + Character.forDigit(11, 16));
        StringBuilder caesar = new StringBuilder();
        for (char ch : "Attack at Dawn!".toCharArray()) {
            if (Character.isUpperCase(ch)) caesar.append((char) ('A' + (ch - 'A' + 3) % 26));
            else if (Character.isLowerCase(ch)) caesar.append((char) ('a' + (ch - 'a' + 3) % 26));
            else caesar.append(ch);
        }
        System.out.println(caesar);
        int[] freq = new int[26];
        for (char ch : "the quick brown fox jumps over the lazy dog".toCharArray()) if (ch != ' ') freq[ch - 'a']++;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 26; i++) if (freq[i] > 1) sb.append((char) ('a' + i)).append(freq[i]);
        System.out.println(sb);
        char[] arr = {'d', 'a', 'c', 'b'};
        java.util.Arrays.sort(arr);
        System.out.println(String.valueOf(arr) + " " + Character.compare('a', 'b') + " " + ('a' < 'b') + " " + (char) 0x41 + " " + 'B' + " " + "\t".length());
        String s = "a1b2c3";
        int sum = 0;
        for (int i = 0; i < s.length(); i++) if (Character.isDigit(s.charAt(i))) sum += s.charAt(i) - '0';
        System.out.println(sum + " " + s.chars().filter(Character::isLetter).count() + " " + Character.valueOf('z').compareTo('a'));
    }
}
