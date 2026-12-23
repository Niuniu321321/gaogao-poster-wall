#!/usr/bin/env python3
"""Manual APK assembly with embedded Chaquopy Python 3.11.

Gradle cannot run in this build environment (its daemon/network are
blocked), so this replicates the Chaquopy Gradle plugin's asset
layout (verified against the plugin 16.0.0 sources) and packs the
APK with the existing javac/aapt2/d8/zipalign/apksigner toolchain.

Chaquopy artifacts (downloaded once, see README) live in
$CHAQUOPY_DIR (default ~/workspace/tools/chaquopy):
  chaquopy_java-16.0.0.jar, annotations.jar, cacert.pem,
  bootstrap-16.0.0-3.11.imy,
  libchaquopy_java-16.0.0-3.11-<abi>.so, chaquopy-16.0.0-3.11-<abi>.so,
  target-<abi>-31110.zip, target-stdlib-31110.zip, wheels/*.whl
"""
import hashlib
import json
import os
import shutil
import subprocess
import sys
import zipfile

ROOT = os.path.dirname(os.path.abspath(__file__))
TOOLS = os.path.expanduser("~/workspace/tools")
CQ = os.environ.get("CHAQUOPY_DIR", os.path.join(TOOLS, "chaquopy"))
# QuickJS wrapper (wang.harlon.quickjs 2.1.0, Apache-2.0) for JS
# spiders: wrapper-java jar + wrapper-android classes.jar + per-ABI
# libquickjs-android-wrapper.so, downloaded once from Maven Central.
QJ = os.environ.get("QUICKJS_DIR", os.path.join(TOOLS, "quickjs"))
# Gson + Jsoup (Apache-2.0 / MIT) for jar spiders: the spider jar
# from the user's config references them but does not bundle them.
JS_ = os.environ.get("JARSPIDER_DIR", os.path.join(TOOLS, "jarspider"))
JDK = os.path.join(TOOLS, "jdk")
SDK = os.path.join(TOOLS, "android-sdk")
BT = os.path.join(SDK, "build-tools/34.0.0")
ANDROID_JAR = os.path.join(SDK, "platforms/android-34/android.jar")
OUT = os.environ.get("OUT", os.path.join(
    ROOT, "gaogao-poster-wall-v0.7.26.apk"))
ABIS = ["arm64-v8a", "armeabi-v7a"]
BOOTSTRAP_NATIVE = ["_bz2.so", "_ctypes.so", "_datetime.so", "_lzma.so",
                    "_random.so", "_sha512.so", "_struct.so", "binascii.so",
                    "math.so", "mmap.so", "zlib.so"]


def run(*args):
    print("+", " ".join(args))
    env=dict(os.environ); env["PATH"]=os.path.join(JDK,"bin")+":"+env.get("PATH","")
    subprocess.run(args, check=True, env=env)


def make_zip(entries, out_path):
    """entries: list of (arcname, bytes). Stored, reproducible-ish."""
    with zipfile.ZipFile(out_path, "w", zipfile.ZIP_DEFLATED) as z:
        for name, data in sorted(entries):
            z.writestr(name, data)


