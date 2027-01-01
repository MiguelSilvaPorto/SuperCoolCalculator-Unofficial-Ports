#!/usr/bin/env python3
"""Compare a merge result with both of its parents.

The comparison is source-level and deterministic: it extracts the classes, test
methods, block/item/tile registrations, recipes, packets, command words, settings
and language keys from a commit and fails when something present in either parent
is missing in the merge result.  It also checks the final tree for duplicate
packet ids on one channel, duplicate language keys in one file and duplicate
literal registry names.

Usage:
    python scripts/compare_merge.py [RESULT_COMMIT]
    python scripts/compare_merge.py --left A --right B --result R
"""

import argparse
import re
import subprocess
import sys
from collections import defaultdict


def git_bytes(*args):
    return subprocess.check_output(["git", *args])


def git_text(*args):
    return git_bytes(*args).decode("utf-8", "replace")


def tree_paths(commit):
    raw = git_bytes("ls-tree", "-r", "--name-only", "-z", commit)
    return set(p.decode("utf-8") for p in raw.split(b"\0") if p)


def read_blobs(commit, paths):
    """Read many blobs from one commit through a single cat-file process."""
    paths = sorted(paths)
    if not paths:
        return {}
    request = "".join(f"{commit}:{path}\n" for path in paths).encode("utf-8")
    raw = subprocess.run(
        ["git", "cat-file", "--batch"],
        input=request,
        stdout=subprocess.PIPE,
        check=True,
    ).stdout
    output = {}
    offset = 0
    for path in paths:
        newline = raw.find(b"\n", offset)
        if newline < 0:
            break
        header = raw[offset:newline]
        offset = newline + 1
        parts = header.split()
        if len(parts) < 3 or parts[1] == b"missing":
            continue
        size = int(parts[2])
        data = raw[offset:offset + size]
        offset += size + 1
        output[path] = data.decode("utf-8", "replace")
    return output


JAVA_TOKEN_RE = re.compile(
    r'//[^\n]*|/\*.*?\*/|"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'',
    re.S,
)


def preprocess(text):
    """Return (comments removed, strings masked, string literal tokens)."""
    clean = []
    masked = []
    literals = []
    last = 0
    for match in JAVA_TOKEN_RE.finditer(text):
        if match.start() > last:
            chunk = text[last:match.start()]
            clean.append(chunk)
            masked.append(chunk)
        token = match.group(0)
        if token.startswith('"'):
            clean.append(token)
            masked.append(" " * len(token))
            literals.append(token)
        elif token.startswith("'"):
            clean.append(token)
            masked.append(" " * len(token))
        else:
            newlines = "\n" * token.count("\n")
            clean.append(newlines)
            masked.append(newlines)
        last = match.end()
    if last < len(text):
        chunk = text[last:]
        clean.append(chunk)
        masked.append(chunk)
    return "".join(clean), "".join(masked), literals


STRING_RE = re.compile(r'"(?:\\.|[^"\\])*"')


def string_literals(text):
    return STRING_RE.findall(text)


def normalize_text(text):
    """Compare text semantically: %% and a lone % both mean a literal percent sign."""
    out = []
    i = 0
    n = len(text)
    while i < n:
        c = text[i]
        if c == "%" and i + 1 < n and text[i + 1] == "%":
            out.append("%")
            i += 2
            continue
        if c == "%":
            match = re.match(r"%(?:\d+\$)?[sdif]", text[i:])
            if match:
                out.append(match.group(0))
                i += len(match.group(0))
                continue
            out.append("%")
            i += 1
            continue
        out.append(c)
        i += 1
    return "".join(out)


def normalize(text):
    """Remove whitespace outside string and character literals."""
    out = []
    i = 0
    n = len(text)
    while i < n:
        c = text[i]
        if c == '"' or c == "'":
            quote = c
            out.append(c)
            i += 1
            while i < n:
                ch = text[i]
                out.append(ch)
                if ch == "\\" and i + 1 < n:
                    i += 1
                    out.append(text[i])
                elif ch == quote:
                    i += 1
                    break
                i += 1
            continue
        if not c.isspace():
            out.append(c)
        i += 1
    return "".join(out)


