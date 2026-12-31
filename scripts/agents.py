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
import posixpath
import re
import subprocess
import sys
import tempfile
import time
import urllib.parse
import xml.etree.ElementTree as ET
from pathlib import Path

SLUG = re.compile(r"^[a-z0-9][a-z0-9._-]{1,60}$")
HUNK = re.compile(r"^@@ -\d+(?:,\d+)? \+(\d+)(?:,\d+)? @@")
SECRETS = [
    re.compile(r"\bsk-[A-Za-z0-9_-]+"),
    re.compile(r"\bgh[pousr]_[A-Za-z0-9_]+"),
    re.compile(r"\bgithub_pat_[A-Za-z0-9_]+"),
    re.compile(r"BEGIN [A-Z0-9 ]*PRIVATE KEY", re.IGNORECASE),
    re.compile(r"(?i)api[_-]?key\s*=\s*[\"'][^\"']+[\"']"),
]
# A folder of somebody's computer names a person; the project is public. Write paths from the root of the project.
PERSONAL = re.compile(r"(?i)(?:\b[a-z]:|(?<![\w.])/[a-z])[/\\]+users[/\\]+(?!user\b|public\b|[<%$*{\[(])[^/\\\s\"'`]")
MAIN = "refs/heads/main"
REMOTE_MAIN = "refs/remotes/origin/main"
SAVE_SECONDS = 10
# Ignored folders that a build or a game makes again; every other ignored file is somebody's work.
MADE_AGAIN = {"build", ".gradle", "run", "bin", "out", "logs", "__pycache__", ".idea", ".vscode", ".settings"}
# Changes that no build can test. Everything else outside versions/ and scripts/ counts for every version.
UNTESTED = {".gitignore", ".gitattributes", ".editorconfig", "LICENSE"}


class Stop(Exception):
    """The command cannot go on; nothing was published unless the message says so."""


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


def ref(t):
    """The full name of a task's branch. A tag may have the same short name."""
    return "refs/heads/" + t["branch"]


def contains(newer, older):
    return git("merge-base", "--is-ancestor", older, newer, check=False).returncode == 0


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


def patiently(action, what):
    """Windows refuses to replace or read a file that another program holds for a moment."""
    end = time.monotonic() + SAVE_SECONDS
    while True:
        try:
            return action()
        except FileNotFoundError:
            raise
        except OSError as e:
            if time.monotonic() > end:
                raise Stop(f"{what}: {e}")
            time.sleep(0.1)


def load():
    path = common() / "agents" / "state.json"
    try:
        text = patiently(lambda: path.read_text("utf-8"), "cannot read the state file")
    except FileNotFoundError:
        return {"tasks": {}, "claims": {}, "queue": []}
    try:
        data = json.loads(text)
        data["tasks"], data["claims"], data["queue"]
        return data
    except (ValueError, KeyError, TypeError):
        raise Stop(f"{path} is damaged; repair it by hand, nothing was changed")


@contextlib.contextmanager
def state():
    """Reads, changes and saves the data. Nothing is saved when the block ends with an error."""
    with locked("state.lock"):
        data = load()
        yield data
        path = common() / "agents" / "state.json"
        temp = path.with_suffix(".tmp")
        temp.write_text(json.dumps(data, indent=1, ensure_ascii=False), "utf-8")
        patiently(lambda: os.replace(temp, path), "cannot save the state file")


def long_name(path):
    """LONGFI~1.TXT is another name of the same file."""
    if os.name == "nt" and re.search(r"~\d", path):
        for base in (Path(out("rev-parse", "--show-toplevel")), root()):
            if (base / path).exists():
                with contextlib.suppress(ValueError):
                    return (base / path).resolve().relative_to(base.resolve()).as_posix()
    return path


def clean(path):
    """One spelling per file, so that a reservation cannot be missed."""
    p = path.replace("\\", "/")
    if ":" in p or ".." in p.split("/"):
        raise Stop(f"not a path inside the repository: {path}")
    p = posixpath.normpath(p.strip("/")) if p.strip("/") else "."
    p = "/".join(x if x == "." else x.rstrip(". ") for x in p.split("/"))
    if p in ("", ".") or "" in p.split("/"):
        raise Stop(f"not a path inside the repository: {path}")
    return long_name(p)


def same(a, b):
    return a.lower() == b.lower()  # Windows does not tell Main.java from main.java


def overlaps(a, b):
    a, b = a.lower(), b.lower()
    return a == b or a.startswith(b + "/") or b.startswith(a + "/")


def holder(data, path, but=None):
    return next(((t, p) for p, t in data["claims"].items() if t != but and overlaps(p, path)), None)


