"""What is new, from CHANGELOG.md, for release.yml.

changelog.py notes 1.0.9 notes.md    writes the entries for version 1.0.9 (or "Next") to notes.md
changelog.py close 1.0.9 tagged.md   gives the entries that tagged.md has under "Next" the heading "1.0.9"
"""
import pathlib
import re
import sys

LANGUAGES = ["Deutsch", "English"]
CHANGELOG = pathlib.Path("CHANGELOG.md")


def section(text, name):
    found = re.search(rf"^## {re.escape(name)}[ \t]*\n(.*?)(?=^## |\Z)", text, re.M | re.S)
    return found and found.group(1)


def entries(part, language):
    """The entries of one language, each with the lines it goes on in."""
    found = re.search(rf"^### {language}[ \t]*\n(.*?)(?=^#|\Z)", part or "", re.M | re.S)
    return [entry.rstrip() for entry in re.findall(r"^- .*(?:\n[ \t]+\S.*)*", found.group(1), re.M)] if found else []


def write_part(by_language):
    return "\n".join(f"### {language}\n\n" + "".join(entry + "\n" for entry in by_language[language]) for language in LANGUAGES)


def notes(text, version):
    part = section(text, version) or section(text, "Next")
    by_language = {language: entries(part, language) for language in LANGUAGES}
    return write_part(by_language) if any(by_language.values()) else ""


def close(text, tagged, version):
    """Entries that came after the tag stay under "Next"."""
    if section(text, version) is not None or not notes(tagged, version):
        return text
    released = {language: entries(section(tagged, "Next"), language) for language in LANGUAGES}
    later = {
        language: [entry for entry in entries(section(text, "Next"), language) if entry not in released[language]]
        for language in LANGUAGES
    }
    start = text.index("## Next")
    following = re.search(r"^## (?!Next)", text[start:], re.M)
    rest = text[start + following.start() :] if following else ""
    parts = f"## Next\n\n{write_part(later)}\n## {version}\n\n{write_part(released)}"
    closed = text[:start] + parts + ("\n" + rest if rest else "")
    return re.sub(r"\n{3,}", "\n\n", closed)


if __name__ == "__main__":
    command, version, file = sys.argv[1:]
    current = CHANGELOG.read_text(encoding="utf-8")
    if command == "notes":
        pathlib.Path(file).write_text(notes(current, version), encoding="utf-8", newline="\n")
    elif command == "close":
        tagged = pathlib.Path(file).read_text(encoding="utf-8")
        CHANGELOG.write_text(close(current, tagged, version), encoding="utf-8", newline="\n")
    else:
        sys.exit(f"unknown command {command}")
