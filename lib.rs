use jni::objects::{JClass, JString};
use jni::sys::{jboolean, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use gar_lib::GarArchive;
use std::fs;
use std::path::{Component, Path, PathBuf};

fn java_string(env: &mut JNIEnv, value: String) -> jstring {
    match env.new_string(value) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_fs26_gartool_MainActivity_nativeList(
    mut env: JNIEnv,
    _class: JClass,
    archive_path: JString,
) -> jstring {
    let path: String = match env.get_string(&archive_path) {
        Ok(s) => s.into(),
        Err(e) => return java_string(&mut env, format!("ERROR: 无法读取路径：{e}")),
    };
    let archive = match GarArchive::open(&path) {
        Ok(a) => a,
        Err(e) => return java_string(&mut env, format!("ERROR: {e}")),
    };
    let mut names: Vec<String> = archive.files().map(|s| s.to_string()).collect();
    names.sort_unstable();
    let mut out = format!("OK:{}\n", names.len());
    for name in names { out.push_str(&name.replace('\n', " ")); out.push('\n'); }
    java_string(&mut env, out)
}

#[no_mangle]
pub extern "system" fn Java_com_fs26_gartool_MainActivity_nativeExtract(
    mut env: JNIEnv,
    _class: JClass,
    archive_path: JString,
    entry_name: JString,
    output_root: JString,
) -> jstring {
    let archive_path: String = match env.get_string(&archive_path) { Ok(s) => s.into(), Err(e) => return java_string(&mut env, format!("ERROR: {e}")) };
    let entry_name: String = match env.get_string(&entry_name) { Ok(s) => s.into(), Err(e) => return java_string(&mut env, format!("ERROR: {e}")) };
    let output_root: String = match env.get_string(&output_root) { Ok(s) => s.into(), Err(e) => return java_string(&mut env, format!("ERROR: {e}")) };

    let rel = Path::new(&entry_name);
    if rel.as_os_str().is_empty() || rel.components().any(|c| !matches!(c, Component::Normal(_))) {
        return java_string(&mut env, "ERROR: 文件路径不安全，已拒绝提取".to_string());
    }
    let archive = match GarArchive::open(&archive_path) {
        Ok(a) => a,
        Err(e) => return java_string(&mut env, format!("ERROR: {e}")),
    };
    let bytes = match archive.read_file(&entry_name) {
        Ok(b) => b,
        Err(e) => return java_string(&mut env, format!("ERROR: {e}")),
    };
    let root = PathBuf::from(output_root);
    let target = root.join(rel);
    if let Some(parent) = target.parent() {
        if let Err(e) = fs::create_dir_all(parent) { return java_string(&mut env, format!("ERROR: 创建目录失败：{e}")); }
    }
    match fs::write(&target, bytes) {
        Ok(_) => java_string(&mut env, format!("OK:{}", target.display())),
        Err(e) => java_string(&mut env, format!("ERROR: 写入失败：{e}")),
    }
}
