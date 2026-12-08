#include <iostream>
#include <sstream>
#include <map>
#include <vector>
#include <algorithm>
#include <cctype>
#include <string>
int main() {
    std::string text = "It was the best of times, it was the worst of times; it was the age of wisdom, "
                       "it was the age of foolishness.";
    std::map<std::string, int> freq;
    std::string word;
    for (char ch : text) {
        if (std::isalpha(static_cast<unsigned char>(ch))) {
            word += static_cast<char>(std::tolower(static_cast<unsigned char>(ch)));
        } else if (!word.empty()) {
            ++freq[word];
            word.clear();
        }
    }
    if (!word.empty()) ++freq[word];
    for (const auto& [w, n] : freq) std::cout << w << ':' << n << ' ';
    std::cout << '\n';
    std::vector<std::pair<std::string, int>> sorted(freq.begin(), freq.end());
    std::sort(sorted.begin(), sorted.end(), [](const auto& a, const auto& b) {
        return a.second != b.second ? a.second > b.second : a.first < b.first;
    });
    for (std::size_t i = 0; i < 4 && i < sorted.size(); i++) std::cout << sorted[i].first << " x" << sorted[i].second << '\n';
    std::istringstream in(text);
    std::size_t count = 0, longest = 0;
    std::string longest_word;
    while (in >> word) {
        count++;
        if (word.size() > longest) { longest = word.size(); longest_word = word; }
    }
    std::cout << count << " tokens, longest " << longest_word << '\n';
}
