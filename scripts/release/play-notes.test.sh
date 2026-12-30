#!/usr/bin/env bash
# Checks play-notes.sh against throwaway repositories. Run from anywhere; CI runs it too.
set -euo pipefail

# shellcheck source-path=SCRIPTDIR
source "$(dirname "$0")/testlib.sh"

url=https://example.invalid/notes

# Commits hand-written notes: write <repo> <language> <text>
write() {
  mkdir -p "$1/docs/whatsnew"
  printf '%s\n' "$3" > "$1/docs/whatsnew/whatsnew-$2"
  git -C "$1" add docs/whatsnew
  git -C "$1" commit -q -m "docs: what's new in $2"
}

# What Play would get as one line, "en-US=Text|th=Text|", or "refused" when the script fails.
play() {
  (
    cd "$1"
    rm -rf whatsnew
    printf '### New\n\n- From the commits.\n' > notes.md
    "$release_dir/play-notes.sh" "$2" notes.md "$url" > log.txt 2>&1 || { echo refused; exit 0; }
    for file in whatsnew/*; do printf '%s=%s|' "${file#whatsnew/whatsnew-}" "$(tr '\n' ' ' < "$file" | sed 's/ *$//')"; done
  )
}
log() { grep -c "$2" "$1/log.txt" || true; }
ready() { (cd "$1" && "$release_dir/play-notes.sh" --check "$2" > log.txt 2>&1 && echo ready || echo refused); }
long() { printf 'a%.0s' $(seq 1 "$1"); }
# One Burmese letter is three bytes, so this is 500 characters and 1,500 bytes.
burmese() { printf '\341\200\200%.0s' $(seq 1 "$1"); }

r=$(repo none); commit "$r" "feat: one"; tag "$r" v1.0.0; commit "$r" "feat: two"
check "production without hand-written notes is refused" refused "$(play "$r" production)"
check "a beta without them falls back to the commit titles" "en-US=New  - From the commits.|" "$(play "$r" beta)"
check "and says so in the run" 1 "$(log "$r" '^::warning::')"
check "the check before the tag refuses it too" refused "$(ready "$r" HEAD)"

r=$(repo written); commit "$r" "feat: one"; tag "$r" v1.0.0; write "$r" en-US "Slips file themselves"
check "production ships the hand-written text" "en-US=Slips file themselves|" "$(play "$r" production)"
check "a beta ships it too" "en-US=Slips file themselves|" "$(play "$r" beta)"
check "the check before the tag passes" ready "$(ready "$r" HEAD)"

r=$(repo stale); commit "$r" "feat: one"; write "$r" en-US "Old news"; tag "$r" v1.0.0; commit "$r" "feat: two"
check "text from the last production release is refused" refused "$(play "$r" production)"
check "a beta does not repeat it either" "en-US=New  - From the commits.|" "$(play "$r" beta)"

r=$(repo candidates); commit "$r" "feat: one"; tag "$r" v1.0.0; write "$r" en-US "Fresh"; tag "$r" v1.1.0-rc.1
commit "$r" "fix: two"; tag "$r" v1.1.0-rc.2
check "text written before an earlier candidate still counts" "en-US=Fresh|" "$(play "$r" production)"
tag "$r" v1.1.0
check "the release's own tag does not make its text old" "en-US=Fresh|" "$(play "$r" production)"

r=$(repo late); commit "$r" "feat: one"; tag "$r" v1.0.0; commit "$r" "feat: two"; tag "$r" v1.1.0-rc.1; write "$r" en-US "Too late"
check "text written after the candidate is not in that candidate" refused "$(ready "$r" v1.1.0-rc.1)"

r=$(repo languages); commit "$r" "feat: one"; write "$r" en-US "Old"; write "$r" my-MM "Old Burmese"; tag "$r" v1.0.0
write "$r" en-US "New"; write "$r" th "New Thai"
check "each language ships only when it is new" "en-US=New|th=New Thai|" "$(play "$r" production)"

r=$(repo no-english); commit "$r" "feat: one"; tag "$r" v1.0.0; write "$r" th "Thai only"
check "a translation alone is not enough" refused "$(play "$r" production)"

r=$(repo first); commit "$r" "feat: one"; write "$r" en-US "Hello"
check "the first production release takes the text it finds" "en-US=Hello|" "$(play "$r" production)"

r=$(repo blank); commit "$r" "feat: one"; tag "$r" v1.0.0; write "$r" en-US "  "
check "blank text is refused" refused "$(play "$r" production)"

r=$(repo limit); commit "$r" "feat: one"; tag "$r" v1.0.0; write "$r" en-US "$(long 500)"
check "500 characters fit" ready "$(ready "$r" HEAD)"
write "$r" my-MM "$(burmese 500)"
check "500 Burmese characters fit, counted as characters and not bytes" ready "$(ready "$r" HEAD)"
write "$r" my-MM "$(burmese 501)"
check "501 are refused" refused "$(ready "$r" HEAD)"
check "a beta with a text that is too long falls back" "en-US=New  - From the commits.|" "$(play "$r" beta)"

r=$(repo name); commit "$r" "feat: one"; tag "$r" v1.0.0; write "$r" en-US "Hello"; write "$r" th.txt "Thai"
check "a file Play cannot read as a language is refused" refused "$(play "$r" production)"

finish
