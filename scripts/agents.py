#!/usr/bin/env python3
"""Lets many agents work at the same time without conflicts on main.

One task = one worktree + one branch + reserved files. main only moves forward through `finish`, one task at a time, after
the task was joined with the newest main and tested. The idea and the rules come from `scripts/agents` of WineRust; this is a
small version for Windows and Gradle that needs only git and Python. See docs/WORKFLOW.md.
"""
import argparse
import contextlib
import datetime as dt
import json
import os
import re
import subprocess
import sys
import time
from pathlib import Path

SLUG = re.compile(r"^[a-z0-9][a-z0-9._-]{1,60}$")


class Stop(Exception):
    """The command cannot go on; nothing was published."""


def git(*args, cwd=None, check=True):
    env = {k: v for k, v in os.environ.items() if k not in ("GIT_DIR", "GIT_INDEX_FILE", "GIT_WORK_TREE")}
    env["GIT_TERMINAL_PROMPT"] = "0"
    p = subprocess.run(["git", "-c", "core.longpaths=true", "-c", "core.quotepath=false", *args], cwd=cwd, env=env,
                       capture_output=True, text=True, encoding="utf-8", errors="replace")
    if check and p.returncode:
        raise Stop(f"git {' '.join(args[:3])}: {(p.stderr or p.stdout).strip()}")
    return p


def out(*args, cwd=None):
    return git(*args, cwd=cwd).stdout.strip()


def lines(*args, cwd=None):
    return [x for x in out(*args, cwd=cwd).splitlines() if x]


def common():
    return Path(out("rev-parse", "--path-format=absolute", "--git-common-dir"))


def root():
    return common().parent


@contextlib.contextmanager
def locked(name, wait=60):
    """An exclusive lock between processes; the system frees it when the process dies."""
    folder = common() / "agents"
    folder.mkdir(exist_ok=True)
    with open(folder / name, "a+b") as f:
        end = time.monotonic() + wait
        while True:
            try:
                f.seek(0)
                if os.name == "nt":
                    import msvcrt
                    msvcrt.locking(f.fileno(), msvcrt.LK_NBLCK, 1)
                else:
                    import fcntl
                    fcntl.flock(f, fcntl.LOCK_EX | fcntl.LOCK_NB)
                break
            except OSError:
                if time.monotonic() > end:
                    raise Stop(f"another command holds {name}; try again later")
                time.sleep(0.2)
        try:
            yield
        finally:
            f.seek(0)
            if os.name == "nt":
                msvcrt.locking(f.fileno(), msvcrt.LK_UNLCK, 1)
            else:
                fcntl.flock(f, fcntl.LOCK_UN)


def load():
    path = common() / "agents" / "state.json"
    return json.loads(path.read_text("utf-8")) if path.exists() else {"tasks": {}, "claims": {}, "queue": []}


@contextlib.contextmanager
def state():
    with locked("state.lock"):
        data = load()
        yield data
        path = common() / "agents" / "state.json"
        temp = path.with_suffix(".tmp")
        temp.write_text(json.dumps(data, indent=1, ensure_ascii=False), "utf-8")
        os.replace(temp, path)


def clean(path):
    p = path.replace("\\", "/").strip("/")
    if not p or p.startswith("..") or ":" in p or "/../" in p:
        raise Stop(f"not a path inside the repository: {path}")
    return p


def overlaps(a, b):
    a, b = a.lower(), b.lower()  # Windows does not tell Main.java from main.java
    return a == b or a.startswith(b + "/") or b.startswith(a + "/")


def holder(data, path, but=None):
    return next(((t, p) for p, t in data["claims"].items() if t != but and overlaps(p, path)), None)


def reserve(data, slug, paths, queue=False):
    paths = [clean(p) for p in paths]
    taken = [(p, *h) for p in paths if (h := holder(data, p, slug))]
    if taken and not queue:
        raise Stop("nothing reserved: " + "; ".join(f"{p} is held by {t} ({q})" for p, t, q in taken))
    for p in paths:
        if any(p == x[0] for x in taken):
            if [slug, p] not in data["queue"]:
                data["queue"].append([slug, p])
        else:
            data["claims"][p] = slug
    return [x[0] for x in taken]


