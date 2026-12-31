fn main() {
    println!("cargo:rerun-if-changed=app.manifest");
    println!("cargo:rerun-if-changed=../dist/demo.html");
    embed_resource::compile("app.rc", embed_resource::NONE)
        .manifest_required()
        .expect("the manifest could not be embedded");
}