def ahead(data, slug, path):
    """The first task that waits for this path since before `slug` does."""
    for t, p in data["queue"]:
        if t == slug and same(p, path):
            return None
        if t != slug and overlaps(p, path):
            return t, p
    return None


def blocker(data, slug, path):
    return holder(data, path, slug) or ahead(data, slug, path)


def circle(data, slug):
    """True when the tasks that `slug` waits for wait, in the end, for `slug`."""
    seen, todo = set(), [slug]
    while todo:
        now = todo.pop()
        for t, p in data["queue"]:
            if t != now:
                continue
            others = {o for q, o in data["claims"].items() if o != now and overlaps(q, p)}
            if first := ahead(data, now, p):
                others.add(first[0])
            if slug in others:
                return True
            todo += others - seen
            seen |= others
    return False


def reserve(data, slug, paths, queue=False):
    paths = list(dict.fromkeys(clean(p) for p in paths))
    taken = [(p, *b) for p in paths if (b := blocker(data, slug, p))]
    if taken and not queue:
        raise Stop("nothing reserved: " + "; ".join(f"{p} is held or awaited by {t} ({q})" for p, t, q in taken))
    for p in paths:
        if any(p == x[0] for x in taken):
            if not any(t == slug and same(q, p) for t, q in data["queue"]):
                data["queue"].append([slug, p])
        elif not any(t == slug and same(q, p) for q, t in data["claims"].items()):
            data["claims"][p] = slug
    if taken and circle(data, slug):
        raise Stop("nothing reserved: the tasks would wait for each other for ever; release a file first")
    return [x[0] for x in taken]


def free(data, slug, paths=None):
    if paths is not None:
        paths = [clean(p) for p in paths]
        mine = [p for p, t in data["claims"].items() if t == slug] + [p for t, p in data["queue"] if t == slug]
        for p in paths:
            if not any(same(p, q) for q in mine):
                whole = next((q for q in mine if overlaps(p, q)), None)
                raise Stop(f"{p} is not reserved by itself" + (f"; {whole} is, release that" if whole else ""))

    def chosen(p):
        return paths is None or any(same(p, q) for q in paths)

    for p in [p for p, t in data["claims"].items() if t == slug and chosen(p)]:
        del data["claims"][p]
    data["queue"] = [q for q in data["queue"] if q[0] != slug or not chosen(q[1])]
    left = []
    for t, p in data["queue"]:  # in the order they came
        if holder(data, p, t) or any(x[0] != t and overlaps(x[1], p) for x in left):
            left.append([t, p])
        else:
            data["claims"][p] = t
            print(f"{p} now belongs to {t}")
    data["queue"] = left


def here(data):
    """The task in whose worktree the command was started."""
    top = Path(out("rev-parse", "--show-toplevel")).resolve()
    return next((s for s, t in data["tasks"].items() if Path(t["folder"]).resolve() == top), None)


def task(data, slug, change=False):
    mine = here(data) if slug is None or change else None
    if slug is None:
        slug = mine
    if slug not in data["tasks"]:
        raise Stop("unknown task; name it, or run the command inside its worktree")
    if change and mine not in (None, slug):
        raise Stop(f"this is the worktree of {mine}; it may not change {slug}")
    return slug, data["tasks"][slug]


def changed(t):
    """Committed and uncommitted changes of a task against main."""
    base = out("merge-base", MAIN, ref(t))
    files = set(lines("diff", "--name-only", "--no-renames", base, ref(t)))
    if Path(t["folder"]).is_dir():
        files |= set(lines("diff", "--name-only", "--no-renames", "HEAD", cwd=t["folder"]))
        files |= set(lines("ls-files", "--others", "--exclude-standard", cwd=t["folder"]))
    return sorted(files)


def linked(t):
    """Changed files that are reached through a link: they are really files of somebody else."""
    found, folder = [], Path(t["folder"])
    for f in changed(t) if folder.is_dir() else []:
        now = folder
        for part in f.split("/"):
            now = now / part
            if now.is_symlink() or (hasattr(os.path, "isjunction") and os.path.isjunction(now)):
                found.append(f)
                break
        else:
            if now.is_file() and now.stat().st_nlink > 1:
                found.append(f)
    return found


def strangers(data, slug, t):
    """Files this task changed although another task has reserved them, or that are links."""
    bad = [(p, f"reserved by {h[0]}") for p in changed(t) if (h := holder(data, p, slug))]
    return bad + [(p, "a link to a file elsewhere") for p in linked(t)]