def free(data, slug, paths=None):
    paths = None if paths is None else [clean(p) for p in paths]
    for p in [p for p, t in data["claims"].items() if t == slug and (paths is None or p in paths)]:
        del data["claims"][p]
    data["queue"] = [q for q in data["queue"] if q[0] != slug or (paths is not None and q[1] not in paths)]
    left = []
    for t, p in data["queue"]:  # in the order they came
        if holder(data, p, t) or any(x[0] != t and overlaps(x[1], p) for x in left):
            left.append([t, p])
        else:
            data["claims"][p] = t
            print(f"{p} now belongs to {t}")
    data["queue"] = left


def task(data, slug):
    if slug is None:
        here = Path(out("rev-parse", "--show-toplevel")).resolve()
        slug = next((s for s, t in data["tasks"].items() if Path(t["folder"]).resolve() == here), None)
    if slug not in data["tasks"]:
        raise Stop("unknown task; name it, or run the command inside its worktree")
    return slug, data["tasks"][slug]


def changed(t):
    """Committed and uncommitted changes of a task against main."""
    base = out("merge-base", "main", t["branch"])
    files = set(lines("diff", "--name-only", "--no-renames", base, t["branch"]))
    if Path(t["folder"]).is_dir():
        files |= set(lines("diff", "--name-only", "--no-renames", "HEAD", cwd=t["folder"]))
        files |= set(lines("ls-files", "--others", "--exclude-standard", cwd=t["folder"]))
    return sorted(files)


def clash(a, b):
    """Files that would conflict if both were joined; changes nothing."""
    p = git("merge-tree", "--write-tree", "--name-only", "--no-messages", a, b, check=False)
    if p.returncode not in (0, 1):
        raise Stop(f"merge-tree {a} {b}: {p.stderr.strip()}")
    return sorted(set(p.stdout.splitlines()[1:])) if p.returncode else []


def has_remote():
    return "origin" in lines("remote")


def newest_main():
    """Brings main up to the remote. main is only ever moved forward."""
    if has_remote():
        git("fetch", "-q", "origin", "main")
        if git("merge-base", "--is-ancestor", "origin/main", "main", check=False).returncode:
            forward("origin/main")


def forward(target):
    r = root()
    if out("branch", "--show-current", cwd=r) == "main":
        git("merge", "--ff-only", "-q", target, cwd=r)
    else:
        if git("merge-base", "--is-ancestor", "main", target, check=False).returncode:
            raise Stop("main cannot move forward")
        git("update-ref", "refs/heads/main", target)


def cmd_start(a):
    if not SLUG.match(a.slug) or not SLUG.match(a.agent):
        raise Stop("names: small letters, digits, dot, dash")
    branch, folder = f"agent/{a.agent}/{a.slug}", root() / ".worktrees" / a.slug
    newest_main()
    with state() as data:
        if a.slug in data["tasks"] or folder.exists():
            raise Stop(f"{a.slug} exists already")
        waiting = reserve(data, a.slug, a.claim, a.queue)
        git("worktree", "add", "-q", "-b", branch, str(folder), "main")
        if a.base:
            p = git("merge", "-q", "--no-edit", a.base, cwd=folder, check=False)
            if p.returncode:
                git("merge", "--abort", cwd=folder, check=False)
                git("worktree", "remove", "--force", str(folder))
                git("branch", "-D", branch)
                raise Stop(f"{a.base} does not join with main: {(p.stdout + p.stderr).strip()}")
        data["tasks"][a.slug] = {"agent": a.agent, "about": a.message, "branch": branch, "folder": str(folder),
                                 "since": dt.datetime.now().isoformat(timespec="minutes")}
    print(folder)
    for p in waiting:
        print(f"waiting for {p}")


