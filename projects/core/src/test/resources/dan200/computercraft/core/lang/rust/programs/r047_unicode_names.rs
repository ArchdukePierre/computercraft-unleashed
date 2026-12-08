struct Année { mois: u32, jour_férié: bool }
fn größe(x: f64) -> f64 { x * 2.0 }
fn main() {
    let été = 5;
    let ete = 6;
    let a = Année { mois: 3, jour_férié: true };
    println!("{} {} {} {} {}", été, ete, größe(1.5), a.mois, a.jour_férié);
    let 名前 = "名前";
    println!("{}", 名前);
}