def find_calls(text, callee_regex):
    """Yield (matched_callee_text, start, normalized_full_call) for balanced calls."""
    results = []
    for match in re.finditer(callee_regex, text):
        open_index = text.find("(", match.end() - 1)
        if open_index < 0:
            continue
        depth = 0
        i = open_index
        quote = None
        while i < len(text):
            ch = text[i]
            if quote:
                if ch == "\\":
                    i += 2
                    continue
                if ch == quote:
                    quote = None
            elif ch in ('"', "'"):
                quote = ch
            elif ch == "(":
                depth += 1
            elif ch == ")":
                depth -= 1
                if depth == 0:
                    break
            i += 1
        if depth != 0:
            continue
        results.append((match.group(0), match.start(), normalize(text[match.start():i + 1])))
    return results


def split_args(call):
    start = call.find("(")
    end = call.rfind(")")
    body = call[start + 1:end]
    args = []
    current = []
    depth = 0
    quote = None
    i = 0
    while i < len(body):
        ch = body[i]
        if quote:
            current.append(ch)
            if ch == "\\" and i + 1 < len(body):
                current.append(body[i + 1])
                i += 2
                continue
            if ch == quote:
                quote = None
        elif ch in ('"', "'"):
            quote = ch
            current.append(ch)
        elif ch in "([{":
            depth += 1
            current.append(ch)
        elif ch in ")]}":
            depth -= 1
            current.append(ch)
        elif ch == "," and depth == 0:
            args.append("".join(current).strip())
            current = []
        else:
            current.append(ch)
        i += 1
    if current or body.strip():
        args.append("".join(current).strip())
    return args


RECIPE_DEFINITION_FILES = {
    "AcceleratorRecipes.java",
    "CrafterRecipes.java",
    "DecoRecipes.java",
    "DistributorRecipes.java",
    "FacadeRecipes.java",
    "ForgeRecipes.java",
    "GravityRecipes.java",
    "GuideRecipes.java",
    "PartsRecipes.java",
    "SccRecipes.java",
    "SecurityRecipes.java",
    "ToolsRecipes.java",
    "WormholeRecipes.java",
}


def package_of(masked):
    match = re.search(r"\bpackage\s+([\w.]+)\s*;", masked)
    return match.group(1) if match else ""