def cmd_adopt(a):
    branch = out("branch", "--show-current", cwd=a.folder)
    if branch in ("", "main") or not SLUG.match(a.slug):
        raise Stop("needs a worktree with a branch of its own")
    with state() as data:
        if a.slug in data["tasks"]:
            raise Stop(f"{a.slug} exists already")
        reserve(data, a.slug, a.claim)
        data["tasks"][a.slug] = {"agent": a.agent, "about": a.message, "branch": branch,
                                 "folder": str(Path(a.folder).resolve()),
                                 "since": dt.datetime.now().isoformat(timespec="minutes")}


def cmd_claim(a):
    with state() as data:
        slug, _ = task(data, a.task)
        for p in reserve(data, slug, a.paths, a.queue):
            print(f"waiting for {p}")


def cmd_release(a):
    with state() as data:
        free(data, task(data, a.task)[0], a.paths)


def cmd_who(a):
    h = holder(load(), clean(a.path))
    print(f"{h[0]} ({h[1]})" if h else "free")


def strangers(data, slug, t):
    """Files this task changed although another task has reserved them."""
    return [(p, h[0]) for p in changed(t) if (h := holder(data, p, slug))]


def cmd_check(a):
    data = load()
    slug, t = task(data, a.task)
    bad = strangers(data, slug, t)
    for p, other in bad:
        print(f"{p} is reserved by {other}")
    if bad:
        raise Stop("change only what is yours, or wait with claim --queue")
    print("only own or free files changed")


def cmd_conflicts(a):
    data = load()
    slug, t = task(data, a.task)
    found = [("main", clash("main", t["branch"]))]
    found += [(s, clash(o["branch"], t["branch"])) for s, o in data["tasks"].items() if s != slug]
    for name, files in found:
        print(f"{name}: " + (", ".join(files) if files else "no conflict"))
    return 1 if found[0][1] else 0


def cmd_status(a):
    data = load()
    for s, t in data["tasks"].items():
        ahead = out("rev-list", "--count", f"main..{t['branch']}")
        dirty = len(lines("status", "--porcelain", cwd=t["folder"])) if Path(t["folder"]).is_dir() else "folder is gone, "
        hits = clash("main", t["branch"])
        print(f"{s} [{t['agent']}] {t['about']}\n    {t['branch']}, {ahead} commits, {dirty} open changes, "
              + (f"conflicts with main: {', '.join(hits)}" if hits else "joins with main"))
        mine = [p for p, o in data["claims"].items() if o == s]
        if mine:
            print("    reserved: " + ", ".join(mine))
    for s, p in data["queue"]:
        print(f"{s} waits for {p}")
    if not data["tasks"]:
        print("no task")


def tests(files):
    """Gradle build of each Minecraft version that changed; texts alone need none."""
    code = [f for f in files if not f.endswith((".md", ".txt"))]
    todo = sorted({"/".join(f.split("/")[:2]) for f in code if f.startswith("versions/") and f.count("/") > 1})
    wrapper = ".\\gradlew.bat" if os.name == "nt" else "./gradlew"
    result = [(v, f"{wrapper} build --console=plain") for v in todo]
    if any(f.startswith("scripts/") for f in code):
        result.append((".", f'"{sys.executable}" scripts/test_agents.py'))
    return result