def refuse_strangers(data, slug, t):
    if bad := strangers(data, slug, t):
        raise Stop("files of other tasks were changed: " + "; ".join(f"{p} is {why}" for p, why in bad))


def clash(a, b):
    """Files that would conflict if both were joined; changes nothing."""
    p = git("merge-tree", "--write-tree", "--name-only", "--no-messages", a, b, check=False)
    if p.returncode not in (0, 1):
        raise Stop(f"merge-tree {a} {b}: {p.stderr.strip()}")
    return sorted(set(p.stdout.splitlines()[1:])) if p.returncode else []


def has_remote():
    return "origin" in lines("remote")

def check_branch_name(name):
    if name.lower() == "main":
        raise Stop("main cannot be a task branch")
    p = git("check-ref-format", "--branch", name, check=False)
    if p.returncode or p.stdout.strip() != name:
        raise Stop(f"not a valid branch name: {name}")


def branch_free(name):
    branches = lines("for-each-ref", "--format=%(refname:short)", "refs/heads")
    if has_remote():
        p = git("ls-remote", "--heads", "origin", check=False)
        if p.returncode:
            raise Stop("cannot read origin: " + (p.stderr or p.stdout).strip())
        branches += [x.split("\t", 1)[1].removeprefix("refs/heads/")
                     for x in p.stdout.splitlines() if "\trefs/heads/" in x]
    low = name.lower()
    for b in branches:
        other = b.lower()
        if low == other or low.startswith(other + "/") or other.startswith(low + "/"):
            raise Stop(f"branch {name} exists or collides with {b}")


def checkout_of_main():
    """The worktree that has main checked out, if there is one."""
    folder = None
    for line in lines("worktree", "list", "--porcelain"):
        if line.startswith("worktree "):
            folder = line[9:]
        elif line == f"branch {MAIN}":
            return Path(folder)
    return None


def forward(target):
    """main is only ever moved forward, together with the files of the worktree that shows it."""
    if not contains(target, MAIN):
        raise Stop("main cannot move forward")
    folder = checkout_of_main()
    if folder and folder.is_dir():
        git("merge", "--ff-only", "-q", target, cwd=folder)
    else:
        git("update-ref", MAIN, target)


def ready_for(target):
    """Stops before anything is published when the open changes of the main checkout stand in the way."""
    folder = checkout_of_main()
    if not folder or not folder.is_dir():
        return
    new = {f.lower() for f in lines("diff", "--name-only", "--no-renames", MAIN, target)}
    dirty = lines("diff", "--name-only", "--no-renames", "HEAD", cwd=folder)
    dirty += lines("ls-files", "--others", "--exclude-standard", cwd=folder)
    if hits := [f for f in dirty if f.lower() in new]:
        raise Stop(f"open changes in {folder} stand in the way: {', '.join(hits)}")


def newest_main():
    """Brings main up to the remote. Commits that exist only here were never checked, so they stop everything."""
    if not has_remote():
        return
    with locked("main.lock", wait=300):
        git("fetch", "-q", "origin", "main")
        if not contains(REMOTE_MAIN, MAIN):
            extra = lines("log", "--oneline", f"{REMOTE_MAIN}..{MAIN}")
            raise Stop("main has commits here that never went through finish; move them to a branch first:\n"
                       + "\n".join(extra[:10]))
        if not contains(MAIN, REMOTE_MAIN):
            forward(REMOTE_MAIN)


def cmd_start(a):
    if not SLUG.match(a.slug) or not SLUG.match(a.agent):
        raise Stop("names: small letters, digits, dot, dash")
    branch, folder = a.branch or f"agent/{a.agent}/{a.slug}", root() / ".worktrees" / a.slug
    if a.branch:
        check_branch_name(a.branch)
        branch_free(a.branch)
    newest_main()
    t = {"agent": a.agent, "about": a.message, "branch": branch, "folder": str(folder),
         "since": dt.datetime.now().isoformat(timespec="minutes"), "base": out("rev-parse", MAIN)}
    with state() as data:  # only the reservation; git runs outside, other commands need not wait for it
        if a.slug in data["tasks"] or folder.exists():
            raise Stop(f"{a.slug} exists already")
        if git("show-ref", "--verify", "--quiet", ref(t), check=False).returncode == 0:
            raise Stop(f"branch {branch} exists already")
        waiting = reserve(data, a.slug, a.claim, a.queue)
        data["tasks"][a.slug] = t
    try:
        git("worktree", "add", "-q", "-b", branch, str(folder), t["base"])
        if a.base:
            p = git("merge", "-q", "--no-edit", a.base, cwd=folder, check=False)
            if p.returncode:
                raise Stop(f"{a.base} does not join with main: {(p.stdout + p.stderr).strip()}")
    except BaseException:
        git("worktree", "remove", "--force", "--force", str(folder), check=False)
        git("worktree", "prune", check=False)
        git("branch", "-D", branch, check=False)
        with state() as data:
            free(data, a.slug)
            data["tasks"].pop(a.slug, None)
        raise
    print(folder)
    for p in waiting:
        print(f"waiting for {p}")


