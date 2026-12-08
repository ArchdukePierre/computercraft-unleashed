#[derive(Clone, PartialEq)]
struct Board {
    w: usize,
    h: usize,
    cells: Vec<bool>,
}

impl Board {
    fn parse(s: &str) -> Board {
        let rows: Vec<&str> = s.lines().collect();
        let h = rows.len();
        let w = rows[0].len();
        let cells = rows.iter().flat_map(|r| r.chars().map(|c| c == '#')).collect();
        Board { w, h, cells }
    }

    fn alive(&self, r: i32, c: i32) -> bool {
        let rr = (r + self.h as i32) % self.h as i32;
        let cc = (c + self.w as i32) % self.w as i32;
        self.cells[rr as usize * self.w + cc as usize]
    }

    fn step(&self) -> Board {
        let mut next = self.clone();
        for r in 0..self.h {
            for c in 0..self.w {
                let mut n = 0;
                for dr in -1..=1 {
                    for dc in -1..=1 {
                        if (dr, dc) != (0, 0) && self.alive(r as i32 + dr, c as i32 + dc) {
                            n += 1;
                        }
                    }
                }
                let cur = self.cells[r * self.w + c];
                next.cells[r * self.w + c] = matches!((cur, n), (true, 2) | (true, 3) | (false, 3));
            }
        }
        next
    }

    fn render(&self) -> String {
        self.cells
            .chunks(self.w)
            .map(|row| row.iter().map(|&b| if b { '#' } else { '.' }).collect::<String>())
            .collect::<Vec<_>>()
            .join("\n")
    }
}

fn main() {
    let mut b = Board::parse(".#......\n..#.....\n###.....\n........\n........\n........");
    for gen in 0..4 {
        println!("gen {}:\n{}", gen, b.render());
        b = b.step();
    }
    let count = b.cells.iter().filter(|&&x| x).count();
    println!("alive {}", count);
    let blinker = Board::parse(".....\n..#..\n..#..\n..#..\n.....");
    println!("{}", blinker.step().step() == blinker);
}