def cmd_finish(a):
    data = load()
    slug, t = task(data, a.task)
    wt = Path(t["folder"])
    if lines("status", "--porcelain", cwd=wt):
        raise Stop("commit or remove the open changes first")
    if out("branch", "--show-current", cwd=wt) != t["branch"]:
        raise Stop("the worktree is on another branch")
    if strangers(data, slug, t):
        raise Stop("files of other tasks were changed: see check")
    files = changed(t)
    if not files:
        raise Stop("nothing to publish; end the task with drop")
    needs_game = any("/src/main/" in f for f in files)
    if needs_game and not (a.proof or "").strip():
        raise Stop("code of the mod changed: say with --proof what was tried in the real game")
    with locked("merge.lock", wait=3600):
        for _ in range(4):
            newest_main()
            start = out("rev-parse", "main")
            p = git("merge", "--no-edit", "main", cwd=wt, check=False)
            if p.returncode:
                hits = lines("diff", "--name-only", "--diff-filter=U", cwd=wt)
                git("merge", "--abort", cwd=wt, check=False)
                raise Stop("conflict with main in " + ", ".join(hits) + "; join main in the worktree and solve it there")
            tested = out("rev-parse", "HEAD", cwd=wt)
            for folder, command in ([(".", a.test)] if a.test else tests(changed(t))):
                print(f"testing in {folder}: {command}", flush=True)
                p = subprocess.run(command, cwd=wt / folder, shell=True, capture_output=True, text=True,
                                   encoding="utf-8", errors="replace")
                if p.returncode:
                    raise Stop("tests failed, main is unchanged\n" + "\n".join((p.stdout + p.stderr).splitlines()[-40:]))
            if out("rev-parse", "HEAD", cwd=wt) != tested or lines("status", "--porcelain", cwd=wt):
                raise Stop("the worktree changed while it was tested; run finish again")
            newest_main()
            if out("rev-parse", "main") == start:
                break
            print("main moved meanwhile, once more")
        else:
            raise Stop("main keeps moving; try again later")
        if has_remote():  # the remote first: if it refuses, the local main stays as it was
            git("push", "-q", "origin", f"{tested}:refs/heads/main")
        forward(tested)
    with state() as data:
        free(data, slug)
        data["tasks"].pop(slug, None)
    with open(common() / "agents" / "log.tsv", "a", encoding="utf-8") as f:
        f.write("\t".join([dt.datetime.now().isoformat(timespec="seconds"), slug, tested, (a.proof or "").replace("\t", " ").replace("\n", " ")]) + "\n")
    remove(t, merged=True)
    print(f"{slug} is in main: {tested[:9]}")


def remove(t, merged):
    if Path(t["folder"]).is_dir():
        p = git("worktree", "remove", "--force", t["folder"], check=False)
        if p.returncode:
            print(f"folder stays, remove it later: {p.stderr.strip()}")
            return
    if merged:
        git("branch", "-D", t["branch"], check=False)
        if has_remote() and lines("ls-remote", "--heads", "origin", t["branch"]):
            git("push", "-q", "origin", "--delete", t["branch"], check=False)


def cmd_drop(a):
    """Ends a task without publishing. The branch always stays."""
    with state() as data:
        slug, t = task(data, a.task)
        if Path(t["folder"]).is_dir() and lines("status", "--porcelain", cwd=t["folder"]):
            raise Stop("the folder has open changes; commit them first")
        free(data, slug)
        del data["tasks"][slug]
    remove(t, merged=False)
    print(f"ended; the work stays in {t['branch']}")


def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    s = p.add_subparsers(dest="cmd", required=True)
    c = s.add_parser("start", help="new worktree from the newest main")
    c.add_argument("agent"); c.add_argument("slug"); c.add_argument("-m", "--message", required=True)
    c.add_argument("--claim", nargs="*", default=[]); c.add_argument("--base"); c.add_argument("--queue", action="store_true")
    c = s.add_parser("adopt", help="register a worktree that exists already")
    c.add_argument("agent"); c.add_argument("slug"); c.add_argument("folder"); c.add_argument("-m", "--message", required=True)
    c.add_argument("--claim", nargs="*", default=[])
    c = s.add_parser("claim"); c.add_argument("paths", nargs="+"); c.add_argument("--task"); c.add_argument("--queue", action="store_true")
    c = s.add_parser("release"); c.add_argument("paths", nargs="+"); c.add_argument("--task")
    c = s.add_parser("who"); c.add_argument("path")
    for name in ("check", "conflicts", "drop"):
        c = s.add_parser(name); c.add_argument("task", nargs="?")
    s.add_parser("status")
    c = s.add_parser("finish", help="join with main, test, publish, clean up")
    c.add_argument("task", nargs="?"); c.add_argument("--proof"); c.add_argument("--test")
    a = p.parse_args(argv)
    try:
        return globals()[f"cmd_{a.cmd}"](a) or 0
    except Stop as e:
        print(f"stopped: {e}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())