def cmd_adopt(a):
    if not SLUG.match(a.slug) or not SLUG.match(a.agent):
        raise Stop("names: small letters, digits, dot, dash")
    if not Path(a.folder).is_dir():
        raise Stop(f"no such folder: {a.folder}")
    folder = Path(out("rev-parse", "--show-toplevel", cwd=a.folder)).resolve()
    shared = Path(out("rev-parse", "--path-format=absolute", "--git-common-dir", cwd=folder)).resolve()
    own = Path(out("rev-parse", "--path-format=absolute", "--git-dir", cwd=folder)).resolve()
    branch = out("branch", "--show-current", cwd=folder)
    if shared != common().resolve() or own == shared or branch in ("", "main"):
        raise Stop("needs a worktree of this repository, not the main folder, with a branch of its own")
    with state() as data:
        if a.slug in data["tasks"]:
            raise Stop(f"{a.slug} exists already")
        for s, t in data["tasks"].items():
            if Path(t["folder"]).resolve() == folder or t["branch"] == branch:
                raise Stop(f"this worktree or its branch belongs to {s}")
        reserve(data, a.slug, a.claim)
        data["tasks"][a.slug] = {"agent": a.agent, "about": a.message, "branch": branch, "folder": str(folder),
                                 "since": dt.datetime.now().isoformat(timespec="minutes"),
                                 "base": out("merge-base", MAIN, "refs/heads/" + branch)}


def cmd_claim(a):
    with state() as data:
        slug, _ = task(data, a.task, change=True)
        for p in reserve(data, slug, a.paths, a.queue):
            print(f"waiting for {p}")


def cmd_release(a):
    with state() as data:
        free(data, task(data, a.task, change=True)[0], a.paths)


def cmd_who(a):
    h = holder(load(), clean(a.path))
    print(f"{h[0]} ({h[1]})" if h else "free")


def cmd_check(a):
    data = load()
    slug, t = task(data, a.task)
    bad = strangers(data, slug, t)
    for p, why in bad:
        print(f"{p} is {why}")
    if bad:
        raise Stop("change only what is yours, or wait with claim --queue")
    print("only own or free files changed")


def cmd_conflicts(a):
    data = load()
    slug, t = task(data, a.task)
    found = [("main", clash(MAIN, ref(t)))]
    found += [(s, clash(ref(o), ref(t))) for s, o in data["tasks"].items() if s != slug]
    for name, files in found:
        print(f"{name}: " + (", ".join(files) if files else "no conflict"))
    return 1 if any(files for _, files in found) else 0


def remote_state(t):
    p = git("rev-parse", "--verify", "--quiet", f"refs/remotes/origin/{t['branch']}", check=False)
    if p.returncode:
        return "missing (not on GitHub)"
    remote, local = p.stdout.strip(), out("rev-parse", ref(t))
    if remote == local:
        return "on GitHub, equal"
    return "on GitHub, older" if contains(local, remote) else "on GitHub, different"


def cmd_status(a):
    data = load()
    for s, t in data["tasks"].items():
        print(f"{s} [{t['agent']}] {t['about']}")
        if git("show-ref", "--verify", "--quiet", ref(t), check=False).returncode:
            print(f"    {t['branch']} does not exist" + ("; run finish again" if t.get("published") else ""))
        else:
            ahead_of_main = out("rev-list", "--count", f"{MAIN}..{ref(t)}")
            dirty = len(lines("status", "--porcelain", cwd=t["folder"])) if Path(t["folder"]).is_dir() else "folder is gone, "
            hits = clash(MAIN, ref(t))
            print(f"    {t['branch']}, {ahead_of_main} commits, {dirty} open changes, "
                  + (f"conflicts with main: {', '.join(hits)}" if hits else "joins with main"))
            print(f"    GitHub: {remote_state(t)}")
        if mine := [p for p, o in data["claims"].items() if o == s]:
            print("    reserved: " + ", ".join(mine))
    for s, p in data["queue"]:
        print(f"{s} waits for {p}")
    if not data["tasks"]:
        print("no task")

