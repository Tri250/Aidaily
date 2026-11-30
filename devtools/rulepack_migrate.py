"""把页面树机型脚本（catalog TOML）的元数据迁出 RulePack 草案（ADR-0047）。

只迁数据不迁行为：models / build / 段名清单变成包字段，页面树与例外 `.py` 仍是唯一
被执行的来源。草案标 safe_mode=unverified——没在真机上对拍之前，它只是待验证的数据，
不是适配成果（AGENTS.md 对 adapt gen 的同一立场）。

用法：
    python devtools/rulepack_migrate.py [--out 输出目录] [--manifest 清单路径]

--out 写出草案 JSON；不给 --out 就只做体检，一个文件都不写。
给出了 --out 时，同时产出 MANIFEST.sha256（rulepack.verify_manifest 可核）。
"""
import argparse
import json
import os
import sys
import tomllib

import rulepack


def brand_of(family):
    """家族目录名就是品牌（recipes/<家族>/<型号>/，#1261）。未收录的家族照原样返回。"""
    return family.strip().lower()


def draft_for(toml_path, recipes_root, repo_root):
    """一份页面树脚本 → 一份 RulePack 草案。返回 (pack, 问题列表)。"""
    rel = os.path.relpath(toml_path, repo_root).replace(os.sep, "/")
    parts = os.path.relpath(toml_path, recipes_root).replace(os.sep, "/").split("/")
    family, model_dir = parts[0], parts[1]
    with open(toml_path, "rb") as f:
        tree = tomllib.load(f)
    problems = []
    models = [m for m in (tree.get("models") or [tree.get("model") or ""]) if m]
    if not models:
        models = [model_dir]
    build = tree.get("build") or ""
    if not build:
        problems.append("没记录 BUILD 录制版本")
    pack_id = f"{family}_{os.path.splitext(os.path.basename(toml_path))[0]}".lower()
    pack = {
        "pack_id": pack_id.replace(" ", "_")[:80],
        "schema_version": rulepack.SCHEMA_VERSION,
        "brand": brand_of(family),
        "models": models,
        "build_patterns": [build] if build else [],
        "segments": [{"name": seg.get("name", ""), "kind": "recorded", "safe_mode": "unverified",
                      "targets": [], "note": ""} for seg in tree.get("segment", [])],
        "evidence": {"recipe": rel, "steps": len(tree.get("segment", [])),
                     "note": "由页面树元数据迁移的草案：行为未经真机对拍，不代表适配成果"},
    }
    return pack, problems


def migrate(recipes_root, out_root=None):
    """迁移整个 recipes/ 目录（recipes/<家族>/<型号>/*.toml）。返回 (写出数, 体检问题列表)。

    out_root 为 None 只体检。模型目录没有页面树（只有例外 .py）的按问题报出，不产出草案。"""
    written, problems = 0, []
    tomls = sorted(str(p) for p in recipes_root.glob("*/*/*.toml"))
    seen_dirs = {str(p.parent) for p in recipes_root.glob("*/*")}
    if not tomls and not seen_dirs:
        problems.append(f"{recipes_root}：目录结构不是 recipes/<家族>/<型号>/，没有可迁移的脚本")
    for toml_path in tomls:
        pack, issues = draft_for(toml_path, recipes_root, os.path.dirname(recipes_root))
        label = os.path.relpath(toml_path, recipes_root)
        problems += [f"{label}: {msg}" for msg in issues]
        try:
            rulepack.validate(pack)
        except rulepack.RulePackError as e:
            problems.append(f"{label}: 草案不合法（{e}）")
            continue
        if out_root:
            os.makedirs(out_root, exist_ok=True)
            fn = os.path.join(out_root, f"{pack['pack_id']}.json")
            with open(fn, "w", encoding="utf-8") as f:
                json.dump(pack, f, ensure_ascii=False, indent=1)
            written += 1
    return written, problems


def write_manifest(out_root):
    """为草案目录生成 MANIFEST.sha256，rulepack.verify_manifest(out, dir) 可核。"""
    paths = [os.path.join(out_root, n) for n in sorted(os.listdir(out_root))
             if n.endswith(".json")]
    if not paths:
        return None
    return rulepack.write_manifest(paths, out_root,
                                   os.path.join(out_root, "MANIFEST.sha256"))


def main():
    ap = argparse.ArgumentParser(description="页面树机型脚本元数据 → RulePack 草案")
    repo = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    ap.add_argument("--recipes", default=os.path.join(repo, "recipes"))
    ap.add_argument("--out", default=None, help="草案输出目录；不给就只做体检")
    args = ap.parse_args()
    written, problems = migrate(args.recipes, args.out)
    if args.out and written:
        write_manifest(args.out)
        print(f"写出 {written} 份草案到 {args.out}（含 MANIFEST.sha256）")
    else:
        print(f"体检完成：{written} 份草案可用")
    if problems:
        print(f"\n待人工确认 {len(problems)} 项：")
        for p in problems:
            print(f"- {p}")
        return 1
    print("没有待人工确认的问题")
    return 0


if __name__ == "__main__":
    sys.exit(main())
