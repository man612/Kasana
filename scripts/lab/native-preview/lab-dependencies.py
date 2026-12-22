"""Cache only the pinned distribution ZIP and content-addressed Gradle downloads.

Never restore executable wrapper directories, project caches, transforms,
compiled outputs, Gradle properties, npm logs, test results or database files.
"""
import hashlib
import os
from pathlib import Path
import re
import shutil
import sys
import urllib.request

PROPS = Path("apps/android/gradle/wrapper/gradle-wrapper.properties")


def digest(path, algorithm):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, algorithm).hexdigest()


def copy_downloads(source, target):
    count = 0
    for file in source.glob("*/*/*/*/*"):
        if file.is_dir():
            continue
        address = file.parent.name
        if not re.fullmatch("[0-9a-f]{1,40}", address) or not file.name.endswith((
                ".jar", ".aar", ".module", ".pom", ".klib", ".zip")):
            continue
        if not file.is_file() or file.resolve() != file.absolute():
            raise ValueError("Unexpected Gradle file")
        if digest(file, "sha1") != address.zfill(40):
            raise ValueError("Dependency path and bytes differ")
        dest = target / file.relative_to(source)
        dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(file, dest)
        count += 1
    return count


def wrapper_dir(url):
    # Match Gradle PathAssembler's cache address only. SHA-256 below verifies the ZIP.
    value = int.from_bytes(hashlib.md5(url.encode(), usedforsecurity=False).digest(), "big")
    result = ""
    while value:
        value, digit = divmod(value, 36)
        result = "0123456789abcdefghijklmnopqrstuvwxyz"[digit] + result
    return result


def main(operation):
    integration = os.environ["GITHUB_REF"] == "refs/heads/lab/lajur-android-motion-integration-20261216"
    prototype = (os.environ["GITHUB_REF"] == "refs/heads/lab/lajur-ui-prototype-20261222" and
                 os.environ.get("GITHUB_WORKFLOW") == "Lajur UI Prototype Offline" and
                 os.environ.get("GITHUB_ACTIONS") == "true" and operation == "prepare")
    if (not (integration or prototype) or os.environ["GITHUB_REPOSITORY"] != "man612/Kasana" or
            os.environ["GITHUB_EVENT_NAME"] != "push"):
        raise ValueError("Only the isolated lab push job may prepare these downloads")
    props = dict(line.split("=", 1) for line in PROPS.read_text().splitlines() if "=" in line)
    url = props["distributionUrl"].replace("\\:", ":")
    if not re.fullmatch(r"https://services\.gradle\.org/distributions/gradle-[0-9.]+-bin\.zip", url):
        raise ValueError("Unexpected distribution source")
    cache = Path(os.environ["RUNNER_TEMP"]) / "lajur-deps"
    home = Path(os.getenv("GRADLE_USER_HOME") or Path.home() / ".gradle")
    downloads = home / "caches/modules-2/files-2.1"
    archive = cache / url.split("/")[-1]
    cache.mkdir(exist_ok=True)
    if operation == "prepare" and not archive.exists():
        with urllib.request.urlopen(url, timeout=90) as response, archive.open("xb") as out:
            shutil.copyfileobj(response, out)
    if archive.is_symlink() or digest(archive, "sha256") != props["distributionSha256Sum"]:
        raise ValueError("Gradle distribution mismatch")
    if operation == "prepare":
        dest = home / "wrapper/dists" / archive.stem / wrapper_dir(url)
        dest.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(archive, dest / archive.name)
        count = copy_downloads(cache / "modules", downloads)
    elif operation == "collect":
        count = copy_downloads(downloads, cache / "modules")
    else:
        raise ValueError("Unknown operation")
    print("LAJUR_DEPENDENCIES", operation, count)


if __name__ == "__main__":
    main(sys.argv[1])