def web_branch(branch):
    p = git("config", "--get", "remote.origin.url", check=False)
    url = p.stdout.strip()
    if not url:
        return None
    if url.startswith("git@"):
        host, _, path = url[4:].partition(":")
        if not host or not path:
            return None
        base = f"https://{host}/{path.lstrip('/')}"
    elif "://" in url:
        u = urllib.parse.urlsplit(url)
        if u.scheme not in ("http", "https", "ssh", "git") or not u.netloc or not u.path:
            return None
        base = f"https://{u.netloc.rsplit('@', 1)[-1]}/{u.path.lstrip('/')}"
    else:
        return None
    base = base.rstrip("/")
    if base.endswith(".git"):
        base = base[:-4]
    return f"{base}/tree/{urllib.parse.quote(branch, safe='/')}"


def remote_head(branch):
    p = git("ls-remote", "--exit-code", "--heads", "origin", f"refs/heads/{branch}", check=False)
    if p.returncode == 2:
        return None
    if p.returncode:
        raise Stop("cannot read origin: " + (p.stderr or p.stdout).strip())
    for line in p.stdout.splitlines():
        sha, _, ref = line.partition("\t")
        if ref == f"refs/heads/{branch}":
            return sha
    return None


def secret_name(path):
    name = Path(path).name.lower()
    return (name == ".env" or name.startswith(".env.") or name.endswith(".env")
            or name.endswith((".pem", ".key", ".p12", ".pfx"))
            or name in ("id_rsa", "id_dsa", "id_ecdsa", "id_ed25519")
            or name.startswith(("id_rsa.", "id_dsa.", "id_ecdsa.", "id_ed25519.")))


def scan_secrets(branch, remote):
    found = []

    def add(item):
        if item not in found:
            found.append(item)

    commits = (lines("rev-list", "--reverse", branch, f"^{remote}") if remote
               else lines("rev-list", "--reverse", branch, "--not", "--remotes"))
    for commit in commits:
        names = lines("diff-tree", "--no-commit-id", "--name-only", "-r", "--root", "--diff-filter=ACMR", "-m", commit)
        for path in dict.fromkeys(names):
            if secret_name(path):
                add(f"{path}: possible secret file name")
        diff = git("show", "--format=", "--unified=0", "--no-color", "--no-ext-diff", "--no-renames", "-m", commit)
        path, number, inside = None, 0, False
        for raw in diff.stdout.splitlines():
            if raw.startswith("diff --git "):
                path, inside = None, False
                continue
            if not inside:
                if raw.startswith("+++ "):
                    name = raw[4:].strip()
                    path = name[2:] if name.startswith("b/") else name
                    if path == "/dev/null":
                        path = None
                elif raw.startswith("@@ ") and (m := HUNK.match(raw)):
                    number, inside = int(m.group(1)), True
                continue
            if raw.startswith("@@ ") and (m := HUNK.match(raw)):
                number = int(m.group(1))
            elif raw.startswith("+"):
                if path and any(rx.search(raw[1:]) for rx in SECRETS):
                    add(f"{path}:{number}: possible secret")
                number += 1
            elif raw.startswith(" "):
                number += 1
    if found:
        raise Stop("possible secrets in commits not on the remote yet:\n" + "\n".join(found))


def scan_personal_paths(sha):
    """Looks at the result only: a path that a later commit took out again does not stop the task."""
    found = []
    diff = git("diff", "--unified=0", "--no-color", "--no-ext-diff", "--no-renames", f"{MAIN}...{sha}")
    path, number, inside = None, 0, False
    for raw in diff.stdout.splitlines():
        if raw.startswith("diff --git "):
            path, inside = None, False
        elif not inside and raw.startswith("+++ "):
            path = raw[4:].strip().removeprefix("b/")
        elif raw.startswith("@@ ") and (m := HUNK.match(raw)):
            number, inside = int(m.group(1)), True
        elif inside and raw.startswith("+"):
            if PERSONAL.search(raw[1:]):
                found.append(f"{path}:{number}: folder of a person")
            number += 1
    if found:
        raise Stop("the project is public; write paths from the root of the project instead:\n" + "\n".join(found))


