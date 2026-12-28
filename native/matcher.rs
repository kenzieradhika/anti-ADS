// Little-endian table of (n+1) offsets followed by sorted ASCII rules.
// No retained JNI references or native allocations.
use std::{ffi::c_void,cmp::Ordering,slice};
type Ptr=*mut c_void;
extern "C" { fn with_arrays(env:Ptr, name:Ptr, table:Ptr)->i32; }

#[no_mangle]
pub unsafe extern "system" fn Java_id_wok_antiiklan_RustIndex_lookup(
    env:Ptr,_class:Ptr,name:Ptr,table:Ptr
)->i32 { with_arrays(env,name,table) }

fn lookup(q:&[u8], data:&[u8])->Option<i32> {
    let offset=|i:usize|->Option<usize>{
        Some(u32::from_le_bytes(data.get(i*4..i*4+4)?.try_into().ok()?) as usize)
    };
    let first=offset(0)?;
    if first<4 || first%4!=0 || first>data.len(){return None;}
    let count=first/4-1;
    for start in 0..q.len() {
        if start>0 && q[start-1]!=b'.'{continue;}
        let (mut lo,mut hi)=(0,count);
        while lo<hi {
            let mid=(lo+hi)/2;
            let word=data.get(offset(mid)?..offset(mid+1)?)?;
            match word.cmp(&q[start..]) {
                Ordering::Less=>lo=mid+1,
                Ordering::Greater=>hi=mid,
                Ordering::Equal=>return Some(start as i32),
            }
        }
    }
    Some(-1)
}

// SAFETY: bridge.c pins the UTF-8 string and borrows the direct buffer for this call.
#[no_mangle]
pub unsafe extern "C" fn lookup_bytes(q:*const u8,n:i32,t:*const u8,len:i32)->i32{
    if q.is_null()||t.is_null()||!(1..=253).contains(&n)||!(4..=2097152).contains(&len){return -2;}
    lookup(slice::from_raw_parts(q,n as usize),slice::from_raw_parts(t,len as usize)).unwrap_or(-2)
}