def main():
    build = os.path.join(ROOT, "build")
    shutil.rmtree(build, ignore_errors=True)
    os.makedirs(os.path.join(build, "classes"))
    os.makedirs(os.path.join(build, "dex"))
    asset_dir = os.path.join(build, "assets/chaquopy")
    os.makedirs(asset_dir)

    # ---- Chaquopy assets ----
    shutil.copy(os.path.join(CQ, "bootstrap-16.0.0-3.11.imy"),
                os.path.join(asset_dir, "bootstrap.imy"))
    shutil.copy(os.path.join(CQ, "target-stdlib-31110.zip"),
                os.path.join(asset_dir, "stdlib-common.imy"))
    shutil.copy(os.path.join(CQ, "cacert.pem"),
                os.path.join(asset_dir, "cacert.pem"))

    # app.imy from python/
    entries = []
    for base, _dirs, files in os.walk(os.path.join(ROOT, "python")):
        for f in files:
            if "__pycache__" in base or f.endswith(".pyc"): continue
            p = os.path.join(base, f)
            entries.append((os.path.relpath(p, os.path.join(ROOT, "python")),
                            open(p, "rb").read()))
    make_zip(entries, os.path.join(asset_dir, "app.imy"))

    # requirements: pure-python files -> common, .so -> per-ABI
    common, per_abi = {}, {a: {} for a in ABIS}
    wheels = os.path.join(CQ, "wheels")
    for wf in sorted(os.listdir(wheels)):
        if not wf.endswith(".whl"):
            continue
        abi = next((a for a in ABIS if a.replace("-", "_") in wf), None)
        with zipfile.ZipFile(os.path.join(wheels, wf)) as z:
            for name in z.namelist():
                if name.endswith("/") or ".dist-info/" in name:
                    continue
                # chaquopy-* native-dependency wheels (libxml2/libxslt/
                # libffi): only chaquopy/lib/*.so is needed at runtime --
                # the importer extracts DT_NEEDED libs from there.
                # Headers/pkgconfig are build-time only.
                if name.startswith("chaquopy/") and not (
                        name.startswith("chaquopy/lib/")
                        and name.endswith(".so")):
                    continue
                data = z.read(name)
                if name.endswith(".so") and abi:
                    per_abi[abi][name] = data
                elif name.endswith(".so"):
                    continue
                else:
                    common[name] = data
    # Native dependency closure: DT_NEEDED of the bundled extension
    # modules that is not satisfied by the target jniLibs
    # (libssl/libcrypto_chaquopy) or system libs must be present as
    # chaquopy/lib/*.so in each ABI's requirements zip, or dlopen
    # fails on device (lxml etree.so -> libxslt/libexslt/libxml2,
    # _cffi_backend.so -> libffi).
    for abi in ABIS:
        for lib in ("libxml2.so", "libxslt.so", "libexslt.so",
                    "libffi.so"):
            assert f"chaquopy/lib/{lib}" in per_abi[abi], \
                f"missing chaquopy/lib/{lib} for {abi} " \
                f"(download chaquopy-* wheels into {wheels})"
    make_zip(list(common.items()),
             os.path.join(asset_dir, "requirements-common.imy"))
    for abi in ABIS:
        make_zip(list(per_abi[abi].items()),
                 os.path.join(asset_dir, f"requirements-{abi}.imy"))

    # stdlib native + bootstrap-native + jni libs
    lib_dir = os.path.join(build, "lib")
    for abi in ABIS:
        short = "arm64" if abi == "arm64-v8a" else "v7a"
        dynload, jni = {}, {}
        with zipfile.ZipFile(os.path.join(
                CQ, f"target-{short}-31110.zip")) as z:
            for name in z.namelist():
                if name.startswith(f"lib-dynload/{abi}/") and name.endswith(".so"):
                    dynload[os.path.basename(name)] = z.read(name)
                elif name.startswith(f"jniLibs/{abi}/") and name.endswith(".so"):
                    jni[os.path.basename(name)] = z.read(name)
        make_zip([(n, d) for n, d in dynload.items()
                  if n not in BOOTSTRAP_NATIVE],
                 os.path.join(asset_dir, f"stdlib-{abi}.imy"))
        bdir = os.path.join(asset_dir, "bootstrap-native", abi)
        os.makedirs(os.path.join(bdir, "java"))
        for n in BOOTSTRAP_NATIVE:
            if n in dynload:
                open(os.path.join(bdir, n), "wb").write(dynload[n])
        shutil.copy(os.path.join(CQ, f"chaquopy-16.0.0-3.11-{abi}.so"),
                    os.path.join(bdir, "java/chaquopy.so"))
        ldir = os.path.join(lib_dir, abi)
        os.makedirs(ldir)
        for n, d in jni.items():
            open(os.path.join(ldir, n), "wb").write(d)
        shutil.copy(os.path.join(CQ, f"libchaquopy_java-16.0.0-3.11-{abi}.so"),
                    os.path.join(ldir, "libchaquopy_java.so"))

    # build.json with sha1 of every chaquopy asset (plugin format)
    assets = {}
    for base, _dirs, files in os.walk(asset_dir):
        for f in files:
            if "__pycache__" in base or f.endswith(".pyc"): continue
            p = os.path.join(base, f)
            rel = os.path.relpath(p, asset_dir)
            assets[rel] = hashlib.sha1(open(p, "rb").read()).hexdigest()
    with open(os.path.join(asset_dir, "build.json"), "w") as fh:
        json.dump({"python_version": "3.11", "assets": assets,
                   "extract_packages": []}, fh, indent=4)

    # ---- Java compile + dex ----
    java_files = []
    for base, _dirs, files in os.walk(os.path.join(ROOT, "src")):
        java_files += [os.path.join(base, f) for f in files
                       if f.endswith(".java")]
    qj_jars = [os.path.join(QJ, "wrapper-java-2.1.0.jar"),
               os.path.join(QJ, "wrapper-android-classes.jar"),
               os.path.join(JS_, "gson-2.10.1.jar"),
               os.path.join(JS_, "jsoup-1.17.2.jar"),
               # OkHttp 3.12 + Okio (Apache-2.0): spider shells
               # (嗷呜 Amns) download their real jar via OkHttp.
               os.path.join(JS_, "okhttp-3.12.13.jar"),
               os.path.join(JS_, "okio-1.17.2.jar")]
    for jar in qj_jars:
        assert os.path.exists(jar), f"missing {jar} (download from Maven Central)"
    cp = ":".join([ANDROID_JAR,
                   os.path.join(CQ, "chaquopy_java-16.0.0.jar"),
                   os.path.join(CQ, "annotations.jar")] + qj_jars)
    run(os.path.join(JDK, "bin/javac"), "-encoding", "UTF-8",
        "-source", "8", "-target", "8", "-cp", cp,
        "-d", os.path.join(build, "classes"), *java_files)
    class_files = []
    for base, _dirs, files in os.walk(os.path.join(build, "classes")):
        class_files += [os.path.join(base, f) for f in files
                        if f.endswith(".class")]
    run(os.path.join(JDK, "bin/java"), "-Xmx512m", "-cp",
        os.path.join(BT, "lib/d8.jar"), "com.android.tools.r8.D8",
        "--lib", ANDROID_JAR, "--min-api", "26",
        "--output", os.path.join(build, "dex"),
        *(class_files + [os.path.join(CQ, "chaquopy_java-16.0.0.jar"),
                         os.path.join(CQ, "annotations.jar")] + qj_jars))

    # ---- Resources + pack ----
    run(os.path.join(BT, "aapt2"), "compile", "--dir",
        os.path.join(ROOT, "res"), "-o", os.path.join(build, "res.zip"))
    unsigned = os.path.join(build, "unsigned.apk")
    run(os.path.join(BT, "aapt2"), "link", "-o", unsigned, "-I", ANDROID_JAR,
        "--manifest", os.path.join(ROOT, "AndroidManifest.xml"),
        os.path.join(build, "res.zip"))
    with zipfile.ZipFile(unsigned, "a", zipfile.ZIP_DEFLATED) as z:
        z.write(os.path.join(build, "dex/classes.dex"), "classes.dex")
        # splash asset stored so MediaPlayer can use openFd
        splash = os.path.join(ROOT, "assets/splash.mp4")
        if os.path.exists(splash):
            z.write(splash, "assets/splash.mp4",
                    compress_type=zipfile.ZIP_STORED)
        for base, _dirs, files in os.walk(asset_dir):
            for f in files:
                p = os.path.join(base, f)
                rel = "assets/chaquopy/" + os.path.relpath(p, asset_dir)
                z.write(p, rel, compress_type=zipfile.ZIP_STORED)
        # JS spider shim asset
        shim = os.path.join(ROOT, "assets/js/gaogao-shim.js")
        assert os.path.exists(shim), "missing assets/js/gaogao-shim.js"
        z.write(shim, "assets/js/gaogao-shim.js",
                compress_type=zipfile.ZIP_STORED)
        for abi in ABIS:
            for f in sorted(os.listdir(os.path.join(lib_dir, abi))):
                z.write(os.path.join(lib_dir, abi, f), f"lib/{abi}/{f}",
                        compress_type=zipfile.ZIP_STORED)
            qj_so = os.path.join(QJ, abi, "libquickjs-android-wrapper.so")
            assert os.path.exists(qj_so), f"missing {qj_so} for {abi}"
            z.write(qj_so, f"lib/{abi}/libquickjs-android-wrapper.so",
                    compress_type=zipfile.ZIP_STORED)
    aligned = os.path.join(build, "aligned.apk")
    run(os.path.join(BT, "zipalign"), "-f", "-p", "4", unsigned, aligned)
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    run(os.path.join(BT, "apksigner"), "sign",
        "--ks", os.path.join(ROOT, "debug.keystore"),
        "--ks-pass", "pass:android", "--key-pass", "pass:android",
        "--out", OUT, aligned)
    run(os.path.join(BT, "apksigner"), "verify", "--verbose", OUT)
    run(os.path.join(BT, "aapt2"), "dump", "badging", OUT)
    print("APK", OUT, os.path.getsize(OUT),
          hashlib.sha256(open(OUT, "rb").read()).hexdigest())


if __name__ == "__main__":
    main()