def cmd_send(a):
    """Pushes the branch of a task and nothing else. main and the task stay as they are."""
    data = load()
    slug, t = task(data, a.task, change=True)
    branch = t["branch"]
    if branch.lower() == "main":
        raise Stop("the branch of this task is main; send refuses to touch main")
    if not has_remote():
        raise Stop("no origin remote to send to")
    wt = Path(t["folder"])
    if wt.is_dir() and lines("status", "--porcelain", cwd=wt):
        raise Stop("commit or remove the open changes first")
    if out("rev-list", "--count", f"{MAIN}..{ref(t)}") == "0":
        raise Stop("nothing committed on this branch")
    refuse_strangers(data, slug, t)
    sha, remote = out("rev-parse", ref(t)), remote_head(branch)
    if remote:
        if git("cat-file", "-e", f"{remote}^{{commit}}", check=False).returncode:
            git("fetch", "-q", "--no-write-fetch-head", "origin", f"refs/heads/{branch}")
        if not contains(sha, remote):
            raise Stop(f"origin/{branch} has commits that are not here; nothing was pushed")
    scan_secrets(sha, remote)
    scan_personal_paths(sha)
    p = git("push", "origin", f"{sha}:refs/heads/{branch}", check=False)
    if p.returncode:
        raise Stop("push lost a race or was refused; nothing was forced\n" + (p.stderr or p.stdout).strip())
    git("update-ref", f"refs/remotes/origin/{branch}", sha, check=False)
    url = web_branch(branch)
    print(f"{branch} is sent ({sha[:9]})" + (f": {url}" if url else "; no web address for this remote"))


def tests(files, wt):
    """What has to be built: each Minecraft version that changed, all of them for shared files. Documents need nothing."""
    todo, everything = set(), False
    for f in files:
        parts = f.split("/")
        if f.endswith((".md", ".txt")) and "src" not in parts:
            continue
        if parts[0] == "versions" and len(parts) > 2:
            todo.add("/".join(parts[:2]))
        elif parts[0] == "scripts":
            todo.add(".")
        elif parts[0] not in ("docs", "licenses") and f not in UNTESTED:
            everything = f
    wrapper = "gradlew.bat" if os.name == "nt" else "gradlew"
    if everything:
        versions = {f"versions/{d.name}" for d in (wt / "versions").glob("*") if (d / wrapper).is_file()}
        if not versions:
            raise Stop(f"no test is known for {everything}; name one with --test")
        todo |= versions
    build = (".\\" if os.name == "nt" else "./") + wrapper + " build --no-daemon --console=plain"
    return [(v, f'"{sys.executable}" scripts/test_agents.py' if v == "." else build) for v in sorted(todo)]


def end_tree(p):
    """Ends a program together with everything that it started."""
    if os.name == "nt":
        subprocess.run(["taskkill", "/T", "/F", "/PID", str(p.pid)], capture_output=True)
    else:
        import signal
        with contextlib.suppress(ProcessLookupError):
            os.killpg(p.pid, signal.SIGKILL)
    p.wait()


def run_test(folder, command, minutes):
    """Runs one test. A file takes the output, so a program that the test leaves behind cannot hold us."""
    print(f"testing in {folder}: {command}", flush=True)
    began = time.time()
    with tempfile.TemporaryFile() as log:
        p = subprocess.Popen(command, cwd=folder, shell=True, stdin=subprocess.DEVNULL, stdout=log,
                             stderr=subprocess.STDOUT, start_new_session=os.name != "nt")
        late = False
        try:
            p.wait(timeout=minutes * 60)
        except subprocess.TimeoutExpired:
            late = True
            end_tree(p)
        except BaseException:
            end_tree(p)
            raise
        log.seek(0, os.SEEK_END)
        log.seek(max(0, log.tell() - 20000))
        text = log.read().decode("utf-8", "replace").splitlines()
    if late:
        raise Stop(f"tests took longer than {minutes} minutes, main is unchanged\n" + "\n".join(text[-20:]))
    if p.returncode:
        raise Stop("tests failed, main is unchanged\n" + "\n".join(text[-40:]))
    print("\n".join("    " + x for x in text[-12:]))
    if (Path(folder) / "build").is_dir():
        count = {"tests": 0, "failures": 0, "errors": 0, "skipped": 0}
        for f in (Path(folder) / "build" / "test-results").glob("*/*.xml"):
            if f.stat().st_mtime >= began - 2:
                for k in count:
                    count[k] += int(ET.parse(f).getroot().get(k, 0))
        print("    counted: " + ", ".join(f"{v} {k}" for k, v in count.items())
              + ("" if count["tests"] else " - WARNING: no test ran now, that is not a proof"))


def precious(t):
    """Ignored files in the worktree that no build makes again."""
    folder = Path(t["folder"])
    if not folder.is_dir():
        return []
    found = lines("ls-files", "--others", "--ignored", "--exclude-standard", "--directory", cwd=folder)
    return [f for f in found if not MADE_AGAIN & set(f.strip("/").split("/")) and not f.endswith((".log", ".pyc"))]


