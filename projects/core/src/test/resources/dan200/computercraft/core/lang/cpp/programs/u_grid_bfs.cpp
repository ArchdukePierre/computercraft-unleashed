#include <iostream>
#include <vector>
#include <queue>
#include <string>
int main() {
    std::vector<std::string> grid = {
        "S.#.......",
        ".##.####.#",
        "....#....#",
        "##.##.##.#",
        "......#..E",
    };
    int rows = static_cast<int>(grid.size()), cols = static_cast<int>(grid[0].size());
    std::vector<std::vector<int>> dist(rows, std::vector<int>(cols, -1));
    std::queue<std::pair<int, int>> q;
    q.push({0, 0});
    dist[0][0] = 0;
    const int dr[] = {1, -1, 0, 0}, dc[] = {0, 0, 1, -1};
    while (!q.empty()) {
        auto [r, c] = q.front();
        q.pop();
        for (int k = 0; k < 4; k++) {
            int nr = r + dr[k], nc = c + dc[k];
            if (nr < 0 || nc < 0 || nr >= rows || nc >= cols || grid[nr][nc] == '#' || dist[nr][nc] != -1) continue;
            dist[nr][nc] = dist[r][c] + 1;
            q.push({nr, nc});
        }
    }
    std::cout << "steps to E: " << dist[rows - 1][cols - 1] << '\n';
    int r = rows - 1, c = cols - 1;
    while (dist[r][c] > 0) {
        for (int k = 0; k < 4; k++) {
            int pr = r + dr[k], pc = c + dc[k];
            if (pr >= 0 && pc >= 0 && pr < rows && pc < cols && dist[pr][pc] == dist[r][c] - 1) {
                r = pr;
                c = pc;
                break;
            }
        }
        if (grid[r][c] == '.') grid[r][c] = '*';
    }
    for (const auto& line : grid) std::cout << line << '\n';
}
