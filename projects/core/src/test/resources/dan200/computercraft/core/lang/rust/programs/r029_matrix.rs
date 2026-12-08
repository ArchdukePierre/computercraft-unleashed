const N: usize = 3;

fn mul(a: &[[i64; N]; N], b: &[[i64; N]; N]) -> [[i64; N]; N] {
    let mut r = [[0i64; N]; N];
    for i in 0..N {
        for j in 0..N {
            for k in 0..N {
                r[i][j] += a[i][k] * b[k][j];
            }
        }
    }
    r
}

fn transpose(m: &Vec<Vec<i32>>) -> Vec<Vec<i32>> {
    let rows = m.len();
    let cols = m[0].len();
    (0..cols).map(|c| (0..rows).map(|r| m[r][c]).collect()).collect()
}

fn main() {
    let a = [[1, 2, 3], [4, 5, 6], [7, 8, 9]];
    let id = [[1, 0, 0], [0, 1, 0], [0, 0, 1]];
    println!("{:?}", mul(&a, &id) == a);
    let sq = mul(&a, &a);
    for row in sq.iter() {
        println!("{}", row.iter().map(|x| format!("{:4}", x)).collect::<String>());
    }
    let m = vec![vec![1, 2], vec![3, 4], vec![5, 6]];
    println!("{:?}", transpose(&m));
    let mut grid = vec![vec!['.'; 5]; 3];
    grid[1][2] = '#';
    grid[0][4] = '@';
    for row in &grid {
        println!("{}", row.iter().collect::<String>());
    }
    let diag: i64 = (0..N).map(|i| sq[i][i]).sum();
    println!("trace {}", diag);
    let flat: Vec<i32> = m.concat();
    println!("{:?}", flat);
    let mut board = [[0u8; 4]; 4];
    for (i, row) in board.iter_mut().enumerate() {
        for (j, cell) in row.iter_mut().enumerate() {
            *cell = (i * 4 + j) as u8;
        }
    }
    println!("{:?}", board[2]);
    println!("{}", board.iter().flatten().map(|&x| x as u32).sum::<u32>());
}