def keep_precious(t, discard):
    if not discard and (found := precious(t)):
        raise Stop("ignored files in the worktree would be lost: " + ", ".join(found[:10])
                   + "; copy them away, or say --discard-ignored")


def remove(t, merged):
    """Removes the folder and, for finished work, the branch. Stops before it damages a folder that is in use."""
    folder = Path(t["folder"])
    if folder.is_dir():
        probe = folder.with_name(folder.name + ".leaving")
        try:
            os.rename(folder, probe)
            os.rename(probe, folder)
        except OSError as e:
            if probe.is_dir() and not folder.exists():
                os.rename(probe, folder)
            raise Stop(f"{folder} is in use by a program: {e}; close it and run the command again")
        git("worktree", "unlock", str(folder), check=False)
        git("worktree", "remove", "--force", str(folder))
    git("worktree", "prune", check=False)
    if merged:
        git("branch", "-D", t["branch"], check=False)
        if has_remote() and (sha := remote_head(t["branch"])):
            if contains(MAIN, sha):
                git("push", "-q", "origin", "--delete", ref(t), check=False)
            else:
                print(f"origin/{t['branch']} has commits that are not in main; it stays")


def cmd_finish(a):
    data = load()
    slug, t = task(data, a.task, change=True)
    wt = Path(t["folder"])
    if t.get("published"):  # the last try could not remove the folder
        if contains(MAIN, ref(t)) and not (wt.is_dir() and lines("status", "--porcelain", cwd=wt)):
            return leave(slug, t, a)
        with state() as now:  # work went on in the folder since then: publish that as well
            now["tasks"][slug].pop("published", None)
        t.pop("published")
    if not wt.is_dir():
        raise Stop(f"the folder of {slug} is gone; the commits are in {t['branch']}, end the task with drop")
    if lines("status", "--porcelain", cwd=wt):
        raise Stop("commit or remove the open changes first")
    if out("branch", "--show-current", cwd=wt) != t["branch"]:
        raise Stop("the worktree is on another branch")
    refuse_strangers(data, slug, t)
    keep_precious(t, a.discard_ignored)
    with locked("merge.lock", wait=3600):
        newest_main()
        files, tip = changed(t), out("rev-parse", ref(t))
        if not files and tip != t.get("base", tip) and contains(MAIN, tip):
            publish(slug, None)  # stopped between publishing and saving
        else:
            if not files:
                raise Stop("nothing to publish; end the task with drop")
            if any("/src/main/" in f for f in files) and not (a.proof or "").strip():
                raise Stop("code of the mod changed: say with --proof what was tried in the real game")
            join_and_publish(slug, t, a)
    return leave(slug, load()["tasks"][slug], a)


def join_and_publish(slug, t, a):
    wt = Path(t["folder"])
    for _ in range(4):
        start = out("rev-parse", MAIN)
        p = git("merge", "--no-edit", MAIN, cwd=wt, check=False)
        if p.returncode:
            hits = lines("diff", "--name-only", "--diff-filter=U", cwd=wt)
            git("merge", "--abort", cwd=wt, check=False)
            raise Stop("conflict with main in " + ", ".join(hits) + "; join main in the worktree and solve it there")
        tested = out("rev-parse", "HEAD", cwd=wt)
        ready_for(tested)
        if has_remote():  # before the long test: main is what everybody reads
            scan_secrets(tested, start)
            scan_personal_paths(tested)
        for folder, command in ([(".", a.test)] if a.test else tests(changed(t), wt)):
            run_test(wt / folder, command, a.minutes)
        if out("rev-parse", "HEAD", cwd=wt) != tested or lines("status", "--porcelain", cwd=wt):
            raise Stop("the worktree changed while it was tested; run finish again")
        newest_main()
        if out("rev-parse", MAIN) == start:
            publish(slug, tested)
            return
        print("main moved meanwhile, once more")
    raise Stop("main keeps moving; try again later")


def publish(slug, tested):
    """The last look at the reservations and the publishing are one step for all other commands."""
    with state() as data:
        t = data["tasks"][slug]
        if tested:
            refuse_strangers(data, slug, t)
            ready_for(tested)
            if has_remote():  # the remote first: if it refuses, the local main stays as it was
                git("push", "-q", "origin", f"{tested}:{MAIN}")
                git("update-ref", REMOTE_MAIN, tested, check=False)
            forward(tested)
        t["published"] = tested or out("rev-parse", ref(t))
        free(data, slug)


def leave(slug, t, a):
    end(slug, t, a.proof, a.discard_ignored)
    print(f"{slug} is in main: {t['published'][:9]}")
    tidy(a.discard_ignored)


