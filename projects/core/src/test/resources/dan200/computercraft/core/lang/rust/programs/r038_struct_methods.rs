use std::fmt;

#[derive(Debug, Clone, PartialEq)]
struct Student {
    name: String,
    grades: Vec<u32>,
}

impl Student {
    fn new(name: &str) -> Self {
        Student { name: name.to_string(), grades: Vec::new() }
    }
    fn add(&mut self, g: u32) -> &mut Self {
        self.grades.push(g);
        self
    }
    fn average(&self) -> Option<f64> {
        if self.grades.is_empty() {
            None
        } else {
            Some(self.grades.iter().sum::<u32>() as f64 / self.grades.len() as f64)
        }
    }
}

impl fmt::Display for Student {
    fn fmt(&self, f: &mut fmt::Formatter) -> fmt::Result {
        match self.average() {
            Some(avg) => write!(f, "{:<6} {:>5.1}", self.name, avg),
            None => write!(f, "{:<6}   n/a", self.name),
        }
    }
}

struct Classroom {
    students: Vec<Student>,
}

impl Classroom {
    fn best(&self) -> Option<&Student> {
        self.students
            .iter()
            .filter(|s| s.average().is_some())
            .max_by(|a, b| a.average().unwrap().partial_cmp(&b.average().unwrap()).unwrap())
    }
    fn find_mut(&mut self, name: &str) -> Option<&mut Student> {
        self.students.iter_mut().find(|s| s.name == name)
    }
}

fn main() {
    let mut ann = Student::new("Ann");
    ann.add(90).add(85).add(77);
    let mut bob = Student::new("Bob");
    bob.add(60);
    let cy = Student::new("Cy");
    let mut room = Classroom { students: vec![ann, bob, cy] };
    for s in &room.students {
        println!("{}", s);
    }
    println!("{:?}", room.best().map(|s| &s.name));
    if let Some(b) = room.find_mut("Bob") {
        b.add(100).add(100);
    }
    println!("{}", room.students[1]);
    println!("{:?}", room.best().map(|s| s.name.clone()));
    let names: Vec<&str> = room.students.iter().map(|s| s.name.as_str()).collect();
    println!("{}", names.join("/"));
    let copy = room.students[0].clone();
    println!("{}", copy == room.students[0]);
    room.students.retain(|s| s.average().is_some());
    println!("{}", room.students.len());
    room.students.sort_by(|a, b| b.average().partial_cmp(&a.average()).unwrap());
    println!("{:?}", room.students.iter().map(|s| &s.name).collect::<Vec<_>>());
}
