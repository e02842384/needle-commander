import os, sys, shutil
from huggingface_hub import hf_hub_download, list_repo_files

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
NAT = os.path.join(ROOT, "app/src/main/native/arm64-v8a")
ASSETS = os.path.join(ROOT, "app/src/main/assets")
os.makedirs(NAT, exist_ok=True); os.makedirs(ASSETS, exist_ok=True)

for repo, weights, v3 in [("Cactus-Compute/needle3", "needle3.cact", True),
                          ("Cactus-Compute/needle2", "needle2.cact", False)]:
    try:
        files = list_repo_files(repo)
    except Exception as e:
        print("skip", repo, e); continue
    print(repo, "->", [f for f in files if "android" in f or f.endswith(".cact")])
    plat = [f for f in files if f.startswith("android-arm64/")]
    if not plat:
        continue
    for f in plat:
        shutil.copyfile(hf_hub_download(repo, f), os.path.join(NAT, os.path.basename(f)))
    if weights in files:
        shutil.copyfile(hf_hub_download(repo, weights), os.path.join(ASSETS, "needle.cact"))
    with open(os.path.join(ROOT, "app/src/main/cpp/gen.cmake"), "w") as g:
        g.write("add_compile_definitions(NEEDLE_V3=1)\n" if v3 else "# needle v2\n")
    print("OK", repo, os.listdir(NAT), os.listdir(ASSETS))
    sys.exit(0)
print("No Android engine found"); sys.exit(1)