def extract_inventory(commit):
    files = tree_paths(commit)
    java_paths = sorted(
        p for p in files
        if p.startswith("versions/1.7.10/src/") and p.endswith(".java")
        and ("/src/main/java/" in p or "/src/test/java/" in p)
    )
    lang_paths = sorted(
        p for p in files
        if p.startswith("versions/1.7.10/src/main/resources/") and p.endswith(".lang")
    )
    blobs = read_blobs(commit, java_paths + lang_paths)

    inv = {
        "files": files,
        "classes": set(),
        "test_methods": set(),
        "blocks": set(),
        "items": set(),
        "tiles": set(),
        "recipes": set(),
        "packets": set(),
        "commands": set(),
        "settings": set(),
        "texts": {},
        "source_strings": set(),
        "_lang_occurrences": [],
        "_block_names": {},
        "_item_names": {},
        "_tile_names": {},
    }
    packet_calls = []
    literal_registry = {"block": [], "item": [], "tile": []}

    registration_re = r"(?:GameRegistry\s*\.\s*registerBlock)\s*\("
    item_re = r"(?:GameRegistry\s*\.\s*registerItem)\s*\("
    tile_re = r"(?:GameRegistry\s*\.\s*registerTileEntity)\s*\("

    for path in java_paths:
        original, masked, literals = preprocess(blobs.get(path, ""))
        is_main = "/src/main/java/" in path

        package = package_of(masked)
        for match in re.finditer(r"\b(?:class|interface|enum)\s+([A-Za-z_$][\w$]*)", masked):
            name = match.group(1)
            inv["classes"].add(f"{package}.{name}" if package else name)

        if "/src/test/java/" in path:
            for match in re.finditer(r"@(?:Test|ParameterizedTest|RepeatedTest|TestFactory|TestTemplate)\b", masked):
                tail = masked[match.end():match.end() + 900]
                method = re.search(
                    r"([A-Za-z_$][\w$]*)\s*\([^;{}]*\)\s*(?:throws\s+[\w.,\s]+)?\{",
                    tail,
                )
                if method:
                    inv["test_methods"].add(f"{package}#{method.group(1)}")

        basename = path.rsplit("/", 1)[-1]
        for literal in literals:
            inv["source_strings"].add(literal)
            inner = literal[1:-1]
            word = re.match(r"^[A-Za-z][A-Za-z0-9_]*$", inner)
            if word and is_main and ("Command" in basename or basename == "SccHelp.java"):
                inv["commands"].add(f"{path}::{literal}")
            if word and is_main and (
                "Config" in basename
                or basename in ("WorkLoad.java", "ControllerCommandLogic.java", "SettingsModel.java")
            ):
                inv["settings"].add(f"{path}::{literal}")

        if is_main:
            for _, _, call in find_calls(original, registration_re):
                key = f"{path}::{call}"
                inv["blocks"].add(key)
                args = split_args(call)
                if args:
                    last = args[-1]
                    found = string_literals(last)
                    if found:
                        name = "".join(s[1:-1] for s in found)
                        literal_registry["block"].append((path, name))
                        inv["_block_names"][key] = name
            for _, _, call in find_calls(original, item_re):
                key = f"{path}::{call}"
                inv["items"].add(key)
                args = split_args(call)
                if args:
                    found = string_literals(args[-1])
                    if found:
                        name = "".join(s[1:-1] for s in found)
                        literal_registry["item"].append((path, name))
                        inv["_item_names"][key] = name
            for _, _, call in find_calls(original, tile_re):
                key = f"{path}::{call}"
                inv["tiles"].add(key)
                args = split_args(call)
                if len(args) >= 2:
                    found = string_literals(args[1])
                    if found:
                        name = "".join(s[1:-1] for s in found)
                        literal_registry["tile"].append((path, name))
                        inv["_tile_names"][key] = name

            recipe_call_res = (
                r"(?:GameRegistry\s*\.\s*add(?:Shapeless)?Recipe"
                r"|CraftingManager\s*\.\s*getInstance\s*\(\s*\)\s*\.\s*getRecipeList\s*\(\s*\)\s*\.\s*add"
                r"|ForgeCrafting\s*\.\s*(?:shaped|shapeless"
                r")|[A-Za-z_$][\w$]*\s*\.\s*(?:shaped|shapeless))\s*\("
            )
            for _, _, call in find_calls(original, recipe_call_res):
                inv["recipes"].add(f"{path}::{call}")
            if basename in RECIPE_DEFINITION_FILES:
                for literal in literals:
                    inv["recipes"].add(f"{path}::id::{literal}")

            packet_re = r"([A-Za-z_$][\w$.]*)\s*\.\s*registerMessage\s*\("
            for matched, _, call in find_calls(original, packet_re):
                receiver_match = re.match(r"([A-Za-z_$][\w$.]*)\s*\.", matched)
                receiver = receiver_match.group(1) if receiver_match else "?"
                args = split_args(call)
                if len(args) >= 4:
                    identity = f"{path}::{receiver}::{args[0]}::{args[1]}::{args[3]}"
                else:
                    identity = f"{path}::{call}"
                inv["packets"].add(identity)
                packet_calls.append((path, receiver, args, call))

    for path in lang_paths:
        text = blobs.get(path, "")
        for raw_line in text.splitlines():
            line = raw_line.strip()
            if not line or line.startswith("#"):
                continue
            if "=" not in line:
                continue
            key, value = line.split("=", 1)
            inv["texts"][f"{path}::{key}"] = value
            inv["_lang_occurrences"].append(f"{path}::{key}")

    return inv, packet_calls, literal_registry


