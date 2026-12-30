#!/usr/bin/env bash
# Writes Play's "What's new" into whatsnew/, one file per language, from the text written by hand
# in docs/whatsnew/whatsnew-<language>. A text counts only when it changed since the last
# production release, so old news never ships twice; an old translation is left out.
#
#   play-notes.sh production notes.md <url>   needs the hand-written English text, and fails without it
#   play-notes.sh beta notes.md <url>         falls back to notes.md, the commit titles, with a warning
#   play-notes.sh --check <commit>            would production accept that commit? Run before its tag
set -euo pipefail

limit=500 # Play's, for each language
folder=docs/whatsnew
english=whatsnew-en-US
usage="usage: play-notes.sh <beta|production> <notes.md> <full-notes-url> | --check <commit>"

commit=HEAD
kind=${1:?$usage}
case "$kind" in
  --check) commit=${2:?$usage} ;;
  beta | production) notes=${2:?$usage}; url=${3:?$usage} ;;
  *) echo "$usage" >&2; exit 2 ;;
esac

# Characters, not bytes, in any locale: a Burmese letter is three bytes.
characters() { printf '%s' "$1" | LC_ALL=C tr -d '\200-\277' | wc -c | tr -d ' '; }

# The last production release before this commit; its own tag, on a second run, is not "before".
previous=$(git describe --tags --abbrev=0 --match 'v*' --exclude '*-rc.*' "$commit^" 2>/dev/null || true)

# The hand-written files that are new in this release, one name per line.
fresh_files() {
  local path
  while IFS= read -r path; do
    [[ "$path" == "$folder/whatsnew-"* ]] || continue
    if [[ -z "$previous" ]] || ! git diff --quiet "$previous" "$commit" -- "$path"; then
      echo "${path#"$folder/"}"
    fi
  done < <(git ls-tree -r --name-only "$commit" -- "$folder/")
}
files=$(fresh_files)

# Why the hand-written text cannot ship, or nothing when it can.
problem() {
  local file text length
  if ! grep -qx "$english" <<< "$files"; then
    echo "$folder/$english is missing or unchanged since ${previous:-the first commit}"
    return
  fi
  while IFS= read -r file; do
    if [[ ! "$file" =~ ^whatsnew-[a-z]{2,3}(-[A-Za-z0-9]+)*$ ]]; then
      echo "$folder/$file does not end in a Play language, such as whatsnew-th"
      return
    fi
    text=$(git show "$commit:$folder/$file")
    if [[ -z "${text//[[:space:]]/}" ]]; then
      echo "$folder/$file is empty"
      return
    fi
    length=$(characters "$text")
    if (( length > limit )); then
      echo "$folder/$file has $length characters and Play takes $limit"
      return
    fi
  done <<< "$files"
}
why=$(problem)

if [[ -n "$why" && "$kind" != beta ]]; then
  echo "::error::No What's new for Play: $why. Write it, commit it, and cut a new candidate with Beta Tag: production ships the candidate's own commit." >&2
  exit 1
fi
[[ "$kind" != --check ]] || exit 0

mkdir -p whatsnew
if [[ -z "$why" ]]; then
  while IFS= read -r file; do git show "$commit:$folder/$file" > "whatsnew/$file"; done <<< "$files"
  exit 0
fi
echo "::warning::This beta tells testers the commit titles: $why. Production will not release without it."

# Play shows plain text, so headings and emphasis go, and long notes keep whole lines plus a link
# to the full notes on GitHub.
more="Full notes: $url"
plain=$(sed -E 's/^#+ +//; s/[*`]//g' "$notes")
out=whatsnew/$english

if (( ${#plain} <= limit )); then
  printf '%s\n' "$plain" > "$out"
  exit 0
fi

budget=$(( limit - ${#more} - 2 ))
kept=""
while IFS= read -r line; do
  (( ${#kept} + ${#line} + 1 <= budget )) || break
  kept+="$line"$'\n'
done <<< "$plain"
printf '%s\n%s\n' "$kept" "$more" > "$out"