def end(slug, t, proof, discard):
    keep_precious(t, discard)
    remove(t, merged=True)
    with state() as data:
        data["tasks"].pop(slug, None)
    with open(common() / "agents" / "log.tsv", "a", encoding="utf-8") as f:
        f.write("\t".join([dt.datetime.now().isoformat(timespec="seconds"), slug, t["published"],
                           (proof or "").replace("\t", " ").replace("\n", " ")]) + "\n")


def tidy(discard):
    """Ends the tasks that reached main inside the branch of another task. Anything not saved keeps its folder."""
    for slug, t in sorted(load()["tasks"].items()):
        folder = Path(t["folder"])
        p = git("rev-parse", "--verify", "-q", ref(t), check=False)
        tip = p.stdout.strip()
        # a task that has no commit of its own yet lies in main as well, but it has only begun
        if p.returncode or tip == t.get("base", tip) or not contains(MAIN, tip) or folder == here_folder():
            continue
        try:
            if folder.is_dir():
                if out("branch", "--show-current", cwd=folder) != t["branch"]:
                    raise Stop("the worktree is on another branch")
                if open_files := lines("status", "--porcelain", cwd=folder):
                    raise Stop(f"{len(open_files)} open changes")
            keep_precious(t, discard)
            with state() as data:
                data["tasks"][slug]["published"] = t["published"] = tip
                free(data, slug)
            end(slug, t, "came with another task", discard)
            print(f"{slug} was in main already: removed")
        except (Stop, OSError) as e:
            print(f"{slug} is in main, but its folder stays: {e}")


def here_folder():
    return Path(out("rev-parse", "--show-toplevel"))


def cmd_tidy(a):
    with locked("merge.lock", wait=3600):
        newest_main()
        tidy(a.discard_ignored)


def cmd_drop(a):
    """Ends a task without publishing. The branch always stays."""
    data = load()
    slug, t = task(data, a.task, change=True)
    if Path(t["folder"]).is_dir():
        if lines("status", "--porcelain", cwd=t["folder"]):
            raise Stop("the folder has open changes; commit them first")
        keep_precious(t, a.discard_ignored)
    remove(t, merged=False)
    with state() as data:
        free(data, slug)
        data["tasks"].pop(slug, None)
    print(f"ended; the work stays in {t['branch']}")


def main(argv=None):
    for stream in (sys.stdout, sys.stderr):  # a name that the console cannot show must not end a command half way
        if hasattr(stream, "reconfigure"):
            stream.reconfigure(errors="replace")
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    s = p.add_subparsers(dest="cmd", required=True)
    c = s.add_parser("start", help="new worktree from the newest main")
    c.add_argument("agent"); c.add_argument("slug"); c.add_argument("-m", "--message", required=True)
    c.add_argument("--claim", nargs="*", default=[]); c.add_argument("--base"); c.add_argument("--queue", action="store_true")
    c.add_argument("--branch", help="own name for the branch")
    c = s.add_parser("adopt", help="register a worktree that exists already")
    c.add_argument("agent"); c.add_argument("slug"); c.add_argument("folder"); c.add_argument("-m", "--message", required=True)
    c.add_argument("--claim", nargs="*", default=[])
    c = s.add_parser("claim"); c.add_argument("paths", nargs="+"); c.add_argument("--task"); c.add_argument("--queue", action="store_true")
    c = s.add_parser("release"); c.add_argument("paths", nargs="+"); c.add_argument("--task")
    c = s.add_parser("who"); c.add_argument("path")
    for name in ("check", "conflicts"):
        c = s.add_parser(name); c.add_argument("task", nargs="?")
    s.add_parser("status")
    c = s.add_parser("send", help="push the branch of a task to GitHub; main stays as it is")
    c.add_argument("task", nargs="?")
    c = s.add_parser("drop", help="end a task without publishing; its branch stays")
    c.add_argument("task", nargs="?"); c.add_argument("--discard-ignored", action="store_true")
    c = s.add_parser("finish", help="join with main, test, publish, clean up")
    c.add_argument("task", nargs="?"); c.add_argument("--proof"); c.add_argument("--test")
    c.add_argument("--minutes", type=float, default=45, help="longest time for one test")
    c.add_argument("--discard-ignored", action="store_true")
    c = s.add_parser("tidy", help="remove the worktrees whose work came to main with another task")
    c.add_argument("--discard-ignored", action="store_true")
    a = p.parse_args(argv)
    try:
        return globals()[f"cmd_{a.cmd}"](a) or 0
    except Stop as e:
        print(f"stopped: {e}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