def report(result_commit, left_commit, right_commit):
    cache = {}

    def inventory(commit):
        if commit not in cache:
            cache[commit] = extract_inventory(commit)
        return cache[commit]

    result, packet_calls, literal_registry = inventory(result_commit)
    left, _, _ = inventory(left_commit)
    right, _, _ = inventory(right_commit)
    result_literals = {
        "blocks": {name for _, name in literal_registry["block"]},
        "items": {name for _, name in literal_registry["item"]},
        "tiles": {name for _, name in literal_registry["tile"]},
    }

    categories = [
        "classes",
        "test_methods",
        "blocks",
        "items",
        "tiles",
        "recipes",
        "packets",
        "commands",
        "settings",
        "texts",
    ]

    problems = []
    print(f"result {result_commit[:12]}")
    print(f"left   {left_commit[:12]}")
    print(f"right  {right_commit[:12]}")
    print()
    print(f"{'category':<16} {'left':>7} {'right':>7} {'union':>7} {'result':>7} {'missing':>8}")
    print("-" * 66)
    for category in categories:
        left_set = set(left[category]) if category != "texts" else set(left[category].keys())
        right_set = set(right[category]) if category != "texts" else set(right[category].keys())
        result_set = set(result[category]) if category != "texts" else set(result[category].keys())
        required = left_set | right_set
        missing = sorted(required - result_set)
        if category in result_literals:
            name_key = {
                "blocks": "_block_names",
                "items": "_item_names",
                "tiles": "_tile_names",
            }[category]
            entry_names = {}
            entry_names.update(left[name_key])
            entry_names.update(right[name_key])
            missing = [
                entry for entry in missing
                if entry_names.get(entry) not in result_literals[category]
            ]
        print(
            f"{category:<16} {len(left_set):>7} {len(right_set):>7} {len(required):>7} "
            f"{len(result_set):>7} {len(missing):>8}"
        )
        if missing:
            problems.append((category, missing))
            for entry in missing[:15]:
                print(f"  MISSING {category}: {entry}")
            if len(missing) > 15:
                print(f"  ... and {len(missing) - 15} more")

    allowed_values = defaultdict(set)
    for parent in (left, right):
        for key, value in parent["texts"].items():
            lang_key = key.split("::", 1)[1] if "::" in key else key
            allowed_values[lang_key].add(normalize_text(value))
    value_problems = []
    for key in set(left["texts"].keys()) | set(right["texts"].keys()):
        lval = left["texts"].get(key)
        rval = right["texts"].get(key)
        present = [value for value in (lval, rval) if value is not None]
        rval_result = result["texts"].get(key)
        if rval_result is None:
            continue
        lang_key = key.split("::", 1)[1] if "::" in key else key
        if normalize_text(rval_result) not in allowed_values[lang_key]:
            value_problems.append((key, present[0], rval_result))
    if value_problems:
        print()
        print(f"Text value mismatches: {len(value_problems)}")
        for key, expected, actual in value_problems[:15]:
            print(f"  TEXT {key}: expected {expected!r}, got {actual!r}")
        problems.append(("text_values", value_problems))

    duplicates = defaultdict(list)
    for path, receiver, args, call in packet_calls:
        if len(args) >= 3:
            identifier = args[2].strip()
            if receiver == "SccPort.network" or (path.endswith("/SccPort.java") and receiver == "network"):
                channel = "SccPort.network"
            else:
                channel = f"{path}::{receiver}"
            duplicates[(channel, identifier)].append(call)
    packet_duplicates = {key: value for key, value in duplicates.items() if len(value) > 1}

    lang_counts = defaultdict(int)
    for key in result["_lang_occurrences"]:
        lang_counts[key] += 1
    lang_duplicates = {key: count for key, count in lang_counts.items() if count > 1}

    registry_duplicates = {}
    for kind, entries in literal_registry.items():
        seen = defaultdict(list)
        for path, name in entries:
            if name:
                seen[name].append(path)
        registry_duplicates[kind] = {name: paths for name, paths in seen.items() if len(paths) > 1}

    duplicate_count = (
        len(packet_duplicates)
        + len(lang_duplicates)
        + sum(len(v) for v in registry_duplicates.values())
    )
    print()
    print(f"duplicate packet ids: {len(packet_duplicates)}")
    for (channel, identifier), calls in list(packet_duplicates.items())[:10]:
        print(f"  DUPLICATE PACKET {channel} id={identifier} ({len(calls)} calls)")
    print(f"duplicate language keys: {len(lang_duplicates)}")
    for key, count in list(lang_duplicates.items())[:10]:
        print(f"  DUPLICATE LANG {key} ({count} definitions)")
    for kind in ("block", "item", "tile"):
        duplicates_for_kind = registry_duplicates[kind]
        print(f"duplicate literal {kind} names: {len(duplicates_for_kind)}")
        for name, paths in list(duplicates_for_kind.items())[:10]:
            print(f"  DUPLICATE {kind.upper()} {name}: {', '.join(paths[:4])}")

    if problems or duplicate_count:
        print()
        print(f"FAILED: {sum(len(v) for _, v in problems)} missing/mismatched entries, {duplicate_count} duplicates")
        return 1
    print()
    print("OK: every extracted entry of both parents is present and no duplicate was found")
    return 0


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("result", nargs="?", default="HEAD")
    parser.add_argument("--left")
    parser.add_argument("--right")
    parser.add_argument("--result", dest="result_opt", default=None)
    args = parser.parse_args()

    result_commit = args.result_opt or args.result
    if args.left and args.right:
        left_commit = args.left
        right_commit = args.right
    else:
        line = git_text("rev-list", "--parents", "-n", "1", result_commit).strip()
        parts = line.split()
        if len(parts) != 3:
            print(f"{result_commit} is not a merge commit with two parents", file=sys.stderr)
            return 2
        result_commit, left_commit, right_commit = parts
    return report(result_commit, left_commit, right_commit)


if __name__ == "__main__":
    sys.exit(main())
