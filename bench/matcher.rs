// Host-only baseline. This is not an Android native dependency.
use std::{collections::HashSet,time::Instant,hint::black_box};
fn main() {
    let raw=std::fs::read_to_string("blocklist/domains.txt").unwrap();
    let rules:HashSet<&str>=raw.lines().map(str::trim).filter(|s|!s.is_empty()&&!s.starts_with('#')).collect();
    let samples=["pagead2.googlesyndication.com","play.googleapis.com","a.b.doubleclick.net","mediafire.com"];
    for _ in 0..4 {
        let start=Instant::now();
        let mut hits=0;
        for i in 0..400000 {
            let mut s=black_box(samples[i%4]);
            loop {
                if rules.contains(s){hits+=1;break;}
                if let Some((_,tail))=s.split_once('.') {s=tail;} else {break;}
            }
        }
        assert_eq!(hits,200000);
        println!("Rust suffix ns/op: {}",start.elapsed().as_nanos()/400000);
    }
}
